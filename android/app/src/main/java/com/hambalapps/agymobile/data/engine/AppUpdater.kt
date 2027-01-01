package com.hambalapps.agymobile.data.engine

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.hambalapps.agymobile.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class AppReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val changelog: String,
    val isPrerelease: Boolean,
    val publishedAt: String,
    val htmlUrl: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long
)

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: AppReleaseInfo) : UpdateCheckResult
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Error(val message: String) : UpdateCheckResult
}

sealed interface InstallLaunchResult {
    data object Launched : InstallLaunchResult
    data class NeedsUnknownSourcesPermission(val settingsIntent: Intent) : InstallLaunchResult
    data class Error(val message: String) : InstallLaunchResult
}

@Serializable
private data class GitHubReleaseDto(
    @SerialName("tag_name") val tagName: String? = null,
    val name: String? = null,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("html_url") val htmlUrl: String? = null,
    val assets: List<GitHubAssetDto> = emptyList()
)

@Serializable
private data class GitHubAssetDto(
    val name: String? = null,
    val size: Long = 0L,
    @SerialName("browser_download_url") val browserDownloadUrl: String? = null
)

/**
 * Checks GitHub Releases (`Rabkaps/Antigravity-Mobile`) for newer signed APKs,
 * streams updates into `cacheDir/updates/`, and hands them off to Android's package installer.
 */
object AppUpdater {
    const val RELEASES_API_URL =
        "https://api.github.com/repos/Rabkaps/Antigravity-Mobile/releases?per_page=20"
    const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    internal data class ParsedVersion(
        val core: List<Int>,
        val prerelease: List<String>
    )

    internal fun parseVersion(raw: String): ParsedVersion {
        val cleaned = raw.trim().removePrefix("v").removePrefix("V")
            .substringBefore("+")
        val corePart = cleaned.substringBefore("-")
        val prePart = if (cleaned.contains("-")) cleaned.substringAfter("-") else ""
        val core = corePart.split(".").map { segment ->
            segment.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
        }.ifEmpty { listOf(0) }
        val pre = if (prePart.isBlank()) {
            emptyList()
        } else {
            prePart.split(".").filter { it.isNotBlank() }
        }
        return ParsedVersion(core = core, prerelease = pre)
    }

    /**
     * SemVer comparator supporting optional leading `v` and pre-release suffixes:
     * returns positive if [a] > [b], negative if [a] < [b], 0 if equal.
     */
    fun compareVersions(a: String, b: String): Int {
        val va = parseVersion(a)
        val vb = parseVersion(b)
        val maxCore = maxOf(va.core.size, vb.core.size)
        for (i in 0 until maxCore) {
            val ca = va.core.getOrElse(i) { 0 }
            val cb = vb.core.getOrElse(i) { 0 }
            if (ca != cb) return ca.compareTo(cb)
        }
        val aPre = va.prerelease
        val bPre = vb.prerelease
        if (aPre.isEmpty() && bPre.isEmpty()) return 0
        if (aPre.isEmpty()) return 1 // Stable > pre-release
        if (bPre.isEmpty()) return -1 // Pre-release < stable

        val maxPre = maxOf(aPre.size, bPre.size)
        for (i in 0 until maxPre) {
            val sa = aPre.getOrNull(i) ?: return -1
            val sb = bPre.getOrNull(i) ?: return 1
            val na = sa.toIntOrNull()
            val nb = sb.toIntOrNull()
            val cmp = when {
                na != null && nb != null -> na.compareTo(nb)
                na != null -> -1 // Numeric identifiers have lower precedence than non-numeric
                nb != null -> 1
                else -> sa.lowercase().compareTo(sb.lowercase())
            }
            if (cmp != 0) return cmp
        }
        return 0
    }

