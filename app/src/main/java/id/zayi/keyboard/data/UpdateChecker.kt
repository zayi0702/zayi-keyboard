package id.zayi.keyboard.data

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import id.zayi.keyboard.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

@Serializable
data class GithubAsset(
    val name: String = "",
    val browser_download_url: String = "",
    val size: Long = 0,
    /** GitHub's own file record, "sha256:<64 hex>", when present. */
    val digest: String? = null,
)

/** SHA-256 hex from a GitHub asset digest field, or null when absent or bad. */
fun parseGithubAssetDigest(digest: String?): String? =
    digest?.trim()?.let {
        Regex("""(?i)^sha256:([0-9a-f]{64})$""").find(it)?.groupValues?.get(1)?.lowercase()
    }

/** SHA-256 hex from a "SHA-256: <64 hex>" line in release notes, or null. */
fun parseReleaseNotesSha256(body: String?): String? =
    Regex("""(?i)sha-?256[:\s]*([0-9a-f]{64})""")
        .find(body.orEmpty())?.groupValues?.get(1)?.lowercase()

/**
 * The hash to check a download against. GitHub's asset record wins;
 * the release-notes line is the fallback for older releases.
 */
fun preferredUpdateSha256(assetDigest: String?, releaseBody: String?): String? =
    parseGithubAssetDigest(assetDigest) ?: parseReleaseNotesSha256(releaseBody)

@Serializable
data class GithubRelease(
    val tag_name: String = "",
    val name: String? = null,
    val body: String? = null,
    val assets: List<GithubAsset> = emptyList(),
)

/** Plain words when an update download fails. */
const val UPDATE_DOWNLOAD_FAILED_MESSAGE =
    "The update did not download. Check your connection and try again."

/** Plain words when the installer cannot be opened. */
const val UPDATE_INSTALL_FAILED_MESSAGE =
    "The update could not be opened for install. " +
        "Tap Install update to try again. The download is kept."

/** Plain words when an update file does not check out. */
const val UPDATE_CHECK_FAILED_MESSAGE =
    "This update could not be checked. It was not installed. " +
        "Try again later."

/**
 * Release notes as plain words for the update dialog: markdown
 * marks stripped, links kept as their words, and the hash line
 * removed. The hash is checked in code, never shown.
 */
fun plainReleaseNotes(body: String?): String {
    val lines = body.orEmpty().lines().mapNotNull { raw ->
        var line = raw.trim()
        // The hash line is for the checker, not the viewer.
        if (Regex("""(?i)sha-?256[:\s]*[0-9a-f]{64}""")
                .containsMatchIn(line)
        ) return@mapNotNull null
        if (line.matches(Regex("""[-*_]{3,}"""))) return@mapNotNull null
        line = line.replace(Regex("""^#{1,6}\s*"""), "")
        line = line.replace(Regex("""^>\s?"""), "")
        line = line.replace(Regex("""^[-*+]\s+"""), "• ")
        line = line.replace(Regex("""^\d+[.)]\s+"""), "• ")
        line = line.replace(Regex("""!\[([^]]*)]\([^)]*\)"""), "$1")
        line = line.replace(Regex("""\[([^]]+)]\([^)]*\)"""), "$1")
        line = line.replace("**", "").replace("__", "")
        line = line.replace("*", "").replace("`", "")
        line.trim()
    }
    return lines.joinToString("\n")
        .replace(Regex("""\n{3,}"""), "\n\n")
        .trim()
}

/** Quiet update checks run at launch when due, then every six hours. */
const val UPDATE_CHECK_INTERVAL_MS = 6L * 60L * 60L * 1000L

/** Numeric dotted compare: 0.10.0 is newer than 0.9.9. */
fun isNewerVersion(latest: String, current: String): Boolean {
    fun parts(v: String) = v.trim().removePrefix("v").substringBefore('-')
        .split('.').map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
    val a = parts(latest)
    val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }
        val y = b.getOrElse(i) { 0 }
        if (x != y) return x > y
    }
    return false
}

