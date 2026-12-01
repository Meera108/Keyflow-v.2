package com.example.data.repository

import com.example.data.model.KeyAction
import com.example.data.model.KeyActionType

object KeyActionCodec {

    fun encode(actions: List<KeyAction>): String {
        if (actions.isEmpty()) return ""
        return actions.joinToString(separator = "\n") { action ->
            "${action.type.name}|${action.delayMs}|${escape(action.value)}"
        }
    }

    fun decode(encoded: String): List<KeyAction> {
        if (encoded.isBlank()) return emptyList()
        return encoded.lines().mapNotNull { line ->
            if (line.isBlank()) return@mapNotNull null
            val firstSep = line.indexOf('|')
            if (firstSep <= 0) return@mapNotNull null
            val secondSep = line.indexOf('|', firstSep + 1)
            if (secondSep <= firstSep) return@mapNotNull null
            val typeStr = line.substring(0, firstSep)
            val delayStr = line.substring(firstSep + 1, secondSep)
            val valueStr = unescape(line.substring(secondSep + 1))
            val type = runCatching { KeyActionType.valueOf(typeStr) }
                .getOrDefault(KeyActionType.TEXT)
            val delayMs = delayStr.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            KeyAction(type = type, value = valueStr, delayMs = delayMs)
        }
    }

    private fun escape(value: String): String {
        return value
            .replace("\\", "\\\\")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("|", "\\p")
    }

    private fun unescape(value: String): String {
        val sb = StringBuilder(value.length)
        var i = 0
        while (i < value.length) {
            val ch = value[i]
            if (ch == '\\' && i + 1 < value.length) {
                when (value[i + 1]) {
                    '\\' -> { sb.append('\\'); i += 2; continue }
                    'n' -> { sb.append('\n'); i += 2; continue }
                    'r' -> { sb.append('\r'); i += 2; continue }
                    'p' -> { sb.append('|'); i += 2; continue }
                }
            }
            sb.append(ch)
            i++
        }
        return sb.toString()
    }

    fun simulateOutputText(actions: List<KeyAction>): String {
        val sb = StringBuilder()
        for (action in actions) {
            when (action.type) {
                KeyActionType.TEXT -> sb.append(action.value)
                KeyActionType.SPACE -> sb.append(' ')
                KeyActionType.ENTER -> sb.append('\n')
                KeyActionType.BACKSPACE -> {
                    if (sb.isNotEmpty()) {
                        sb.deleteCharAt(sb.length - 1)
                    }
                }
            }
        }
        return sb.toString()
    }

    fun actionsFromPlainText(text: String, defaultDelayMs: Long = 55L): List<KeyAction> {
        if (text.isEmpty()) return emptyList()
        val list = ArrayList<KeyAction>(text.length)
        text.forEachIndexed { index, ch ->
            val delay = if (index == 0) 0L else defaultDelayMs
            when (ch) {
                '\n' -> list.add(KeyAction(KeyActionType.ENTER, "\n", delay))
                ' ' -> list.add(KeyAction(KeyActionType.SPACE, " ", delay))
                else -> list.add(KeyAction(KeyActionType.TEXT, ch.toString(), delay))
            }
        }
        return list
    }
}
