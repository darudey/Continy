package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class PresetCategory {
    BRIDGE,
    CONTINUATION;

    companion object {
        fun safeFrom(raw: String?): PresetCategory =
            entries.firstOrNull { it.name == raw } ?: BRIDGE
    }
}

enum class TaskRunStatus {
    RUNNING,
    PAUSED,
    WAITING_FOR_USER,
    COMPLETED,
    STOPPED;

    companion object {
        fun safeFrom(raw: String?): TaskRunStatus =
            entries.firstOrNull { it.name == raw } ?: STOPPED
    }
}

enum class BridgeDirection(val label: String) {
    A_TO_B("1 → 2"),
    B_TO_A("2 → 1"),
    TO_A("→ Browser 1"),
    TO_B("→ Browser 2"),
    AUTO_A("Auto • B1"),
    AUTO_B("Auto • B2");

    companion object {
        fun safeFrom(raw: String?): BridgeDirection =
            entries.firstOrNull { it.name == raw } ?: A_TO_B
    }
}

@Entity(tableName = "prompt_presets")
data class LocalPresetEntity(
    @PrimaryKey val id: String,
    val title: String,
    val category: String,
    val promptText: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "task_checkpoints")
data class LocalTaskCheckpointEntity(
    @PrimaryKey val id: String,
    val targetProfile: String,
    val status: String,
    val continuationPrompt: String,
    val completionMarker: String,
    val batchesSent: Int,
    val maxBatches: Int,
    val lastResponseHash: String,
    val stopReason: String,
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "bridge_history")
data class LocalBridgeHistoryEntity(
    @PrimaryKey val id: String,
    val direction: String,
    val previewText: String,
    val charCount: Int,
    val createdAtMs: Long = System.currentTimeMillis()
)