/**
 * Version to mark with a dot, or null. A saved version stops
 * counting as soon as the installed app catches up with it, so
 * the dot clears after the update without another network check.
 */
fun updateBadgeVersion(savedVersion: String, currentVersion: String): String? =
    savedVersion.trim().removePrefix("v").takeIf {
        it.isNotBlank() && isNewerVersion(it, currentVersion)
    }

/**
 * Main update button label. Once an update is known, the
 * button downloads it in one tap instead of checking again.
 */
fun updateButtonLabel(
    availableVersion: String?,
    checking: Boolean,
    downloading: Boolean,
    downloadedVersion: String? = null,
): String = when {
    downloading -> "Downloading update"
    checking -> "Checking"
    downloadedVersion != null &&
        (availableVersion == null || downloadedVersion == availableVersion) ->
        "Install update $downloadedVersion"
    availableVersion != null -> "Download update $availableVersion"
    else -> "Check for updates"
}

/** True when a quiet check is due. A moved-back clock waits. */
fun updateCheckDue(
    lastCheckMs: Long,
    nowMs: Long,
    intervalMs: Long = UPDATE_CHECK_INTERVAL_MS,
): Boolean = lastCheckMs <= 0L ||
    (nowMs >= lastCheckMs && nowMs - lastCheckMs >= intervalMs)


/** Why an update check failed, in plain words for the viewer. */
class UpdateCheckException(message: String) : Exception(message)

const val UPDATE_RATE_LIMITED_MESSAGE =
    "Could not check for updates. Too many checks from this " +
        "connection right now. Wait a while, or try Wi-Fi."
const val UPDATE_NO_CONNECTION_MESSAGE =
    "Could not check for updates. Check your connection " +
        "and try again."
const val UPDATE_TIMEOUT_MESSAGE =
    "Could not check for updates. The answer took too long. " +
        "Try again in a moment."
const val UPDATE_SERVER_MESSAGE =
    "Could not check for updates. Try again later."

/** Plain reason for an HTTP status from GitHub, or null when fine. */
fun updateHttpErrorMessage(code: Int, rateRemaining: String?): String? = when {
    code in 200..299 -> null
    // Unauthenticated API checks share 60/hour per public address.
    // Mobile carriers put many people behind one address, so this
    // is the common failure on phone data.
    code == 429 || (code == 403 && rateRemaining == "0") ->
        UPDATE_RATE_LIMITED_MESSAGE
    code == 403 -> UPDATE_RATE_LIMITED_MESSAGE
    code >= 500 -> UPDATE_SERVER_MESSAGE
    else -> UPDATE_SERVER_MESSAGE
}

/** Plain reason for a network failure while checking. */
fun updateNetworkErrorMessage(e: Throwable): String = when (e) {
    is UnknownHostException -> UPDATE_NO_CONNECTION_MESSAGE
    is SocketTimeoutException -> UPDATE_TIMEOUT_MESSAGE
    else -> UPDATE_NO_CONNECTION_MESSAGE
}

data class AtomRelease(val version: String, val notes: String, val sha256: String?)

/**
 * First entry of the releases Atom feed. The feed lives on
 * github.com, not the API host, so it has no 60/hour API limit.
 * Notes arrive as escaped HTML; tags come off, entities decode.
 */
