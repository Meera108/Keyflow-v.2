package com.example.data.repository

import com.example.data.local.MacroDao
import com.example.data.local.MacroEntity
import com.example.data.model.KeyAction
import com.example.data.model.MacroItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class MacroRepository(private val macroDao: MacroDao) {

    val macros: Flow<List<MacroItem>> = macroDao.observeAllMacros().map { entities ->
        entities.map { it.toDomain() }
    }

    suspend fun getById(id: Long): MacroItem? = macroDao.getMacroById(id)?.toDomain()

    suspend fun saveRecordedMacro(
        title: String,
        actions: List<KeyAction>,
        customSpeedMultiplier: Float? = null,
        repeatCount: Int = 1,
        isPinned: Boolean = false
    ): Long {
        val now = System.currentTimeMillis()
        val preview = KeyActionCodec.simulateOutputText(actions)
            .ifBlank { "${actions.size} keystrokes" }
        val totalDuration = actions.sumOf { it.delayMs }
        val cleanTitle = title.trim().ifBlank { suggestTitle(preview, actions.size) }
        val entity = MacroEntity(
            title = cleanTitle,
            actionsJson = KeyActionCodec.encode(actions),
            previewText = preview,
            keyCount = actions.size,
            totalDurationMs = totalDuration,
            customSpeedMultiplier = customSpeedMultiplier,
            repeatCount = repeatCount.coerceIn(1, 50),
            isPinned = isPinned,
            usageCount = 0,
            createdAt = now,
            updatedAt = now
        )
        return macroDao.insertMacro(entity)
    }

    suspend fun updateMacro(item: MacroItem) {
        val preview = KeyActionCodec.simulateOutputText(item.actions)
            .ifBlank { "${item.actions.size} keystrokes" }
        val totalDuration = item.actions.sumOf { it.delayMs }
        macroDao.updateMacro(
            MacroEntity(
                id = item.id,
                title = item.title.trim().ifBlank { suggestTitle(preview, item.actions.size) },
                actionsJson = KeyActionCodec.encode(item.actions),
                previewText = preview,
                keyCount = item.actions.size,
                totalDurationMs = totalDuration,
                customSpeedMultiplier = item.customSpeedMultiplier,
                repeatCount = item.repeatCount.coerceIn(1, 50),
                isPinned = item.isPinned,
                usageCount = item.usageCount,
                createdAt = item.createdAt,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun duplicateMacro(item: MacroItem): Long {
        return saveRecordedMacro(
            title = "${item.title} (Copy)",
            actions = item.actions,
            customSpeedMultiplier = item.customSpeedMultiplier,
            repeatCount = item.repeatCount,
            isPinned = false
        )
    }

    suspend fun deleteById(id: Long) = macroDao.deleteMacroById(id)

    suspend fun setPinned(id: Long, pinned: Boolean) = macroDao.setPinned(id, pinned)

    suspend fun incrementUsage(id: Long) = macroDao.incrementUsage(id)

    private fun MacroEntity.toDomain(): MacroItem {
        return MacroItem(
            id = id,
            title = title,
            actions = KeyActionCodec.decode(actionsJson),
            previewText = previewText,
            totalDurationMs = totalDurationMs,
            customSpeedMultiplier = customSpeedMultiplier,
            repeatCount = repeatCount,
            isPinned = isPinned,
            usageCount = usageCount,
            createdAt = createdAt,
            updatedAt = updatedAt
        )
    }

    companion object {
        fun suggestTitle(previewText: String, keyCount: Int): String {
            val singleLine = previewText.replace("\n", " ").trim()
            return when {
                singleLine.isNotEmpty() -> {
                    if (singleLine.length > 26) singleLine.take(26).trimEnd() + "…" else singleLine
                }
                else -> "Typing Macro ($keyCount keys)"
            }
        }
    }
}
