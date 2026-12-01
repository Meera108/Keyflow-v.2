package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "macros")
data class MacroEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val title: String,
    val actionsJson: String,
    val previewText: String,
    val keyCount: Int,
    val totalDurationMs: Long,
    val customSpeedMultiplier: Float? = null,
    val repeatCount: Int = 1,
    val isPinned: Boolean = false,
    val usageCount: Int = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis()
)