fun parseReleasesAtom(xml: String): AtomRelease? {
    val entry = Regex("""(?s)<entry>(.*?)</entry>""").find(xml)?.groupValues?.get(1)
        ?: return null
    val tag = Regex("""releases/tag/v?([0-9][0-9A-Za-z.\-]*)""")
        .find(entry)?.groupValues?.get(1) ?: return null
    val content = Regex("""(?s)<content[^>]*>(.*?)</content>""")
        .find(entry)?.groupValues?.get(1).orEmpty()
    // Content is HTML escaped inside XML, so decode the angle
    // brackets first, then strip tags. & is escaped twice.
    val text = content
        .replace("&lt;", "<").replace("&gt;", ">")
        .replace(Regex("""(?i)<br\s*/?>"""), "\n")
        .replace(Regex("""(?i)</(p|li|h[1-6])>"""), "\n")
        .replace(Regex("""(?i)<li[^>]*>"""), "• ")
        .replace(Regex("""<[^>]+>"""), "")
        .replace("&quot;", "\"").replace("&#39;", "'")
        .replace("&amp;", "&").replace("&amp;", "&")
    return AtomRelease(tag, plainReleaseNotes(text), parseReleaseNotesSha256(text))
}

/** Download address for a release file, by the fixed naming rule. */
fun releaseApkUrl(repo: String, version: String): String =
    "https://github.com/$repo/releases/download/v$version/" +
        "zayi-keyboard-$version.apk"

data class UpdateInfo(
    val version: String,
    val changelog: String,
    val apkUrl: String,
    val apkSize: Long,
    /** SHA-256 hex from GitHub's asset record, else the release notes. */
    val sha256: String?,
    /** Second download address when the first fails. */
    val fallbackUrl: String? = null,
)


@Serializable
data class MirrorManifest(
    val version: String = "",
    val notes: String = "",
    val sha256: String? = null,
    val size: Long = 0,
    val apk_file: String = "",
    val github_url: String? = null,
)

/** Own-server update mirror (Reader parity, v1.1.2). */
const val UPDATE_MIRROR_BASE = "https://keyboard.zayi.my.id"

/** Update info from the own-server mirror manifest, or null. */
fun mirrorUpdateInfo(
    manifest: MirrorManifest,
    serverBase: String,
    currentVersion: String,
): UpdateInfo? {
    val latest = manifest.version.trim().removePrefix("v")
    if (latest.isBlank() || !isNewerVersion(latest, currentVersion)) {
        return null
    }
    val base = serverBase.trim().trimEnd('/')
    return UpdateInfo(
        latest,
        plainReleaseNotes(manifest.notes),
        "$base/api/app-update/download",
        manifest.size,
        manifest.sha256?.trim()?.lowercase()
            ?.takeIf { it.matches(Regex("[0-9a-f]{64}")) },
        manifest.github_url?.takeIf { it.isNotBlank() },
    )
}

/**
 * Update check: own-server mirror first, GitHub fallback.
 * The repo is fixed in the app. No token: the repo is public and
 * the APK holds no secrets. The downloaded APK is size-checked, and its
 * SHA-256 is checked against GitHub's asset record when present, else
 * against the hash line in the release notes.
 */
class UpdateChecker(private val context: Context) {
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Returns update info, or null when current.
     *
     * First the GitHub API, with one retry on a passing failure.
     * The API allows 60 unauthenticated checks an hour per public
     * address, and phone carriers share one address across many
     * people, so a 403 there is common on mobile data. When the
     * API path fails for any reason, the releases Atom feed on
     * github.com answers instead: same version, notes, and hash,
     * no API limit. Only when both fail does the viewer see a
     * plain reason, taken from the first failure.
     */
    suspend fun check(
        repo: String,
        serverBase: String = UPDATE_MIRROR_BASE,
    ): UpdateInfo? = withContext(Dispatchers.IO) {
        val clean = repo.trim().trim('/')
        require(clean.count { it == '/' } == 1) {
            "Could not check for updates. Try again later."
        }
        // Own server first: no GitHub limit can block it. When
        // the mirror answers and says current, a GitHub failure
        // after that is not an error for the viewer.
        var mirrorAnswered = false
        try {
            val mirror = checkViaMirror(serverBase)
            mirrorAnswered = true
            if (mirror != null) return@withContext mirror
        } catch (e: UpdateCheckException) {
            // Mirror down: GitHub paths below still answer.
        }
        var firstFailure: UpdateCheckException? = null
        repeat(2) { attempt ->
            try {
                return@withContext checkViaApi(clean)
            } catch (e: UpdateCheckException) {
                if (firstFailure == null) firstFailure = e
                // Rate limit will not clear in a second; go to feed.
                if (e.message == UPDATE_RATE_LIMITED_MESSAGE) {
                    return@withContext try {
                        checkViaAtom(clean, e)
                    } catch (atomFailure: UpdateCheckException) {
                        if (mirrorAnswered) null else throw atomFailure
                    }
                }
                if (attempt == 0) delay(1200)
            }
        }
        try {
            checkViaAtom(clean, firstFailure)
        } catch (e: UpdateCheckException) {
            if (mirrorAnswered) null else throw e
        }
    }

