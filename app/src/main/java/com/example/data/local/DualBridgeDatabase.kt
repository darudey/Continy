package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        LocalPresetEntity::class,
        LocalTaskCheckpointEntity::class,
        LocalBridgeHistoryEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class DualBridgeDatabase : RoomDatabase() {
    abstract fun dualBridgeDao(): DualBridgeDao

    companion object {
        @Volatile
        private var INSTANCE: DualBridgeDatabase? = null

        fun getInstance(context: Context): DualBridgeDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DualBridgeDatabase::class.java,
                    "dualbridge_local.db"
                ).fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        val defaultStarterPresets: List<LocalPresetEntity> = listOf(
            LocalPresetEntity(
                id = "preset_bridge_review",
                title = "Review & Find Bugs",
                category = PresetCategory.BRIDGE.name,
                promptText = "Review the following output carefully, point out any errors or edge cases, and suggest concrete fixes:\n\n",
                updatedAtMs = 1_700_000_005L
            ),
            LocalPresetEntity(
                id = "preset_bridge_summarize",
                title = "Summarize Action Items",
                category = PresetCategory.BRIDGE.name,
                promptText = "Summarize the key points below into concise, actionable bullet points:\n\n",
                updatedAtMs = 1_700_000_004L
            ),
            LocalPresetEntity(
                id = "preset_bridge_critique",
                title = "Fact-Check & Critique",
                category = PresetCategory.BRIDGE.name,
                promptText = "Critically verify the claims below, highlight weak assumptions, and improve clarity:\n\n",
                updatedAtMs = 1_700_000_003L
            ),
            LocalPresetEntity(
                id = "preset_cont_next_batch",
                title = "Next Batch Continuation",
                category = PresetCategory.CONTINUATION.name,
                promptText = "Continue with the next batch and complete the remaining items. Reply with TASK_COMPLETE when finished.",
                updatedAtMs = 1_700_000_002L
            ),
            LocalPresetEntity(
                id = "preset_cont_code_remain",
                title = "Continue Remaining Code",
                category = PresetCategory.CONTINUATION.name,
                promptText = "Continue from exactly where you stopped without repeating previous code. Include TASK_COMPLETE at the end once done.",
                updatedAtMs = 1_700_000_001L
            )
        )
    }
}
