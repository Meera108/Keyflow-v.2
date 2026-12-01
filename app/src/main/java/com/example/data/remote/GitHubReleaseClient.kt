package com.example.data.remote

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Locale

object GitHubReleaseClient {

    private const val CONNECT_TIMEOUT_MS = 7000
    private const val READ_TIMEOUT_MS = 7000
    private const val MAX_JSON_BYTES = 256_000

    sealed interface ParsedGitHubTarget {
        data class LatestRelease(val owner: String, val repo: String, val originalUrl: String) : ParsedGitHubTarget
        data class TaggedRelease(val owner: String, val repo: String, val tag: String, val originalUrl: String) : ParsedGitHubTarget
        data class DirectApiUrl(val apiUrl: String, val originalUrl: String) : ParsedGitHubTarget
    }

    fun parseGitHubReleaseUrl(rawUrl: String): ParsedGitHubTarget? {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return null
        val uri = runCatching { URI(trimmed) }.getOrNull() ?: return null
        val host = (uri.host ?: "").lowercase(Locale.US)
        val segments = (uri.path ?: "")
            .split('/')
            .filter { it.isNotBlank() }

        if (host == "api.github.com") {
            return if (segments.size >= 4 && segments[0] == "repos") {
                ParsedGitHubTarget.DirectApiUrl(trimmed, trimmed)
            } else {
                null
            }
        }

        if (host == "github.com" || host == "www.github.com") {
            if (segments.size < 2) return null
            val owner = segments[0]
            val repo = segments[1].removeSuffix(".git")
            if (owner.isBlank() || repo.isBlank()) return null

            if (segments.size >= 5 && segments[2] == "releases" &&
                (segments[3] == "tag" || segments[3] == "download")
            ) {
                return ParsedGitHubTarget.TaggedRelease(
                    owner = owner,
                    repo = repo,
                    tag = segments[4],
                    originalUrl = trimmed
                )
            }
            return ParsedGitHubTarget.LatestRelease(
                owner = owner,
                repo = repo,
                originalUrl = trimmed
            )
        }
        return null
    }

    fun buildApiEndpoint(target: ParsedGitHubTarget): String = when (target) {
        is ParsedGitHubTarget.LatestRelease ->
            "https://api.github.com/repos/${target.owner}/${target.repo}/releases/latest"
        is ParsedGitHubTarget.TaggedRelease ->
            "https://api.github.com/repos/${target.owner}/${target.repo}/releases/tags/${target.tag}"
        is ParsedGitHubTarget.DirectApiUrl -> target.apiUrl
    }

    suspend fun fetchReleaseInfo(rawUrl: String): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        val target = parseGitHubReleaseUrl(rawUrl)
            ?: return@withContext Result.failure(
                IllegalArgumentException("Valid GitHub Release HTTPS link daalein (e.g. https://github.com/user/repo/releases/latest)")
            )

