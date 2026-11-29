package com.familyshopping.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.familyshopping.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class AppUpdateInfo(
    val tagName: String,
    val versionName: String,
    val versionCode: Int?,
    val apkUrl: String,
    val assetName: String,
    val assetSizeBytes: Long,
    val releaseNotes: String
)

sealed class UpdateCheckResult {
    data class UpToDate(val currentVersionName: String, val currentVersionCode: Int) : UpdateCheckResult()
    data class Available(val info: AppUpdateInfo, val currentVersionName: String, val currentVersionCode: Int) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdater {

    fun defaultGithubRepo(): String = BuildConfig.GITHUB_REPO.trim()

    fun normalizeRepoSlug(raw: String): String {
        val cleaned = raw.trim()
            .removePrefix("https://github.com/")
            .removePrefix("http://github.com/")
            .removePrefix("github.com/")
            .removeSuffix(".git")
            .trim('/')
        val parts = cleaned.split("/").filter { it.isNotBlank() }
        return if (parts.size >= 2) "${parts[0]}/${parts[1]}" else ""
    }

    fun getCurrentVersion(context: Context): Pair<String, Int> {
        return try {
            val info: PackageInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val name = info.versionName ?: BuildConfig.VERSION_NAME
            val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                info.longVersionCode.toInt()
            } else {
                @Suppress("DEPRECATION")
                info.versionCode
            }
            name to code
        } catch (_: Exception) {
            BuildConfig.VERSION_NAME to BuildConfig.VERSION_CODE
        }
    }

    suspend fun checkForUpdate(context: Context, repoInput: String): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val slug = normalizeRepoSlug(repoInput.ifBlank { defaultGithubRepo() })
            if (slug.isEmpty()) {
                return@withContext UpdateCheckResult.Error("GitHub repo not configured (owner/repo)")
            }
            val (currentName, currentCode) = getCurrentVersion(context)
            try {
                val url = URL("https://api.github.com/repos/$slug/releases/latest")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 10000
                    readTimeout = 10000
                    setRequestProperty("Accept", "application/vnd.github+json")
                    setRequestProperty("User-Agent", "FamilyCart-Android/$currentName")
                }
                val code = conn.responseCode
                val bodyText = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()
                    ?.use { it.readText() }
                    .orEmpty()
                conn.disconnect()

                if (code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(currentName, currentCode)
                }
                if (code !in 200..299) {
                    val msg = runCatching { JSONObject(bodyText).optString("message") }.getOrNull()
                        ?.takeIf { it.isNotBlank() } ?: "GitHub HTTP $code"
                    return@withContext UpdateCheckResult.Error(msg)
                }

                val json = JSONObject(bodyText)
                val tagName = json.optString("tag_name", "").trim()
                val releaseNotes = json.optString("body", "").trim()
                val assets = json.optJSONArray("assets")

                var apkUrl = ""
                var assetName = "FamilyCart.apk"
                var assetSize = 0L
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url", "").trim()
                            assetName = name
                            assetSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                if (apkUrl.isEmpty()) {
                    return@withContext UpdateCheckResult.Error("No .apk found in latest release ($tagName)")
                }

                val remoteVersionCode = Regex("""versionCode:\s*(\d+)""", RegexOption.IGNORE_CASE)
                    .find(releaseNotes)
                    ?.groupValues
                    ?.getOrNull(1)
                    ?.toIntOrNull()
                val remoteVersionName = tagName
                    .removePrefix("android-")
                    .removePrefix("v")
                    .ifBlank { tagName }

                val hasNewer = when {
                    remoteVersionCode != null -> remoteVersionCode > currentCode
                    else -> compareVersions(remoteVersionName, currentName) > 0
                }

                if (!hasNewer) {
                    UpdateCheckResult.UpToDate(currentName, currentCode)
                } else {
                    UpdateCheckResult.Available(
                        info = AppUpdateInfo(
                            tagName = tagName,
                            versionName = remoteVersionName,
                            versionCode = remoteVersionCode,
                            apkUrl = apkUrl,
                            assetName = assetName,
                            assetSizeBytes = assetSize,
                            releaseNotes = releaseNotes
                        ),
                        currentVersionName = currentName,
                        currentVersionCode = currentCode
                    )
                }
            } catch (e: Exception) {
                UpdateCheckResult.Error(e.localizedMessage ?: "Failed to check GitHub releases")
            }
        }

    suspend fun downloadUpdateApk(
        context: Context,
        apkUrl: String,
        onProgress: (Float?) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
            updatesDir.listFiles()?.forEach { runCatching { it.delete() } }
            val targetFile = File(updatesDir, "FamilyCart-update.apk")

            val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = 15000
                readTimeout = 30000
                setRequestProperty("User-Agent", "FamilyCart-Android")
            }
            val status = conn.responseCode
            if (status !in 200..299) {
                conn.disconnect()
                return@withContext Result.failure(IllegalStateException("Download HTTP $status"))
            }

            val totalBytes = conn.contentLengthLong
            var downloaded = 0L
            conn.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(8192)
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0) {
                            onProgress((downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f))
                        } else {
                            onProgress(null)
                        }
                    }
                }
            }
            conn.disconnect()

            if (!targetFile.exists() || targetFile.length() < 100_000L) {
                return@withContext Result.failure(IllegalStateException("Downloaded APK is incomplete"))
            }
            Result.success(targetFile)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun canInstallPackages(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }
    }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun installApk(context: Context, apkFile: File): Result<Unit> {
        return runCatching {
            val contentUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(contentUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(installIntent)
        }
    }

    private fun compareVersions(a: String, b: String): Int {
        val partsA = a.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val partsB = b.split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
