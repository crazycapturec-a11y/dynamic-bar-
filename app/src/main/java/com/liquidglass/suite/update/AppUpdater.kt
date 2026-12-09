package com.liquidglass.suite.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.liquidglass.suite.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

/** One phone release on GitHub (tag `v1.32`, asset `LiquidGlass.apk`). */
data class Release(
    val version: String,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
    val page: String,
)

/** What the Settings banner shows. */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class Ready(val release: Release, val file: File) : UpdateState
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

/** Pure release logic, unit tested. */
object UpdateLogic {
    private val PHONE_TAG = Regex("^v(\\d+(?:\\.\\d+)*)$")

    /**
     * An update may only come from GitHub itself: the release API, the download
     * link on github.com, and whatever CDN host it redirects to. GitHub has
     * served assets from `objects.githubusercontent.com`,
     * `release-assets.githubusercontent.com` and `github-releases.githubusercontent.com`
     * over the years, so any `*.githubusercontent.com` is accepted and the rest
     * is refused before a byte is downloaded (an http link, a mirror, a
     * look-alike host such as github.com.evil.example).
     */
    private val GITHUB_HOSTS = setOf("github.com", "api.github.com")
    private const val GITHUB_CDN_SUFFIX = ".githubusercontent.com"

    /** True for an https URL on GitHub or its release CDN. */
    fun isAllowedDownloadUrl(url: String): Boolean = runCatching {
        val parsed = URI(url.trim())
        val host = parsed.host?.lowercase() ?: return@runCatching false
        parsed.scheme?.lowercase() == "https" &&
            (host in GITHUB_HOSTS || host.endsWith(GITHUB_CDN_SUFFIX))
    }.getOrDefault(false)

    /** "v1.32" → [1, 32]; Mac tags (`mac-v1.5`) and anything else → null. */
    fun versionOf(tag: String): List<Int>? =
        PHONE_TAG.matchEntire(tag.trim())?.groupValues?.get(1)?.split('.')?.map { it.toInt() }

    fun parse(name: String): List<Int> =
        name.trim().removePrefix("v").split('.').map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

    /** True when [candidate] is a later version than [current] ("1.4" < "1.31" < "1.32"). */
    fun isNewer(candidate: List<Int>, current: List<Int>): Boolean {
        for (i in 0 until maxOf(candidate.size, current.size)) {
            val a = candidate.getOrElse(i) { 0 }
            val b = current.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** The newest published phone release with an APK, from the GitHub releases list. */
    fun latest(json: String): Release? {
        val list = JSONArray(json)
        var best: Release? = null
        var bestVersion: List<Int>? = null
        for (i in 0 until list.length()) {
            val item = list.getJSONObject(i)
            if (item.optBoolean("draft") || item.optBoolean("prerelease")) continue
            val tag = item.optString("tag_name")
            val version = versionOf(tag) ?: continue
            val assets = item.optJSONArray("assets") ?: continue
            var url: String? = null
            var size = 0L
            for (j in 0 until assets.length()) {
                val asset = assets.getJSONObject(j)
                val name = asset.optString("name")
                if (name.endsWith(".apk", ignoreCase = true) && (url == null || name == APK_NAME)) {
                    url = asset.optString("browser_download_url")
                    size = asset.optLong("size")
                }
            }
            if (url.isNullOrBlank()) continue
            if (bestVersion == null || isNewer(version, bestVersion)) {
                bestVersion = version
                best = Release(
                    version = version.joinToString("."),
                    notes = shortNotes(item.optString("body")),
                    apkUrl = url,
                    apkSize = size,
                    page = item.optString("html_url"),
                )
            }
        }
        return best
    }

    /** The first few bullet points of the release notes, without Markdown. */
    fun shortNotes(body: String, lines: Int = 4): String =
        body.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("**Full") }
            .map { line ->
                line.removePrefix("- ").removePrefix("* ").replace("**", "").replace("`", "")
                    .replace(Regex("\\[([^]]*)]\\([^)]*\\)"), "$1")
            }
            .take(lines)
            .joinToString("\n")

    const val APK_NAME = "LiquidGlass.apk"
}

/**
 * Updates without going to GitHub, like the Mac app: every time the app opens
 * it asks GitHub for the newest phone release, downloads the APK in the
 * background and shows a banner at the top of Settings. One tap on Install
 * opens Android's own installer.
 */
object AppUpdater {
    private const val RELEASES = "https://api.github.com/repos/crazycapturec-a11y/dynamic-bar-/releases?per_page=30"
    private const val DIR = "updates"
    /** GitHub answers a download with one hop to its CDN; more than that is fishy. */
    private const val MAX_REDIRECTS = 3

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var job: Job? = null

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Set while the user is away allowing "Install unknown apps"; install on return. */
    @Volatile
    private var installWhenAllowed = false