        val apiUrl = buildApiEndpoint(target)
        val jsonResult = httpGetText(apiUrl)
        jsonResult.fold(
            onSuccess = { body ->
                runCatching {
                    var info = parseGitHubReleaseJson(body, sourceUrl = rawUrl.trim())
                    if (info.apkSizeBytes <= 0L && info.apkDownloadUrl.endsWith(".apk", ignoreCase = true)) {
                        val probedBytes = probeContentLengthBytes(info.apkDownloadUrl)
                        if (probedBytes > 0L) {
                            info = info.copy(apkSizeBytes = probedBytes)
                        }
                    }
                    info
                }
            },
            onFailure = { error ->
                // Fallback if developer pasted a direct GitHub .apk download link and API rate-limited or tag missing
                val trimmed = rawUrl.trim()
                if (trimmed.contains("/releases/download/", ignoreCase = true) ||
                    trimmed.endsWith(".apk", ignoreCase = true)
                ) {
                    val bytes = probeContentLengthBytes(trimmed)
                    val tagGuess = (target as? ParsedGitHubTarget.TaggedRelease)?.tag ?: "Latest"
                    val fileName = trimmed.substringAfterLast('/').ifBlank { "KeyFlow-Update.apk" }
                    Result.success(
                        GitHubReleaseInfo(
                            sourceUrl = trimmed,
                            tagName = tagGuess,
                            versionName = extractVersionName(tagGuess),
                            apkAssetName = fileName,
                            apkSizeBytes = bytes,
                            releaseHtmlUrl = trimmed.substringBefore("/releases/download/") + "/releases",
                            apkDownloadUrl = trimmed
                        )
                    )
                } else {
                    Result.failure(error)
                }
            }
        )
    }

    suspend fun prepareCompliantReleaseUpdate(
        configuredUrl: String,
        cachedRelease: GitHubReleaseInfo?,
        onProgress: (UpdateProgressState.Preparing) -> Unit
    ): Result<GitHubReleaseInfo> = withContext(Dispatchers.IO) {
        val cleanUrl = configuredUrl.trim().ifBlank { cachedRelease?.sourceUrl.orEmpty() }
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(
                IllegalStateException("Update not available yet.")
            )
        }

        val initialSizeLabel = cachedRelease?.sizeMbText.orEmpty()
        onProgress(
            UpdateProgressState.Preparing(
                percent = 12,
                totalSizeMb = initialSizeLabel,
                statusText = "Starting update..."
            )
        )

        val fetchedResult = fetchReleaseInfo(cleanUrl)
        val info = fetchedResult.getOrElse { err ->
            if (cachedRelease != null && cachedRelease.apkDownloadUrl.isNotBlank()) {
                cachedRelease
            } else {
                return@withContext Result.failure(err)
            }
        }

        val knownMb = info.sizeMbText
        onProgress(
            UpdateProgressState.Preparing(
                percent = 45,
                totalSizeMb = knownMb,
                statusText = "v${info.displayVersion}"
            )
        )
        delay(180L)

        var resolvedInfo = info
        val targetDownload = info.apkDownloadUrl.ifBlank { info.releaseHtmlUrl }
        if (targetDownload.startsWith("https://", ignoreCase = true)) {
            onProgress(
                UpdateProgressState.Preparing(
                    percent = 72,
                    totalSizeMb = resolvedInfo.sizeMbText,
                    statusText = "Preparing update..."
                )
            )
            val liveBytes = probeContentLengthBytes(targetDownload)
            if (liveBytes > 0L && resolvedInfo.apkSizeBytes <= 0L) {
                resolvedInfo = resolvedInfo.copy(apkSizeBytes = liveBytes)
            }
        }

        onProgress(
            UpdateProgressState.Preparing(
                percent = 100,
                totalSizeMb = resolvedInfo.sizeMbText,
                statusText = "Update ready"
            )
        )
        delay(160L)
        Result.success(resolvedInfo)
    }

    fun parseGitHubReleaseJson(rawJson: String, sourceUrl: String): GitHubReleaseInfo {
        val parsed = parseJsonValue(rawJson, JsonCursor(0))
        val root = parsed as? Map<*, *>
            ?: throw IllegalArgumentException("Unexpected GitHub Release JSON format")

        val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
        val releaseName = (root["name"] as? String)?.trim().orEmpty()
        val htmlUrl = (root["html_url"] as? String)?.trim().orEmpty()
            .ifBlank { sourceUrl }
        val body = (root["body"] as? String)?.trim().orEmpty().take(300)

        val rawAssets = root["assets"] as? List<*> ?: emptyList<Any?>()
        val assetMaps = rawAssets.mapNotNull { it as? Map<*, *> }

        val apkAsset = assetMaps.firstOrNull { asset ->
            val name = (asset["name"] as? String).orEmpty()
            name.endsWith(".apk", ignoreCase = true)
        } ?: assetMaps.firstOrNull()

        val assetName = (apkAsset?.get("name") as? String)?.trim().orEmpty()
        val assetSize = when (val sizeVal = apkAsset?.get("size")) {
            is Number -> sizeVal.toLong()
            is String -> sizeVal.toLongOrNull() ?: 0L
            else -> 0L
        }
        val downloadUrl = (apkAsset?.get("browser_download_url") as? String)?.trim().orEmpty()
            .ifBlank { htmlUrl }

        val versionCandidate = extractVersionName(tagName.ifBlank { releaseName })
        return GitHubReleaseInfo(
            sourceUrl = sourceUrl,
            tagName = tagName.ifBlank { releaseName.ifBlank { "Latest" } },
            versionName = versionCandidate,
            apkAssetName = assetName.ifBlank { "GitHub Release" },
            apkSizeBytes = assetSize.coerceAtLeast(0L),
            releaseHtmlUrl = htmlUrl,
            apkDownloadUrl = downloadUrl,
            releaseNotes = body
        )
    }

    fun extractVersionName(rawTag: String): String {
        val cleaned = rawTag.trim()
            .removePrefix("v")
            .removePrefix("V")
        val match = Regex("""\d+(?:\.\d+)+""").find(cleaned)
        return match?.value ?: cleaned.take(20)
    }

    fun isNewerVersion(candidateVersion: String, installedVersion: String): Boolean {
        val a = parseVersionParts(candidateVersion)
        val b = parseVersionParts(installedVersion)
        if (a.isEmpty() || b.isEmpty()) return false
        val maxLen = maxOf(a.size, b.size)
        for (i in 0 until maxLen) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av > bv
        }
        return false
    }

    private fun parseVersionParts(raw: String): List<Int> {
        val extracted = extractVersionName(raw)
        return extracted.split('.')
            .mapNotNull { part -> part.takeWhile { it.isDigit() }.toIntOrNull() }
    }

    fun formatSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private fun httpGetText(endpoint: String): Result<String> {
        var connection: HttpURLConnection? = null
        return try {
            connection = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                instanceFollowRedirects = true
                useCaches = false
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KeyFlow-Android-Updater")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return Result.failure(IllegalStateException("GitHub HTTP $code"))
            }
            val text = connection.inputStream.bufferedReader().use { reader ->
                val sb = StringBuilder()
                val buf = CharArray(4096)
                var total = 0
                while (total < MAX_JSON_BYTES) {
                    val read = reader.read(buf)
                    if (read <= 0) break
                    sb.append(buf, 0, read)
                    total += read
                }
                sb.toString()
            }
            Result.success(text)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun probeContentLengthBytes(endpoint: String): Long {
        var currentUrl = endpoint
        repeat(4) {
            var connection: HttpURLConnection? = null
            try {
                connection = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "HEAD"
                    connectTimeout = CONNECT_TIMEOUT_MS
                    readTimeout = READ_TIMEOUT_MS
                    instanceFollowRedirects = false
                    useCaches = false
                    setRequestProperty("User-Agent", "KeyFlow-Android-Updater")
                }
                val code = connection.responseCode
                if (code in 300..399) {
                    val location = connection.getHeaderField("Location")?.trim().orEmpty()
                    if (location.startsWith("https://", ignoreCase = true)) {
                        currentUrl = location
                        return@repeat
                    }
                    return 0L
                }
                if (code in 200..299) {
                    val lenHeader = connection.getHeaderField("Content-Length")?.trim()?.toLongOrNull()
                    if (lenHeader != null && lenHeader > 0L) return lenHeader
                    val fallback = connection.contentLengthLong
                    return if (fallback > 0L) fallback else 0L
                }
                return 0L
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return 0L
            } finally {
                runCatching { connection?.disconnect() }
            }
        }
        return 0L
    }

    private class JsonCursor(var idx: Int)

    private fun parseJsonValue(text: String, cursor: JsonCursor): Any? {
        skipWs(text, cursor)
        if (cursor.idx >= text.length) throw IllegalArgumentException("Unexpected end of JSON")
        return when (text[cursor.idx]) {
            '{' -> parseJsonObject(text, cursor)
            '[' -> parseJsonArray(text, cursor)
            '"' -> parseJsonString(text, cursor)
            't' -> {
                if (text.startsWith("true", cursor.idx)) {
                    cursor.idx += 4
                    true
                } else throw IllegalArgumentException("Invalid JSON literal")
            }
            'f' -> {
                if (text.startsWith("false", cursor.idx)) {
                    cursor.idx += 5
                    false
                } else throw IllegalArgumentException("Invalid JSON literal")
            }
            'n' -> {
                if (text.startsWith("null", cursor.idx)) {
                    cursor.idx += 4
                    null
                } else throw IllegalArgumentException("Invalid JSON literal")
            }
            else -> parseJsonNumber(text, cursor)
        }
    }

    private fun parseJsonObject(text: String, cursor: JsonCursor): Map<String, Any?> {
        require(text[cursor.idx] == '{')
        cursor.idx++
        val map = LinkedHashMap<String, Any?>()
        skipWs(text, cursor)
        if (cursor.idx < text.length && text[cursor.idx] == '}') {
            cursor.idx++
            return map
        }
        while (cursor.idx < text.length) {
            skipWs(text, cursor)
            val key = parseJsonString(text, cursor)
            skipWs(text, cursor)
            require(cursor.idx < text.length && text[cursor.idx] == ':')
            cursor.idx++
            val value = parseJsonValue(text, cursor)
            map[key] = value
            skipWs(text, cursor)
            if (cursor.idx < text.length && text[cursor.idx] == ',') {
                cursor.idx++
                continue
            }
            if (cursor.idx < text.length && text[cursor.idx] == '}') {
                cursor.idx++
                return map
            }
            break
        }
        return map
    }

    private fun parseJsonArray(text: String, cursor: JsonCursor): List<Any?> {
        require(text[cursor.idx] == '[')
        cursor.idx++
        val list = ArrayList<Any?>()
        skipWs(text, cursor)
        if (cursor.idx < text.length && text[cursor.idx] == ']') {
            cursor.idx++
            return list
        }
        while (cursor.idx < text.length) {
            list.add(parseJsonValue(text, cursor))
            skipWs(text, cursor)
            if (cursor.idx < text.length && text[cursor.idx] == ',') {
                cursor.idx++
                continue
            }
            if (cursor.idx < text.length && text[cursor.idx] == ']') {
                cursor.idx++
                return list
            }
            break
        }
        return list
    }

    private fun parseJsonString(text: String, cursor: JsonCursor): String {
        require(cursor.idx < text.length && text[cursor.idx] == '"')
        cursor.idx++
        val sb = StringBuilder()
        while (cursor.idx < text.length) {
            val c = text[cursor.idx++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (cursor.idx >= text.length) break
                    when (val esc = text[cursor.idx++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (cursor.idx + 4 <= text.length) {
                                val hex = text.substring(cursor.idx, cursor.idx + 4)
                                hex.toIntOrNull(16)?.let { sb.append(it.toChar()) }
                                cursor.idx += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    private fun parseJsonNumber(text: String, cursor: JsonCursor): Number {
        val start = cursor.idx
        while (cursor.idx < text.length && text[cursor.idx] !in charArrayOf(',', '}', ']', ' ', '\n', '\r', '\t')) {
            cursor.idx++
        }
        val token = text.substring(start, cursor.idx)
        return token.toLongOrNull() ?: token.toDoubleOrNull() ?: 0L
    }

    private fun skipWs(text: String, cursor: JsonCursor) {
        while (cursor.idx < text.length && text[cursor.idx].isWhitespace()) {
            cursor.idx++
        }
    }
}
