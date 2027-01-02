package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String,
    val isNewerThanInstalled: Boolean,
    val isDemo: Boolean = false,
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

sealed interface ApkDownloadState {
    data object Idle : ApkDownloadState
    data class Downloading(
        val tagName: String,
        val progressFraction: Float?,
        val downloadedBytes: Long,
        val totalBytes: Long,
    ) : ApkDownloadState
    data class ReadyToInstall(
        val apkFile: File,
        val tagName: String,
    ) : ApkDownloadState
    data class Error(val message: String) : ApkDownloadState
}

data class AppShareLinks(
    val repoSlug: String,
    val pagesUrl: String,
    val downloadPageUrl: String,
    val releasePageUrl: String,
    val directApkUrl: String,
    val latestVersionLabel: String,
    val inviteMessage: String,
) {
    val isConfigured: Boolean
        get() = repoSlug.isNotBlank() && pagesUrl.isNotBlank()

    val primaryShareUrl: String
        get() = pagesUrl.ifBlank { releasePageUrl }
}

class UpdateRepository(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    fun getConfiguredRepo(): String {
        val baked = normalizeRepoSlug(BuildConfig.GITHUB_REPOSITORY)
        if (baked.isNotBlank()) return baked
        return normalizeRepoSlug(prefs.getString(KEY_GITHUB_REPO, "").orEmpty())
    }

    fun setConfiguredRepo(repoSlug: String) {
        val normalized = normalizeRepoSlug(repoSlug)
        prefs.edit().putString(KEY_GITHUB_REPO, normalized).apply()
    }

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    fun buildShareLinks(
        repoSlug: String = getConfiguredRepo(),
        latestRelease: AppReleaseInfo? = null,
    ): AppShareLinks = buildShareLinksForRepo(
        repoSlug = repoSlug,
        currentVersion = currentVersionName(),
        latestRelease = latestRelease,
    )

    @Volatile
    var latestProductionRelease: AppReleaseInfo? = null
        private set

    suspend fun checkLatestRelease(
        repoSlug: String = getConfiguredRepo(),
        includeDemo: Boolean = false,
    ): Result<AppReleaseInfo> =
        withContext(Dispatchers.IO) {
            try {
                val normalized = normalizeRepoSlug(repoSlug)
                if (!isValidRepoSlug(normalized)) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Auto-updates activate automatically in APKs built by GitHub Actions.")
                    )
                }

                if (includeDemo) {
                    val request = Request.Builder()
                        .url("https://api.github.com/repos/$normalized/releases?per_page=20")
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "CampusVault-Android/${BuildConfig.VERSION_NAME}")
                        .get()
                        .build()

                    client.newCall(request).execute().use { response ->
                        val body = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            val msg = when (response.code) {
                                404 -> "No published GitHub release found for $normalized yet."
                                403 -> "GitHub API rate limit reached. Please try again later."
                                else -> "Could not check updates (HTTP ${response.code})."
                            }
                            return@withContext Result.failure(IOException(msg))
                        }

                        val array = JSONArray(body)
                        var bestProd: AppReleaseInfo? = null
                        var bestAny: AppReleaseInfo? = null

                        for (i in 0 until array.length()) {
                            val json = array.optJSONObject(i) ?: continue
                            val parsed = parseReleaseJson(json, normalized) ?: continue
                            if (parsed.apkDownloadUrl.isBlank()) continue
                            if (!parsed.isDemo) {
                                val currentProd = bestProd
                                if (currentProd == null || compareReleases(parsed, currentProd) > 0) {
                                    bestProd = parsed
                                }
                            }
                            val currentBest = bestAny
                            if (currentBest == null || compareReleases(parsed, currentBest) > 0) {
                                bestAny = parsed
                            }
                        }

                        if (bestProd != null) {
                            latestProductionRelease = bestProd
                        }

                        val chosen = bestAny
                            ?: return@withContext Result.failure(
                                IOException("No published GitHub release with an APK found for $normalized yet.")
                            )
                        Result.success(chosen)
                    }
                } else {
                    val request = Request.Builder()
                        .url("https://api.github.com/repos/$normalized/releases/latest")
                        .header("Accept", "application/vnd.github+json")
                        .header("User-Agent", "CampusVault-Android/${BuildConfig.VERSION_NAME}")
                        .get()
                        .build()

                    client.newCall(request).execute().use { response ->
                        val body = response.body?.string().orEmpty()
                        if (!response.isSuccessful) {
                            val msg = when (response.code) {
                                404 -> "No published GitHub release found for $normalized yet."
                                403 -> "GitHub API rate limit reached. Please try again later."
                                else -> "Could not check updates (HTTP ${response.code})."
                            }
                            return@withContext Result.failure(IOException(msg))
                        }

                        val json = JSONObject(body)
                        val tag = json.optString("tag_name").trim()
                        if (tag.isBlank()) {
                            return@withContext Result.failure(IOException("Latest release has no version tag."))
                        }
                        if (json.optBoolean("draft", false) ||
                            json.optBoolean("prerelease", false) ||
                            isNonProductionTag(tag)
                        ) {
                            return@withContext Result.success(
                                AppReleaseInfo(
                                    tagName = tag,
                                    title = json.optString("name").trim().ifBlank { "CampusVault $tag" },
                                    releaseNotes = "",
                                    apkDownloadUrl = "",
                                    htmlUrl = "",
                                    isNewerThanInstalled = false,
                                    isDemo = true,
                                )
                            )
                        }
                        val parsed = parseReleaseJson(json, normalized)
                            ?: return@withContext Result.failure(IOException("Latest release has no valid tag."))
                        latestProductionRelease = parsed
                        Result.success(parsed)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("UpdateRepository", "Release check failed: ${e.message}")
                Result.failure(e)
            }
        }

    private fun parseReleaseJson(json: JSONObject, normalizedRepo: String): AppReleaseInfo? {
        if (json.optBoolean("draft", false)) return null
        val tag = json.optString("tag_name").trim()
        if (tag.isBlank()) return null
        val isDemo = json.optBoolean("prerelease", false) || isNonProductionTag(tag)
        val title = json.optString("name").trim().ifBlank { "CampusVault $tag" }
        val notes = json.optString("body").trim()
        val htmlUrl = json.optString("html_url").trim()
            .ifBlank { "https://github.com/$normalizedRepo/releases/latest" }

        // Prefer a direct .apk release asset download URL (never redirect to Chrome HTML page)
        var apkUrl = ""
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val assetName = asset.optString("name").lowercase()
                val downloadUrl = asset.optString("browser_download_url")
                if (assetName.endsWith(".apk") && downloadUrl.isNotBlank()) {
                    apkUrl = downloadUrl
                    break
                }
            }
        }

        val newer = isReleaseNewerThanInstalled(tag, isDemo, BuildConfig.VERSION_NAME)
        return AppReleaseInfo(
            tagName = tag,
            title = title,
            releaseNotes = notes,
            apkDownloadUrl = apkUrl,
            htmlUrl = htmlUrl,
            isNewerThanInstalled = newer,
            isDemo = isDemo,
        )
    }

    private fun compareReleases(a: AppReleaseInfo, b: AppReleaseInfo): Int {
        val partCmp = compareVersionParts(a.tagName, b.tagName)
        if (partCmp != 0) return partCmp
        // Prefer production over demo when numeric versions match
        return when {
            !a.isDemo && b.isDemo -> 1
            a.isDemo && !b.isDemo -> -1
            else -> 0
        }
    }

    fun getReadyToInstallUpdate(includeDemo: Boolean = false): ApkDownloadState.ReadyToInstall? {
        val savedPath = prefs.getString(KEY_DOWNLOADED_APK_PATH, "").orEmpty()
        val savedTag = prefs.getString(KEY_DOWNLOADED_APK_TAG, "").orEmpty()
        if (savedPath.isBlank() || savedTag.isBlank()) return null
        val file = File(savedPath)
        if (!file.exists() || file.length() <= 0L) {
            clearDownloadedApkRecord()
            return null
        }
        val savedIsDemo = isNonProductionTag(savedTag)
        if (savedIsDemo && !includeDemo) {
            return null
        }
        if (!isReleaseNewerThanInstalled(savedTag, savedIsDemo, BuildConfig.VERSION_NAME)) {
            file.delete()
            clearDownloadedApkRecord()
            return null
        }
        return ApkDownloadState.ReadyToInstall(apkFile = file, tagName = savedTag)
    }

    fun clearDownloadedApkRecord() {
        prefs.edit()
            .remove(KEY_DOWNLOADED_APK_PATH)
            .remove(KEY_DOWNLOADED_APK_TAG)
            .apply()
    }

    fun downloadApk(url: String, tagName: String): Flow<ApkDownloadState> = flow {
        if (url.isBlank()) {
            emit(ApkDownloadState.Error("Release $tagName does not have a direct APK asset attached yet."))
            return@flow
        }

        val safeTag = tagName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "latest" }
        val updatesDir = File(context.applicationContext.cacheDir, "updates").apply { mkdirs() }
        // Clean stale APK installers to keep cache lean
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.name != "CampusVault-$safeTag.apk") {
                existing.delete()
            }
        }

        val targetFile = File(updatesDir, "CampusVault-$safeTag.apk")
        val tempFile = File(updatesDir, "CampusVault-$safeTag.apk.part")

        emit(
            ApkDownloadState.Downloading(
                tagName = tagName,
                progressFraction = null,
                downloadedBytes = 0L,
                totalBytes = -1L,
            )
        )

        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/octet-stream, application/vnd.android.package-archive")
                .header("User-Agent", "CampusVault-Android/${BuildConfig.VERSION_NAME}")
                .get()
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    emit(ApkDownloadState.Error("Download failed (HTTP ${response.code})."))
                    return@flow
                }
                val contentType = response.header("Content-Type").orEmpty().lowercase()
                if (contentType.contains("text/html")) {
                    emit(ApkDownloadState.Error("Release $tagName does not have a direct APK asset attached."))
                    return@flow
                }

                val body = response.body
                if (body == null) {
                    emit(ApkDownloadState.Error("Empty response while downloading update."))
                    return@flow
                }

                val totalBytes = body.contentLength()
                var downloaded = 0L
                var lastEmitBytes = 0L
                var lastEmitPct = -1

                tempFile.delete()
                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read

                            val fraction = if (totalBytes > 0L) {
                                (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            } else {
                                null
                            }
                            val pct = if (fraction != null) (fraction * 100f).toInt() else -1
                            if (pct != lastEmitPct || downloaded - lastEmitBytes >= 64 * 1024L) {
                                lastEmitPct = pct
                                lastEmitBytes = downloaded
                                emit(
                                    ApkDownloadState.Downloading(
                                        tagName = tagName,
                                        progressFraction = fraction,
                                        downloadedBytes = downloaded,
                                        totalBytes = totalBytes,
                                    )
                                )
                            }
                        }
                        output.flush()
                    }
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }
                prefs.edit()
                    .putString(KEY_DOWNLOADED_APK_PATH, targetFile.absolutePath)
                    .putString(KEY_DOWNLOADED_APK_TAG, tagName)
                    .apply()
                emit(ApkDownloadState.ReadyToInstall(apkFile = targetFile, tagName = tagName))
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            Log.w("UpdateRepository", "APK download failed: ${e.message}")
            emit(ApkDownloadState.Error(e.localizedMessage ?: "Failed to download update."))
        }
    }.flowOn(Dispatchers.IO)

    companion object {
        private const val PREFS_NAME = "campusvault_app_prefs"
        private const val KEY_GITHUB_REPO = "github_repo_slug"
        private const val KEY_DOWNLOADED_APK_PATH = "downloaded_apk_path"
        private const val KEY_DOWNLOADED_APK_TAG = "downloaded_apk_tag"

        fun normalizeRepoSlug(raw: String): String {
            return raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .removeSuffix(".git")
                .trim('/')
        }

        fun isValidRepoSlug(raw: String): Boolean {
            val normalized = normalizeRepoSlug(raw)
            return Regex("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$").matches(normalized)
        }

        fun pagesUrlForRepo(repoSlug: String): String {
            val normalized = normalizeRepoSlug(repoSlug)
            if (!isValidRepoSlug(normalized)) return ""
            val (owner, repo) = normalized.split("/", limit = 2)
            val lowerOwner = owner.lowercase()
            return if (repo.equals("$owner.github.io", ignoreCase = true)) {
                "https://$lowerOwner.github.io/"
            } else {
                "https://$lowerOwner.github.io/$repo/"
            }
        }

        fun downloadPageUrlForRepo(repoSlug: String): String {
            val pages = pagesUrlForRepo(repoSlug)
            return if (pages.isBlank()) "" else "${pages}download.html"
        }

        fun latestReleasePageUrlForRepo(repoSlug: String): String {
            val normalized = normalizeRepoSlug(repoSlug)
            return if (isValidRepoSlug(normalized)) {
                "https://github.com/$normalized/releases/latest"
            } else {
                ""
            }
        }

        fun buildShareLinksForRepo(
            repoSlug: String,
            currentVersion: String,
            latestRelease: AppReleaseInfo? = null,
        ): AppShareLinks {
            val normalized = normalizeRepoSlug(repoSlug)
            val pagesUrl = pagesUrlForRepo(normalized)
            val downloadPageUrl = downloadPageUrlForRepo(normalized)
            val releasePageUrl = latestRelease?.htmlUrl?.takeIf { it.isNotBlank() }
                ?: latestReleasePageUrlForRepo(normalized)
            val directApkUrl = latestRelease?.apkDownloadUrl.orEmpty()
            val versionTag = latestRelease?.tagName?.takeIf { it.isNotBlank() }
                ?: "v${currentVersion.removePrefix("v").removePrefix("V")}"

            val inviteMessage = if (pagesUrl.isNotBlank()) {
                buildString {
                    append("Join CampusVault ($versionTag) — curated study notes, organized folders, and instant updates!\n\n")
                    append("Latest Release & Features:\n")
                    append(pagesUrl)
                    append("\n\nDirect Download (always newest APK):\n")
                    append(downloadPageUrl.ifBlank { directApkUrl.ifBlank { releasePageUrl } })
                }
            } else {
                "Join CampusVault ($versionTag) — curated study notes, organized folders, and instant updates!"
            }

            return AppShareLinks(
                repoSlug = if (isValidRepoSlug(normalized)) normalized else "",
                pagesUrl = pagesUrl,
                downloadPageUrl = downloadPageUrl,
                releasePageUrl = releasePageUrl,
                directApkUrl = directApkUrl,
                latestVersionLabel = versionTag,
                inviteMessage = inviteMessage,
            )
        }

        fun shareInvite(context: Context, links: AppShareLinks) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, "Invite to CampusVault (${links.latestVersionLabel})")
                putExtra(Intent.EXTRA_TEXT, links.inviteMessage)
            }
            val chooser = Intent.createChooser(shareIntent, "Share & Invite to CampusVault").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(chooser)
            } catch (e: Exception) {
                Toast.makeText(
                    context,
                    e.localizedMessage ?: "No app available to share invite.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }

        fun isNonProductionTag(tag: String): Boolean {
            val lower = tag.lowercase()
            return lower.contains("-demo") ||
                lower.contains("-alpha") ||
                lower.contains("-beta") ||
                lower.contains("-rc")
        }

        fun compareVersionParts(remoteTag: String, localVersion: String): Int {
            val remoteParts = parseVersionParts(remoteTag)
            val localParts = parseVersionParts(localVersion)
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r > l) return 1
                if (r < l) return -1
            }
            return 0
        }

        fun isVersionNewer(remoteTag: String, localVersion: String): Boolean {
            return compareVersionParts(remoteTag, localVersion) > 0
        }

        fun isReleaseNewerThanInstalled(
            remoteTag: String,
            remoteIsDemo: Boolean,
            localVersion: String,
        ): Boolean {
            val cmp = compareVersionParts(remoteTag, localVersion)
            if (cmp > 0) return true
            if (cmp < 0) return false
            // Same numeric version: offer production upgrade when currently on a demo build
            val localIsDemo = isNonProductionTag(localVersion)
            return !remoteIsDemo && localIsDemo
        }

        private fun parseVersionParts(version: String): List<Int> {
            val cleaned = version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return cleaned.split('.').mapNotNull { it.toIntOrNull() }
        }

        fun launchApkInstaller(context: Context, apkFile: File): Result<Unit> {
            if (!apkFile.exists()) {
                return Result.failure(IOException("Downloaded installer file was not found."))
            }
            return try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
                    !context.packageManager.canRequestPackageInstalls()
                ) {
                    val settingsIntent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}"),
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(settingsIntent)
                    return Result.failure(
                        SecurityException("Allow \"Install unknown apps\" for CampusVault, then tap Install Update.")
                    )
                }

                val contentUri = FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    apkFile,
                )
                val installIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(contentUri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(installIntent)
                Result.success(Unit)
            } catch (e: Exception) {
                Log.w("UpdateRepository", "Could not start package installer: ${e.message}")
                Toast.makeText(
                    context,
                    e.localizedMessage ?: "Unable to launch package installer.",
                    Toast.LENGTH_SHORT,
                ).show()
                Result.failure(e)
            }
        }
    }
}
