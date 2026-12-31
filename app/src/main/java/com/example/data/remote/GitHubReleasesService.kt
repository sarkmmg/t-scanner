package com.example.data.remote

import com.example.config.AppConfig
import com.example.data.model.GitHubReleaseInfo
import com.example.data.util.ChangelogParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

class GitHubReleasesService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()
) {

    suspend fun fetchRecentReleases(repoPath: String): List<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        val cleanRepo = repoPath.trim().removePrefix("https://github.com/").trim('/')
        require(cleanRepo.contains("/")) { "GitHub რეპოზიტორიის ფორმატი უნდა იყოს sarkmmg/t-scanner" }

        val latestUrl = "${AppConfig.GITHUB_API_BASE_URL}repos/$cleanRepo/releases/latest"
        val releasesUrl = "${AppConfig.GITHUB_API_BASE_URL}repos/$cleanRepo/releases?per_page=10"

        val latestRelease = runCatching { fetchJsonObject(latestUrl)?.let(::parseReleaseObject) }.getOrNull()
        val releasesList = fetchJsonArray(releasesUrl)

        val merged = linkedMapOf<String, GitHubReleaseInfo>()
        if (latestRelease != null && latestRelease.tagName.isNotBlank()) {
            merged[latestRelease.tagName] = latestRelease
        }
        if (releasesList != null) {
            for (i in 0 until releasesList.length()) {
                val obj = releasesList.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
                val parsed = parseReleaseObject(obj)
                if (parsed.tagName.isNotBlank() && parsed.tagName !in merged) {
                    merged[parsed.tagName] = parsed
                }
            }
        }

        if (merged.isEmpty()) {
            throw IllegalStateException("GitHub Releases ვერ მოიძებნა ($cleanRepo)")
        }
        merged.values.toList()
    }

    suspend fun downloadApk(
        apkUrl: String,
        targetFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long, percent: Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        require(apkUrl.isNotBlank()) { "APK გადმოწერის ბმული ცარიელია." }

        targetFile.parentFile?.mkdirs()
        val tempFile = File(targetFile.parentFile, "${targetFile.name}.part")
        if (tempFile.exists()) tempFile.delete()

        val downloadClient = client.newBuilder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val request = Request.Builder()
            .url(apkUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "TScanner-Android")
            .get()
            .build()

        try {
            downloadClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    throw IllegalStateException("APK გადმოწერის შეცდომა (HTTP ${response.code})")
                }
                val body = response.body
                    ?: throw IllegalStateException("სერვერმა ცარიელი APK პასუხი დააბრუნა")

                val totalBytes = body.contentLength()
                var downloadedBytes = 0L
                var lastReportedPercent = -1
                var lastReportedBytes = 0L

                onProgress(0L, totalBytes, 0)

                body.byteStream().use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            coroutineContext.ensureActive()
                            val bytesRead = input.read(buffer)
                            if (bytesRead == -1) break
                            output.write(buffer, 0, bytesRead)
                            downloadedBytes += bytesRead

                            val percent = if (totalBytes > 0L) {
                                ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            } else {
                                0
                            }
                            if (percent != lastReportedPercent || downloadedBytes - lastReportedBytes >= 64 * 1024) {
                                lastReportedPercent = percent
                                lastReportedBytes = downloadedBytes
                                onProgress(downloadedBytes, totalBytes, percent)
                            }
                        }
                        output.flush()
                    }
                }

                if (downloadedBytes <= 0L) {
                    throw IllegalStateException("გადმოწერილი APK ფაილი ცარიელია")
                }

                if (targetFile.exists()) targetFile.delete()
                if (!tempFile.renameTo(targetFile)) {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                }

                val finalTotal = if (totalBytes > 0L) totalBytes else downloadedBytes
                onProgress(downloadedBytes, finalTotal, 100)
                targetFile
            }
        } catch (e: CancellationException) {
            tempFile.delete()
            throw e
        } catch (e: Exception) {
            tempFile.delete()
            throw e
        }
    }

    private fun fetchJsonArray(url: String): JSONArray? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "TScanner-Android")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                if (response.code == 404) return null
                throw IllegalStateException("GitHub API შეცდომა (HTTP ${response.code})")
            }
            val body = response.body?.string().orEmpty()
            return JSONArray(body)
        }
    }

    private fun fetchJsonObject(url: String): JSONObject? {
        val request = Request.Builder()
            .url(url)
            .header("Accept", "application/vnd.github+json")
            .header("User-Agent", "TScanner-Android")
            .get()
            .build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) return null
            val body = response.body?.string().orEmpty()
            return JSONObject(body)
        }
    }

    private fun parseReleaseObject(obj: JSONObject): GitHubReleaseInfo {
        val tagName = obj.optString("tag_name", "")
        val version = ChangelogParser.normalizeVersion(tagName)
        val title = obj.optString("name", "").ifBlank { tagName }
        val publishedAt = obj.optString("published_at", "").take(10)
        val htmlUrl = obj.optString("html_url", "")
        val rawBody = obj.optString("body", "")

        var apkUrl: String? = null
        var apkName: String? = null
        val assets = obj.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name", "")
                if (name.endsWith(".apk", ignoreCase = true)) {
                    apkName = name
                    apkUrl = asset.optString("browser_download_url", "").ifBlank { null }
                    break
                }
            }
        }

        return GitHubReleaseInfo(
            tagName = tagName,
            version = version,
            title = title,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl,
            apkDownloadUrl = apkUrl,
            apkAssetName = apkName,
            sha256Checksum = ChangelogParser.extractSha256(rawBody),
            rawBody = rawBody,
            changelog = ChangelogParser.parse(rawBody)
        )
    }
}
