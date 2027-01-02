package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class DriveUploadResult(
    val fileId: String,
    val folderId: String,
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val webViewLink: String,
    val downloadUrl: String,
)

class DriveRepository {

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(90, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    suspend fun findOrCreateFolder(
        accessToken: String,
        folderName: String = AppConfig.DRIVE_FOLDER_NAME,
        parentFolderId: String? = null,
    ): Result<String> = withContext(Dispatchers.IO) {
        try {
            val cleanName = folderName.trim().ifBlank { AppConfig.DRIVE_FOLDER_NAME }
            val escapedName = cleanName.replace("\\", "\\\\").replace("'", "\\'")
            val parentClause = if (!parentFolderId.isNullOrBlank()) {
                " and '$parentFolderId' in parents"
            } else {
                ""
            }
            val query = "mimeType = 'application/vnd.google-apps.folder' and name = '$escapedName' and trashed = false$parentClause"
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val searchUrl = "https://www.googleapis.com/drive/v3/files?q=$encodedQuery&fields=files(id,name)&pageSize=5"

            val searchReq = Request.Builder()
                .url(searchUrl)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(searchReq).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Could not look up Drive folder", response.code, body))
                }
                val files = JSONObject(body).optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val existingId = files.getJSONObject(0).optString("id")
                    if (existingId.isNotBlank()) return@withContext Result.success(existingId)
                }
            }

