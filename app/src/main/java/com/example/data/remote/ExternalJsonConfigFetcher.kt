package com.example.data.remote

import com.example.domain.VersionGate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

object ExternalJsonConfigFetcher {

    private const val CONNECT_TIMEOUT_MS = 5000
    private const val READ_TIMEOUT_MS = 5000
    private const val MAX_BYTES = 32_768

    suspend fun fetch(urlString: String): Result<RemoteControlConfig> = withContext(Dispatchers.IO) {
        val trimmed = urlString.trim()
        if (trimmed.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("External URL is empty"))
        }
        if (!trimmed.startsWith("https://", ignoreCase = true)) {
            return@withContext Result.failure(IllegalArgumentException("Only HTTPS URLs are supported"))
        }
        var connection: HttpURLConnection? = null
        return@withContext try {
            val url = URL(trimmed)
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                setRequestProperty("Accept", "application/json")
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                return@withContext Result.failure(IllegalStateException("HTTP $code from remote endpoint"))
            }
            val rawBody = connection.inputStream.bufferedReader().use { reader ->
                val buffer = CharArray(MAX_BYTES)
                val count = reader.read(buffer)
                if (count <= 0) "" else String(buffer, 0, count)
            }
            Result.success(parseJson(rawBody))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    fun parseJson(raw: String): RemoteControlConfig {
        val map = parseFlatJsonObject(raw)

        val minCode = readLong(
            map,
            listOf("minRequiredVersionCode", "minVersionCode", "min_version_code"),
            VersionGate.CURRENT_VERSION_CODE.toLong()
        ).coerceIn(1L, 100000L)

        val minName = readString(
            map,
            listOf("minRequiredVersionName", "minVersionName", "min_version_name"),
            VersionGate.CURRENT_VERSION_NAME
        ).take(20).ifBlank { VersionGate.CURRENT_VERSION_NAME }

        val forceBan = readBoolean(
            map,
            listOf("forceBanAll", "banAll", "killSwitch"),
            false
        )
        val maintenance = readBoolean(
            map,
            listOf("maintenanceMode", "maintenance"),
            false
        )
        val title = readString(
            map,
            listOf("blockedTitle", "title"),
            VersionGate.BLOCKED_TITLE
        ).take(80).ifBlank { VersionGate.BLOCKED_TITLE }

        val message = readString(
            map,
            listOf("blockedMessage", "message"),
            VersionGate.BLOCKED_MESSAGE
        ).take(500).ifBlank { VersionGate.BLOCKED_MESSAGE }

        val allowFloating = readBoolean(map, listOf("allowFloatingBar"), true)
        val allowBgPlayback = readBoolean(map, listOf("allowBackgroundPlayback"), true)
        val announcement = readString(
            map,
            listOf("announcementBanner", "announcement"),
            ""
        ).take(300)
        val githubUrl = readString(
            map,
            listOf("githubReleaseUrl", "github_release_url", "releaseUrl"),
            ""
        ).take(300)

        return RemoteControlConfig(
            minRequiredVersionCode = minCode,
            minRequiredVersionName = minName,
            forceBanAll = forceBan,
            maintenanceMode = maintenance,
            blockedTitle = title,
            blockedMessage = message,
            allowFloatingBar = allowFloating,
            allowBackgroundPlayback = allowBgPlayback,
            announcementBanner = announcement,
            githubReleaseUrl = githubUrl
        )
    }

    private fun readLong(map: Map<String, Any?>, keys: List<String>, default: Long): Long {
        for (k in keys) {
            val v = map[k] ?: continue
            when (v) {
                is Number -> return v.toLong()
                is String -> v.toLongOrNull()?.let { return it }
            }
        }
        return default
    }

    private fun readBoolean(map: Map<String, Any?>, keys: List<String>, default: Boolean): Boolean {
        for (k in keys) {
            val v = map[k] ?: continue
            when (v) {
                is Boolean -> return v
                is String -> if (v.equals("true", true) || v.equals("false", true)) return v.toBoolean()
            }
        }
        return default
    }

    private fun readString(map: Map<String, Any?>, keys: List<String>, default: String): String {
        for (k in keys) {
            val v = map[k]
            if (v is String) return v
        }
        return default
    }

    private fun parseFlatJsonObject(input: String): Map<String, Any?> {
        val text = input.trim()
        require(text.startsWith("{") && text.endsWith("}")) { "Invalid JSON object" }
        val result = LinkedHashMap<String, Any?>()
        var idx = 1
        val n = text.length - 1

        fun skipWhitespace() {
            while (idx < n && text[idx].isWhitespace()) idx++
        }

        fun readQuotedString(): String {
            require(idx < n && text[idx] == '"') { "Expected quote at $idx" }
            idx++
            val sb = StringBuilder()
            while (idx < n) {
                val c = text[idx++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        if (idx >= n) break
                        when (val esc = text[idx++]) {
                            '"', '\\', '/' -> sb.append(esc)
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            else -> sb.append(esc)
                        }
                    }
                    else -> sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated string literal")
        }

        while (idx < n) {
            skipWhitespace()
            if (idx >= n) break
            if (text[idx] == ',') {
                idx++
                continue
            }
            val key = readQuotedString()
            skipWhitespace()
            require(idx < n && text[idx] == ':') { "Expected ':' after key $key" }
            idx++
            skipWhitespace()
            val value: Any? = when {
                idx >= n -> throw IllegalArgumentException("Unexpected end of JSON")
                text[idx] == '"' -> readQuotedString()
                text[idx] == '{' || text[idx] == '[' -> {
                    val open = text[idx]
                    val close = if (open == '{') '}' else ']'
                    var depth = 0
                    var inStr = false
                    while (idx < n) {
                        val ch = text[idx++]
                        if (ch == '"' && (idx < 2 || text[idx - 2] != '\\')) inStr = !inStr
                        if (!inStr) {
                            if (ch == open) depth++
                            else if (ch == close && --depth == 0) break
                        }
                    }
                    null
                }
                else -> {
                    val start = idx
                    while (idx < n && text[idx] != ',' && !text[idx].isWhitespace()) idx++
                    val token = text.substring(start, idx)
                    when {
                        token == "true" -> true
                        token == "false" -> false
                        token == "null" -> null
                        token.toLongOrNull() != null -> token.toLong()
                        token.toDoubleOrNull() != null -> token.toDouble()
                        else -> throw IllegalArgumentException("Invalid JSON token: $token")
                    }
                }
            }
            result[key] = value
        }
        return result
    }
}