    private fun checkViaMirror(serverBase: String): UpdateInfo? {
        val base = serverBase.trim().trimEnd('/')
        if (base.isBlank()) {
            throw UpdateCheckException(UPDATE_NO_CONNECTION_MESSAGE)
        }
        val body = get("$base/api/app-update", "application/json")
        val manifest = try {
            json.decodeFromString<MirrorManifest>(body)
        } catch (e: Exception) {
            throw UpdateCheckException(UPDATE_SERVER_MESSAGE)
        }
        if (manifest.version.isBlank()) {
            throw UpdateCheckException(UPDATE_SERVER_MESSAGE)
        }
        return mirrorUpdateInfo(manifest, base, BuildConfig.VERSION_NAME)
    }

    private fun get(url: String, accept: String): String {
        val request = Request.Builder().url(url)
            .header("Accept", accept)
            .header("User-Agent", "ZayiKeyboard/${BuildConfig.VERSION_NAME}")
            .build()
        try {
            http.newCall(request).execute().use { resp ->
                updateHttpErrorMessage(
                    resp.code, resp.header("X-RateLimit-Remaining"),
                )?.let { throw UpdateCheckException(it) }
                return resp.body?.string().orEmpty()
            }
        } catch (e: IOException) {
            throw UpdateCheckException(updateNetworkErrorMessage(e))
        }
    }

    private fun checkViaApi(clean: String): UpdateInfo? {
        val body = get(
            "https://api.github.com/repos/$clean/releases/latest",
            "application/vnd.github+json",
        )
        val release = try {
            json.decodeFromString<GithubRelease>(body)
        } catch (e: Exception) {
            throw UpdateCheckException(UPDATE_SERVER_MESSAGE)
        }
        val latest = release.tag_name.trim().removePrefix("v")
        if (latest.isBlank()) throw UpdateCheckException(UPDATE_SERVER_MESSAGE)
        if (!isNewer(latest, BuildConfig.VERSION_NAME)) return null
        val apk = release.assets.firstOrNull { it.name.endsWith(".apk", true) }
            ?: throw UpdateCheckException(UPDATE_SERVER_MESSAGE)
        val sha = preferredUpdateSha256(apk.digest, release.body)
        return UpdateInfo(latest, plainReleaseNotes(release.body),
            apk.browser_download_url, apk.size, sha)
    }

    private fun checkViaAtom(
        clean: String,
        firstFailure: UpdateCheckException?,
    ): UpdateInfo? {
        val xml = try {
            get("https://github.com/$clean/releases.atom",
                "application/atom+xml")
        } catch (e: UpdateCheckException) {
            throw firstFailure ?: e
        }
        val release = parseReleasesAtom(xml)
            ?: throw (firstFailure
                ?: UpdateCheckException(UPDATE_SERVER_MESSAGE))
        if (!isNewer(release.version, BuildConfig.VERSION_NAME)) return null
        // Size is unknown from the feed; the download still checks
        // the hash from the notes before install.
        return UpdateInfo(release.version, release.notes,
            releaseApkUrl(clean, release.version), 0L, release.sha256)
    }

    /** Numeric dotted compare: 0.10.0 is newer than 0.9.9. */
    fun isNewer(latest: String, current: String): Boolean =
        isNewerVersion(latest, current)