            // Create new folder if not found
            val metadataJson = JSONObject().apply {
                put("name", cleanName)
                put("mimeType", "application/vnd.google-apps.folder")
                if (!parentFolderId.isNullOrBlank()) {
                    put("parents", JSONArray().put(parentFolderId))
                }
            }
            val createReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id,name")
                .header("Authorization", "Bearer $accessToken")
                .post(metadataJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(createReq).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Could not create Drive folder", response.code, body))
                }
                val folderId = JSONObject(body).optString("id")
                if (folderId.isBlank()) {
                    return@withContext Result.failure(IOException("Google Drive did not return a folder ID."))
                }
                Result.success(folderId)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveRepository", "Folder lookup/create failed", e)
            Result.failure(e)
        }
    }

    /**
     * Ensures CampusVault Materials / <SubjectName> / [FolderName] exists in Google Drive
     * and returns the target leaf folder ID for automatic sync.
     */
    suspend fun resolveDriveDirectory(
        accessToken: String,
        subjectName: String,
        folderName: String = "",
    ): Result<String> {
        val rootId = findOrCreateFolder(accessToken, AppConfig.DRIVE_FOLDER_NAME).getOrElse {
            return Result.failure(it)
        }
        val cleanSubject = subjectName.trim()
        if (cleanSubject.isBlank()) return Result.success(rootId)

        val subjectFolderId = findOrCreateFolder(
            accessToken = accessToken,
            folderName = cleanSubject,
            parentFolderId = rootId,
        ).getOrElse { return Result.failure(it) }

        val cleanSubFolder = folderName.trim()
        if (cleanSubFolder.isBlank()) return Result.success(subjectFolderId)

        return findOrCreateFolder(
            accessToken = accessToken,
            folderName = cleanSubFolder,
            parentFolderId = subjectFolderId,
        )
    }

    suspend fun uploadFileMultipart(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
    ): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        try {
            if (bytes.size.toLong() > AppConfig.MAX_UPLOAD_BYTES) {
                return@withContext Result.failure(IllegalArgumentException("File exceeds the 50 MB upload limit."))
            }

            val safeMime = mimeType.ifBlank { "application/octet-stream" }
            val metadataJson = JSONObject().apply {
                put("name", fileName)
                put("mimeType", safeMime)
                put("parents", JSONArray().put(folderId))
            }

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(
                    metadataJson.toString()
                        .toRequestBody("application/json; charset=utf-8".toMediaType())
                )
                .addPart(bytes.toRequestBody(safeMime.toMediaType()))
                .build()

            val uploadReq = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,mimeType,size,webViewLink,webContentLink")
                .header("Authorization", "Bearer $accessToken")
                .post(multipartBody)
                .build()

            client.newCall(uploadReq).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Upload to Google Drive failed", response.code, body))
                }
                val json = JSONObject(body)
                val fileId = json.optString("id")
                if (fileId.isBlank()) {
                    return@withContext Result.failure(IOException("Google Drive did not return a file ID."))
                }
                val webViewLink = json.optString("webViewLink")
                    .ifBlank { "https://drive.google.com/file/d/$fileId/view" }
                val downloadUrl = "https://drive.google.com/uc?export=download&id=$fileId"
                val uploadedSize = json.optString("size").toLongOrNull() ?: bytes.size.toLong()

                Result.success(
                    DriveUploadResult(
                        fileId = fileId,
                        folderId = folderId,
                        fileName = json.optString("name").ifBlank { fileName },
                        mimeType = json.optString("mimeType").ifBlank { safeMime },
                        sizeBytes = uploadedSize,
                        webViewLink = webViewLink,
                        downloadUrl = downloadUrl,
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveRepository", "Multipart upload failed", e)
            Result.failure(e)
        }
    }

    suspend fun setAnyoneReaderPermission(
        accessToken: String,
        fileId: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val permissionJson = JSONObject().apply {
                put("role", "reader")
                put("type", "anyone")
            }
            val request = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId/permissions")
                .header("Authorization", "Bearer $accessToken")
                .post(permissionJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Failed to enable link sharing", response.code, body))
                }
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveRepository", "Permission update failed", e)
            Result.failure(e)
        }
    }

    suspend fun copyFile(
        accessToken: String,
        sourceFileId: String,
        targetParentFolderId: String,
        newName: String,
    ): Result<DriveUploadResult> = withContext(Dispatchers.IO) {
        try {
            val metadataJson = JSONObject().apply {
                put("name", newName.trim().ifBlank { "Copy of document" })
                put("parents", JSONArray().put(targetParentFolderId))
            }
            val request = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$sourceFileId/copy?fields=id,name,mimeType,size,webViewLink,webContentLink")
                .header("Authorization", "Bearer $accessToken")
                .post(metadataJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Could not copy file in Drive", response.code, body))
                }
                val json = JSONObject(body)
                val newFileId = json.optString("id")
                if (newFileId.isBlank()) {
                    return@withContext Result.failure(IOException("Google Drive did not return a copied file ID."))
                }
                val webViewLink = json.optString("webViewLink")
                    .ifBlank { "https://drive.google.com/file/d/$newFileId/view" }
                val downloadUrl = "https://drive.google.com/uc?export=download&id=$newFileId"
                val sizeBytes = json.optString("size").toLongOrNull() ?: 0L
                Result.success(
                    DriveUploadResult(
                        fileId = newFileId,
                        folderId = targetParentFolderId,
                        fileName = json.optString("name").ifBlank { newName },
                        mimeType = json.optString("mimeType").ifBlank { "application/octet-stream" },
                        sizeBytes = sizeBytes,
                        webViewLink = webViewLink,
                        downloadUrl = downloadUrl,
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveRepository", "Copy failed", e)
            Result.failure(e)
        }
    }

    suspend fun moveFile(
        accessToken: String,
        fileId: String,
        newParentFolderId: String,
        newName: String? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            // Read current parent folders so the file moves cleanly without duplicates
            val existingParents = mutableListOf<String>()
            val getReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?fields=parents")
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            client.newCall(getReq).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Could not inspect Drive file location", response.code, body))
                }
                val parentsArr = JSONObject(body).optJSONArray("parents")
                if (parentsArr != null) {
                    for (i in 0 until parentsArr.length()) {
                        val p = parentsArr.optString(i)
                        if (p.isNotBlank() && p != newParentFolderId) {
                            existingParents.add(p)
                        }
                    }
                }
            }

            val queryParams = buildString {
                append("addParents=")
                append(URLEncoder.encode(newParentFolderId, "UTF-8"))
                if (existingParents.isNotEmpty()) {
                    append("&removeParents=")
                    append(URLEncoder.encode(existingParents.joinToString(","), "UTF-8"))
                }
                append("&fields=id,name,parents")
            }
            val metadataJson = JSONObject().apply {
                if (!newName.isNullOrBlank()) {
                    put("name", newName.trim())
                }
            }
            val patchReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?$queryParams")
                .header("Authorization", "Bearer $accessToken")
                .patch(metadataJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(patchReq).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Could not move file in Drive", response.code, body))
                }
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveRepository", "Move failed", e)
            Result.failure(e)
        }
    }

    suspend fun renameFile(
        accessToken: String,
        fileId: String,
        newName: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val clean = newName.trim()
            if (clean.isBlank()) return@withContext Result.success(Unit)
            val json = JSONObject().put("name", clean)
            val request = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?fields=id,name")
                .header("Authorization", "Bearer $accessToken")
                .patch(json.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(driveApiException("Could not rename file in Drive", response.code, body))
                }
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DriveRepository", "Rename failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun trashFileBestEffort(
        accessToken: String,
        fileId: String,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val json = JSONObject().put("trashed", true)
            val request = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId")
                .header("Authorization", "Bearer $accessToken")
                .patch(json.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    return@withContext Result.failure(driveApiException("Could not trash file in Drive", response.code, body))
                }
                Result.success(Unit)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("DriveRepository", "Trash failed: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun downloadToCache(
        context: Context,
        document: StudyDocument,
        forceRefresh: Boolean = false,
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val cacheDir = File(context.applicationContext.cacheDir, "study_docs").apply {
                if (!exists()) mkdirs()
            }
            val safeName = document.fileName.replace(Regex("[^a-zA-Z0-9._\\-]"), "_").take(80)
            val targetFile = File(cacheDir, "${document.driveFileId}_$safeName")

            if (!forceRefresh && targetFile.exists() && targetFile.length() > 0L) {
                val validCached = !document.fileExtension.equals("pdf", ignoreCase = true) ||
                    targetFile.inputStream().use { stream ->
                        val header = ByteArray(4)
                        stream.read(header) == 4 && String(header, Charsets.US_ASCII) == "%PDF"
                    }
                if (validCached) {
                    return@withContext Result.success(targetFile)
                } else {
                    targetFile.delete()
                }
            }

            val baseUrl = document.driveDownloadUrl.ifBlank {
                "https://drive.google.com/uc?export=download&id=${document.driveFileId}"
            }
            val bytes = fetchDriveBytes(baseUrl, document.driveFileId)
            if (document.fileExtension.equals("pdf", ignoreCase = true)) {
                val prefix = bytes.take(5).toByteArray().toString(Charsets.US_ASCII)
                if (!prefix.startsWith("%PDF")) {
                    throw IOException("This PDF is not publicly accessible in Google Drive yet.")
                }
            }
            targetFile.writeBytes(bytes)
            Result.success(targetFile)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DriveRepository", "Download failed for ${document.driveFileId}", e)
            Result.failure(e)
        }
    }

    private fun fetchDriveBytes(url: String, fileId: String): ByteArray {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "CampusVault-Android/1.0")
            .get()
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("Unable to download document (HTTP ${response.code}).")
            }
            val contentType = response.header("Content-Type").orEmpty().lowercase()
            val bodyBytes = response.body?.bytes() ?: throw IOException("Empty response from Google Drive.")

            // Handle Google Drive virus-scan interstitial confirmation page for larger files
            if (contentType.contains("text/html") && bodyBytes.size < 200_000) {
                val html = bodyBytes.toString(Charsets.UTF_8)
                val confirmMatch = Regex("confirm=([0-9A-Za-z_\\-]+)").find(html)
                val uuidMatch = Regex("name=\"uuid\"[^>]*value=\"([^\"]+)\"").find(html)
                if (confirmMatch != null || uuidMatch != null) {
                    val confirmUrl = buildString {
                        append("https://drive.usercontent.google.com/download?id=")
                        append(fileId)
                        append("&export=download&confirm=")
                        append(confirmMatch?.groupValues?.get(1) ?: "t")
                        if (uuidMatch != null) {
                            append("&uuid=")
                            append(uuidMatch.groupValues[1])
                        }
                    }
                    val retryReq = Request.Builder()
                        .url(confirmUrl)
                        .header("User-Agent", "CampusVault-Android/1.0")
                        .get()
                        .build()
                    client.newCall(retryReq).execute().use { retryResp ->
                        if (!retryResp.isSuccessful) {
                            throw IOException("Unable to confirm Drive download (HTTP ${retryResp.code}).")
                        }
                        return retryResp.body?.bytes() ?: throw IOException("Empty Drive file.")
                    }
                }
                if (html.contains("accounts.google.com/ServiceLogin", ignoreCase = true)) {
                    throw IOException("This file isn't shared for public viewing in Google Drive yet.")
                }
            }
            return bodyBytes
        }
    }

    private fun driveApiException(prefix: String, code: Int, body: String): IOException {
        val message = try {
            JSONObject(body).optJSONObject("error")?.optString("message").orEmpty()
        } catch (_: Exception) {
            ""
        }
        val detail = when {
            code == 403 && message.contains("not been used", ignoreCase = true) ->
                "Enable the Google Drive API in your Google Cloud project to upload files."
            code == 401 ->
                "Google Drive authorization expired. Please reconnect and try again."
            message.isNotBlank() -> message
            else -> "HTTP $code"
        }
        return IOException("$prefix: $detail")
    }
}
