package com.tracker.app.data.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tracker.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class UpdateAvailable(
        val version: String,
        val releaseNotes: String,
        val apkUrl: String,
        val fileName: String,
        val sizeBytes: Long
    ) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class UpdateInstallResult {
    data object InstallerLaunched : UpdateInstallResult()
    data object PermissionRequired : UpdateInstallResult()
    data class Error(val message: String) : UpdateInstallResult()
}

class AppUpdateManager(
    private val context: Context
) {
    suspend fun checkForUpdates(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = normalizeVersion(BuildConfig.VERSION_NAME)
        var conn: HttpURLConnection? = null
        try {
            val url = URL(LATEST_RELEASE_API)
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 15_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Tracker-Android/$currentVersion")
            }

            val code = conn.responseCode
            if (code == 404) {
                return@withContext UpdateCheckResult.Error("No releases published on GitHub yet")
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("Update check failed (HTTP $code)")
            }

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val tagName = json.optString("tag_name", "").trim()
            val remoteVersion = normalizeVersion(tagName)
            if (remoteVersion.isEmpty()) {
                return@withContext UpdateCheckResult.Error("Latest release has no version tag")
            }

            if (compareVersions(remoteVersion, currentVersion) <= 0) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }

            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            var apkName = "Tracker-v$remoteVersion-release.apk"
            var apkSize = 0L

            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.optJSONObject(i) ?: continue
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        apkName = name
                        apkSize = asset.optLong("size", 0L)
                        break
                    }
                }
            }

            if (apkUrl.isNullOrBlank()) {
                return@withContext UpdateCheckResult.Error("Release v$remoteVersion has no APK attached")
            }

            UpdateCheckResult.UpdateAvailable(
                version = remoteVersion,
                releaseNotes = json.optString("body", "").trim(),
                apkUrl = apkUrl,
                fileName = apkName,
                sizeBytes = apkSize
            )
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Could not reach GitHub")
        } finally {
            conn?.disconnect()
        }
    }

    suspend fun downloadAndInstall(
        apkUrl: String,
        fileName: String,
        onProgress: (Int?) -> Unit
    ): UpdateInstallResult = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        // Clean previous APKs to keep cache tidy
        updatesDir.listFiles()?.forEach { old ->
            if (old.name != fileName) old.delete()
        }

        val targetFile = File(updatesDir, fileName)
        var conn: HttpURLConnection? = null
        try {
            val url = URL(apkUrl)
            conn = (url.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "Tracker-Android")
            }

            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext UpdateInstallResult.Error("Download failed (HTTP $code)")
            }

            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            val buffer = ByteArray(16 * 1024)

            conn.inputStream.use { input ->
                targetFile.outputStream().use { output ->
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val pct = ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            onProgress(pct)
                        } else {
                            onProgress(null)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            targetFile.delete()
            return@withContext UpdateInstallResult.Error(e.message ?: "Download failed")
        } finally {
            conn?.disconnect()
        }

        withContext(Dispatchers.Main) {
            launchInstallerOrRequestPermission(targetFile)
        }
    }

    fun installDownloadedApk(fileName: String): UpdateInstallResult {
        val file = File(File(context.cacheDir, "updates"), fileName)
        if (!file.exists()) {
            return UpdateInstallResult.Error("Downloaded APK not found")
        }
        return launchInstallerOrRequestPermission(file)
    }

    private fun launchInstallerOrRequestPermission(apkFile: File): UpdateInstallResult {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !context.packageManager.canRequestPackageInstalls()
        ) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(permIntent)
            return UpdateInstallResult.PermissionRequired
        }

        val apkUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            apkFile
        )
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(apkUri, "application/vnd.android.package-archive")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
        }
        context.startActivity(installIntent)
        return UpdateInstallResult.InstallerLaunched
    }

    companion object {
        const val GITHUB_OWNER = "Goutham-02"
        const val GITHUB_REPO = "fin-tracker-app"
        const val LATEST_RELEASE_API =
            "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

        fun normalizeVersion(raw: String): String {
            return raw.trim()
                .removePrefix("v")
                .removePrefix("V")
                .substringBefore("-")
                .trim()
        }

        fun compareVersions(a: String, b: String): Int {
            val partsA = normalizeVersion(a).split('.').map { it.toIntOrNull() ?: 0 }
            val partsB = normalizeVersion(b).split('.').map { it.toIntOrNull() ?: 0 }
            val maxLen = maxOf(partsA.size, partsB.size)
            for (i in 0 until maxLen) {
                val pa = partsA.getOrElse(i) { 0 }
                val pb = partsB.getOrElse(i) { 0 }
                if (pa != pb) return pa.compareTo(pb)
            }
            return 0
        }
    }
}
