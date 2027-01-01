package com.example.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import android.widget.Toast
import com.example.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val title: String,
    val releaseNotes: String,
    val apkDownloadUrl: String,
    val htmlUrl: String,
    val isNewerThanInstalled: Boolean,
)

sealed interface UpdateCheckState {
    data object Idle : UpdateCheckState
    data object Checking : UpdateCheckState
    data class UpToDate(val currentVersion: String) : UpdateCheckState
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckState
    data class Error(val message: String) : UpdateCheckState
}

class UpdateRepository(private val context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    fun getConfiguredRepo(): String {
        return prefs.getString(KEY_GITHUB_REPO, "").orEmpty().trim()
    }

    fun saveConfiguredRepo(rawInput: String): Result<String> {
        val normalized = normalizeRepoSlug(rawInput)
        if (normalized.isEmpty()) {
            prefs.edit().remove(KEY_GITHUB_REPO).apply()
            return Result.success("")
        }
        val valid = Regex("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$").matches(normalized)
        if (!valid) {
            return Result.failure(IllegalArgumentException("Use the format owner/repo (for example, username/campusvault)."))
        }
        prefs.edit().putString(KEY_GITHUB_REPO, normalized).apply()
        return Result.success(normalized)
    }

    fun currentVersionName(): String = BuildConfig.VERSION_NAME

    suspend fun checkLatestRelease(repoSlug: String = getConfiguredRepo()): Result<AppReleaseInfo> =
        withContext(Dispatchers.IO) {
            try {
                val normalized = normalizeRepoSlug(repoSlug)
                if (!Regex("^[a-zA-Z0-9._-]+/[a-zA-Z0-9._-]+$").matches(normalized)) {
                    return@withContext Result.failure(
                        IllegalArgumentException("Enter your GitHub repository as owner/repo in Profile → App Updates.")
                    )
                }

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
                    val title = json.optString("name").trim().ifBlank { "CampusVault $tag" }
                    val notes = json.optString("body").trim()
                    val htmlUrl = json.optString("html_url").trim()
                        .ifBlank { "https://github.com/$normalized/releases/latest" }

                    // Prefer a direct .apk release asset download URL, falling back to the release page
                    var apkUrl = htmlUrl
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

                    val newer = isVersionNewer(tag, BuildConfig.VERSION_NAME)
                    Result.success(
                        AppReleaseInfo(
                            tagName = tag,
                            title = title,
                            releaseNotes = notes,
                            apkDownloadUrl = apkUrl,
                            htmlUrl = htmlUrl,
                            isNewerThanInstalled = newer,
                        )
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("UpdateRepository", "Release check failed: ${e.message}")
                Result.failure(e)
            }
        }

    companion object {
        private const val PREFS_NAME = "campusvault_app_prefs"
        private const val KEY_GITHUB_REPO = "github_repo_slug"

        fun normalizeRepoSlug(raw: String): String {
            return raw.trim()
                .removePrefix("https://github.com/")
                .removePrefix("http://github.com/")
                .removePrefix("github.com/")
                .removeSuffix(".git")
                .trim('/')
        }

        fun isVersionNewer(remoteTag: String, localVersion: String): Boolean {
            val remoteParts = parseVersionParts(remoteTag)
            val localParts = parseVersionParts(localVersion)
            val maxLen = maxOf(remoteParts.size, localParts.size)
            for (i in 0 until maxLen) {
                val r = remoteParts.getOrElse(i) { 0 }
                val l = localParts.getOrElse(i) { 0 }
                if (r > l) return true
                if (r < l) return false
            }
            return false
        }

        private fun parseVersionParts(version: String): List<Int> {
            val cleaned = version.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore('-')
                .substringBefore('+')
            return cleaned.split('.').mapNotNull { it.toIntOrNull() }
        }

        fun openReleaseDownload(context: Context, url: String) {
            if (url.isBlank()) return
            try {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                context.startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(context, "No browser available to open the download link.", Toast.LENGTH_SHORT).show()
            }
        }
    }
}