    /** A verified update file already on the device. */
    data class DownloadedUpdate(val version: String, val file: File)

    private fun updatesDir(): File {
        val base = context.externalCacheDir ?: context.cacheDir
        return File(base, "updates").apply { mkdirs() }
    }

    /**
     * Verified update APK kept on the device, or null. The
     * file is re-hashed against its sidecar record, so a
     * damaged copy is never offered for install. Copies at
     * or below the installed version, and copies superseded
     * by a newer available version, are removed.
     */
    suspend fun downloadedUpdate(
        availableVersion: String?,
    ): DownloadedUpdate? = withContext(Dispatchers.IO) {
        val dir = updatesDir()
        var best: DownloadedUpdate? = null
        dir.listFiles()?.forEach { file ->
            val version = file.name
                .removePrefix("zayi-keyboard-")
                .removeSuffix(".apk")
            if (!file.name.startsWith("zayi-keyboard-") ||
                !file.name.endsWith(".apk")) return@forEach
            val sidecar = File(dir, file.name + ".verified")
            val stale = !isNewerVersion(version, BuildConfig.VERSION_NAME) ||
                (availableVersion != null &&
                    isNewerVersion(availableVersion, version))
            if (stale) {
                file.delete(); sidecar.delete(); return@forEach
            }
            val record = runCatching { sidecar.readText().trim() }
                .getOrNull()?.split(" ")
            val size = record?.getOrNull(0)?.toLongOrNull()
            val sha = record?.getOrNull(1)
            if (size == null || sha == null || file.length() != size ||
                sha256Hex(file) != sha) {
                file.delete(); sidecar.delete(); return@forEach
            }
            if (best == null || isNewerVersion(version, best!!.version)) {
                best = DownloadedUpdate(version, file)
            }
        }
        best
    }

    /** Download, verify size and SHA-256, return the file ready to install. */
    suspend fun download(info: UpdateInfo, onProgress: (Long, Long) -> Unit): File {
        // Already downloaded and verified: never download again.
        downloadedUpdate(info.version)?.takeIf { it.version == info.version }
            ?.let { cached ->
                val hashOk = info.sha256 == null ||
                    withContext(Dispatchers.IO) {
                        sha256Hex(cached.file) == info.sha256
                    }
                if ((info.apkSize <= 0 || cached.file.length() == info.apkSize) &&
                    hashOk) {
                    onProgress(cached.file.length(), cached.file.length())
                    return cached.file
                }
            }
        try {
            return downloadFrom(info, info.apkUrl, onProgress)
        } catch (e: Exception) {
            val fallback = info.fallbackUrl
                ?.takeIf { it.isNotBlank() && it != info.apkUrl }
                ?: throw e
            // Same size and hash checks on the second address.
            return downloadFrom(info, fallback, onProgress)
        }
    }