    suspend fun checkForUpdate(
        currentVersion: String = BuildConfig.VERSION_NAME,
        includePrereleases: Boolean
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(RELEASES_API_URL)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "Antigravity-Mobile/$currentVersion")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext UpdateCheckResult.Error(
                        "Update check failed (HTTP ${response.code})"
                    )
                }
                val body = response.body?.string().orEmpty()
                if (body.isBlank()) {
                    return@withContext UpdateCheckResult.Error("Empty response from GitHub")
                }

                parseReleasesResponse(
                    body = body,
                    currentVersion = currentVersion,
                    includePrereleases = includePrereleases
                )
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Unable to check for updates")
        }
    }

    internal fun parseReleasesResponse(
        body: String,
        currentVersion: String,
        includePrereleases: Boolean
    ): UpdateCheckResult {
        val releases = json.decodeFromString<List<GitHubReleaseDto>>(body)
        val candidates = releases.filter { dto ->
            !dto.draft &&
                !dto.tagName.isNullOrBlank() &&
                (includePrereleases || !dto.prerelease)
        }.mapNotNull { dto ->
            val tag = dto.tagName.orEmpty().trim()
            val apkAsset = dto.assets.firstOrNull { asset ->
                val assetName = asset.name.orEmpty()
                assetName.startsWith("AgyMobile-", ignoreCase = true) &&
                    assetName.endsWith(".apk", ignoreCase = true)
            } ?: dto.assets.firstOrNull { asset ->
                asset.name.orEmpty().endsWith(".apk", ignoreCase = true)
            } ?: return@mapNotNull null

            val downloadUrl = apkAsset.browserDownloadUrl.orEmpty()
            if (downloadUrl.isBlank()) return@mapNotNull null

            val normalizedVer = tag.removePrefix("v").removePrefix("V")
            AppReleaseInfo(
                tagName = tag,
                versionName = normalizedVer,
                title = dto.name?.takeIf { it.isNotBlank() } ?: tag,
                changelog = dto.body?.trim().orEmpty(),
                isPrerelease = dto.prerelease,
                publishedAt = dto.publishedAt.orEmpty(),
                htmlUrl = dto.htmlUrl.orEmpty(),
                apkDownloadUrl = downloadUrl,
                apkFileName = apkAsset.name.orEmpty().ifBlank { "AgyMobile-$normalizedVer.apk" },
                apkSizeBytes = apkAsset.size
            )
        }

        val latest = candidates.maxWithOrNull { a, b ->
            compareVersions(a.tagName, b.tagName)
        }

        return if (latest != null && compareVersions(latest.tagName, currentVersion) > 0) {
            UpdateCheckResult.UpdateAvailable(latest)
        } else {
            UpdateCheckResult.UpToDate(currentVersion)
        }
    }

    suspend fun downloadApk(
        context: Context,
        release: AppReleaseInfo,
        onProgress: (Float) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
        updatesDir.listFiles()?.forEach { file ->
            runCatching { file.delete() }
        }

        val safeName = release.apkFileName
            .replace(Regex("[^A-Za-z0-9._-]"), "_")
            .ifBlank { "AgyMobile-${release.versionName}.apk" }
        val finalFile = File(updatesDir, safeName)
        val tempFile = File(updatesDir, "$safeName.tmp")

        val request = Request.Builder()
            .url(release.apkDownloadUrl)
            .header("Accept", "application/octet-stream")
            .header("User-Agent", "Antigravity-Mobile/${BuildConfig.VERSION_NAME}")
            .build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                error("Download failed (HTTP ${response.code})")
            }
            val body = response.body ?: error("Empty APK download response")
            val totalBytes = if (body.contentLength() > 0L) body.contentLength() else release.apkSizeBytes
            var downloaded = 0L
            var lastReported = -1f

            body.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        if (totalBytes > 0L) {
                            val fraction = (downloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
                            if (fraction - lastReported >= 0.01f || fraction >= 1f) {
                                lastReported = fraction
                                onProgress(fraction)
                            }
                        }
                    }
                    output.flush()
                }
            }
        }

        if (finalFile.exists()) finalFile.delete()
        if (!tempFile.renameTo(finalFile)) {
            tempFile.copyTo(finalFile, overwrite = true)
            tempFile.delete()
        }
        onProgress(1f)
        finalFile
    }

    fun launchApkInstaller(context: Context, apkFile: File): InstallLaunchResult {
        if (!apkFile.exists()) {
            return InstallLaunchResult.Error("Downloaded APK file is missing")
        }
        return runCatching {
            if (!context.packageManager.canRequestPackageInstalls()) {
                val settingsIntent = Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return InstallLaunchResult.NeedsUnknownSourcesPermission(settingsIntent)
            }

            val apkUri = FileProvider.getUriForFile(
                context,
                "${BuildConfig.APPLICATION_ID}.fileprovider",
                apkFile
            )
            val installIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(apkUri, "application/vnd.android.package-archive")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(installIntent)
            InstallLaunchResult.Launched
        }.getOrElse { err ->
            InstallLaunchResult.Error(err.message ?: "Failed to launch installer")
        }
    }
}