    /** Looks for an update and downloads it. [manual] shows "Up to date" / errors. */
    fun check(context: Context, manual: Boolean = false) {
        if (BuildConfig.PLAY_STORE) return
        val app = context.applicationContext
        if (job?.isActive == true) return
        val current = _state.value
        if (!manual && (current is UpdateState.Ready || current is UpdateState.Downloading)) return
        job = scope.launch {
            if (manual || current !is UpdateState.Ready) _state.value = UpdateState.Checking
            val release = runCatching { fetchLatest() }.getOrElse {
                _state.value = if (manual) UpdateState.Failed("Couldn\u2019t reach GitHub. Check your internet.") else UpdateState.Idle
                return@launch
            }
            if (release == null ||
                !UpdateLogic.isNewer(UpdateLogic.parse(release.version), UpdateLogic.parse(BuildConfig.VERSION_NAME))
            ) {
                clearDownloads(app, keep = null)
                _state.value = if (manual) UpdateState.UpToDate else UpdateState.Idle
                return@launch
            }
            download(app, release)
        }
    }

    /**
     * GET with a checked, limited redirect chain: GitHub answers a release
     * download with a 302 to its CDN, so redirects have to be followed, but
     * every hop is validated first instead of letting HttpURLConnection hop
     * wherever it likes (including to http://).
     */
    private fun openChecked(
        url: String,
        accept: String? = null,
        connectTimeout: Int = 15_000,
        readTimeout: Int = 30_000,
    ): HttpURLConnection? {
        var current = url
        repeat(MAX_REDIRECTS + 1) {
            if (!UpdateLogic.isAllowedDownloadUrl(current)) return null
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                this.connectTimeout = connectTimeout
                this.readTimeout = readTimeout
                instanceFollowRedirects = false
                accept?.let { setRequestProperty("Accept", it) }
                setRequestProperty("User-Agent", "Lidox/${BuildConfig.VERSION_NAME}")
            }
            val code = connection.responseCode
            if (code in 300..399) {
                val next = connection.getHeaderField("Location")
                connection.disconnect()
                if (next.isNullOrBlank()) return null
                current = runCatching { URI(current).resolve(next).toString() }.getOrNull() ?: return null
                return@repeat
            }
            return connection
        }
        return null
    }