    private suspend fun downloadFrom(
        info: UpdateInfo,
        url: String,
        onProgress: (Long, Long) -> Unit,
    ): File =
        withContext(Dispatchers.IO) {
            // External app cache first. Some installers cannot read
            // the private internal cache, and the install then ends
            // with a plain "App not installed" (Bigme B6, 1.11.1).
            // The external cache is still app-owned and needs no
            // permission. Internal cache is the fallback.
            val dir = updatesDir()
            val target = File(dir, "zayi-keyboard-${info.version}.apk")
            val part = File(dir, target.name + ".part")
            // A long download can drop part-way (tunnel, phone
            // data, app closed). The .part file is kept, so the
            // next try resumes from the byte reached with a
            // Range request instead of starting over.
            var done = if (part.exists()) part.length() else 0L
            var total = info.apkSize
            if (total > 0 && done > total) {
                part.delete(); done = 0L
            }
            var lastError: Exception? = null
            for (attempt in 0 until 6) {
                if (total > 0 && done >= total) break
                try {
                    val builder = Request.Builder().url(url)
                        .header("User-Agent",
                            "ZayiKeyboard/${BuildConfig.VERSION_NAME}")
                    if (done > 0) {
                        builder.header("Range", "bytes=$done-")
                    }
                    http.newCall(builder.build()).execute().use { resp ->
                        check(resp.isSuccessful) {
                            UPDATE_DOWNLOAD_FAILED_MESSAGE
                        }
                        val body = resp.body
                            ?: error(UPDATE_DOWNLOAD_FAILED_MESSAGE)
                        if (done > 0 && resp.code == 200) {
                            // Server ignored the range: start over.
                            done = 0L
                            if (part.exists()) part.delete()
                        }
                        if (resp.code == 206) {
                            // Content-Range: bytes start-end/total
                            resp.header("Content-Range")
                                ?.substringAfterLast('/')
                                ?.toLongOrNull()?.let { total = it }
                        } else {
                            body.contentLength().takeIf { it > 0 }
                                ?.let { total = it }
                        }
                        body.byteStream().use { input ->
                            java.io.FileOutputStream(part, done > 0)
                                .use { output ->
                                    val buffer = ByteArray(64 * 1024)
                                    while (true) {
                                        val read = input.read(buffer)
                                        if (read < 0) break
                                        output.write(buffer, 0, read)
                                        done += read
                                        onProgress(done, total)
                                    }
                                }
                        }
                    }
                    if (total <= 0 || done >= total) break
                    // Short body with no error: resume next round.
                } catch (e: Exception) {
                    lastError = e
                    if (attempt == 5) throw e
                    delay(800L * (attempt + 1))
                }
            }
            if (total > 0) check(done == total) {
                UPDATE_CHECK_FAILED_MESSAGE
            }
            if (info.apkSize > 0) check(done == info.apkSize) {
                UPDATE_CHECK_FAILED_MESSAGE
            }
            if (info.sha256 != null) {
                check(sha256Hex(part) == info.sha256) {
                    UPDATE_CHECK_FAILED_MESSAGE
                }
            }
            if (target.exists()) target.delete()
            check(part.renameTo(target)) {
                UPDATE_DOWNLOAD_FAILED_MESSAGE
            }
            // Keep the verified file until it installs or a
            // newer version appears. The sidecar lets a later
            // launch re-verify it without downloading again.
            File(dir, target.name + ".verified").writeText(
                "${target.length()} ${sha256Hex(target)}")
            dir.listFiles()?.forEach { other ->
                if (other.name.startsWith("zayi-keyboard-") &&
                    !other.name.startsWith(target.name)) other.delete()
            }
            target
        }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** True when Android lets this app open the installer. */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
            context.packageManager.canRequestPackageInstalls()

    /** Send the user to the one-time "allow installs" switch. */
    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /**
     * Hand the file to the system installer. Returns false when the
     * handoff itself fails, so the caller can say so in plain words.
     * A failure inside the installer cannot be seen from here.
     *
     * The read grant rides in ClipData as well as the flag. The
     * installer passes the file to a second process to do the
     * install, and the flag alone does not follow it there. Without
     * the ClipData grant that second process cannot read the file
     * and the install ends with "App not installed" (B6, twice).
     */
    fun install(apk: File): Boolean {
        if (!apk.isFile || apk.length() <= 0L) return false
        return try {
            val uri = FileProvider.getUriForFile(
                context, "${context.packageName}.fileprovider", apk)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                addFlags(
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        Intent.FLAG_ACTIVITY_NEW_TASK)
                clipData = ClipData.newUri(
                    context.contentResolver, apk.name, uri)
            }
            // Name the installer package in the grant too, when one
            // answers. Some makers check the grant by package.
            context.packageManager.resolveActivity(intent, 0)
                ?.activityInfo?.packageName?.let { installer ->
                    context.grantUriPermission(
                        installer, uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
            context.startActivity(intent)
            true
        } catch (e: Exception) {
            false
        }
    }
}