    private fun fetchLatest(): Release? {
        val connection = openChecked(
            RELEASES,
            accept = "application/vnd.github+json",
            connectTimeout = 15_000,
            readTimeout = 20_000,
        ) ?: error("blocked host")
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${connection.responseCode}")
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            return UpdateLogic.latest(body)
        } finally {
            connection.disconnect()
        }
    }

    private fun download(context: Context, release: Release) {
        val dir = File(context.cacheDir, DIR).apply { mkdirs() }
        val target = File(dir, "LiquidGlass-${release.version}.apk")
        clearDownloads(context, keep = target)
        if (target.exists() && (release.apkSize <= 0 || target.length() == release.apkSize) && isValid(context, target)) {
            _state.value = UpdateState.Ready(release, target)
            return
        }
        _state.value = UpdateState.Downloading(release, 0f)
        val part = File(dir, target.name + ".part")
        val result = runCatching {
            val connection = openChecked(release.apkUrl) ?: error("blocked host")
            try {
                if (connection.responseCode != HttpURLConnection.HTTP_OK) error("HTTP ${connection.responseCode}")
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
                connection.inputStream.use { input ->
                    part.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        var done = 0L
                        var shown = -1
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            done += read
                            if (total > 0) {
                                val percent = (done * 100 / total).toInt()
                                if (percent != shown) {
                                    shown = percent
                                    _state.value = UpdateState.Downloading(release, (done.toFloat() / total).coerceIn(0f, 1f))
                                }
                            }
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            target.delete()
            if (!part.renameTo(target)) error("rename")
            // GitHub reports the asset size in the release list: a short or long
            // file is a broken or substituted download, so drop it before the
            // (slower) signature check.
            if (release.apkSize > 0 && target.length() != release.apkSize) {
                target.delete()
                error("The download was cut short")
            }
            if (!isValid(context, target)) {
                target.delete()
                error("The download was damaged")
            }
        }
        _state.value = if (result.isSuccess) {
            UpdateState.Ready(release, target)
        } else {
            part.delete()
            UpdateState.Failed("Download failed. Tap to try again.", release)
        }
    }

    /**
     * The APK must be ours, newer than what is installed, and signed by the
     * same certificate. The package name and version alone prove nothing: any
     * APK can claim both. Without this check a substituted download would be
     * offered to the user with the app's own "Install" button.
     */
    @Suppress("DEPRECATION")
    private fun isValid(context: Context, file: File): Boolean {
        val pm = context.packageManager
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            PackageManager.GET_SIGNATURES
        }
        return runCatching {
            val archive = pm.getPackageArchiveInfo(file.path, flags)
            val installed = pm.getPackageInfo(context.packageName, flags)
            val ours = installed.signerDigests()
            val theirs = archive?.signerDigests().orEmpty()
            archive != null && archive.packageName == context.packageName &&
                PackageInfoCompat.getLongVersionCode(archive) > PackageInfoCompat.getLongVersionCode(installed) &&
                ours.isNotEmpty() && theirs.any { it in ours }
        }.getOrDefault(false)
    }

    /** SHA-256 of every signing certificate, so two APKs can be compared safely. */
    @Suppress("DEPRECATION")
    private fun android.content.pm.PackageInfo.signerDigests(): Set<String> {
        val certificates: Array<android.content.pm.Signature> =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                signingInfo?.apkContentsSigners ?: emptyArray()
            } else {
                @Suppress("DEPRECATION")
                signatures ?: emptyArray()
            }
        return certificates.mapNotNull { signature ->
            runCatching {
                MessageDigest.getInstance("SHA-256")
                    .digest(signature.toByteArray())
                    .joinToString("") { byte -> "%02x".format(byte) }
            }.getOrNull()
        }.toSet()
    }

    private fun clearDownloads(context: Context, keep: File?) {
        File(context.cacheDir, DIR).listFiles()?.forEach { if (it != keep) it.delete() }
    }

    /**
     * Opens Android's installer for the downloaded APK. The first time Android
     * asks the user to allow "Install unknown apps" for Lidox; the installer
     * then opens by itself when they come back ([onResume]).
     */
    fun install(context: Context) {
        if (BuildConfig.PLAY_STORE) return
        val ready = _state.value as? UpdateState.Ready ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            installWhenAllowed = true
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
            return
        }
        installWhenAllowed = false
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", ready.file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            _state.value = UpdateState.Failed("Couldn\u2019t open the installer.", ready.release)
        }
    }

    /** The app came back to the front: finish an install the user just allowed. */
    fun onResume(context: Context) {
        if (BuildConfig.PLAY_STORE) return
        if (installWhenAllowed && context.packageManager.canRequestPackageInstalls()) install(context)
    }
}
