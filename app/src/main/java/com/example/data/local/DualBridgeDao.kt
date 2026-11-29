package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface DualBridgeDao {

    @Query("SELECT * FROM prompt_presets ORDER BY updatedAtMs DESC")
    fun observePresets(): Flow<List<LocalPresetEntity>>

    @Query("SELECT * FROM prompt_presets ORDER BY updatedAtMs DESC")
    suspend fun getAllPresetsOnce(): List<LocalPresetEntity>

    @Query("SELECT COUNT(*) FROM prompt_presets")
    suspend fun countPresets(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreset(preset: LocalPresetEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPresets(presets: List<LocalPresetEntity>)

    @Query("DELETE FROM prompt_presets WHERE id = :presetId")
    suspend fun deletePreset(presetId: String)

    @Query("SELECT * FROM task_checkpoints ORDER BY updatedAtMs DESC LIMIT 1")
    fun observeLatestCheckpoint(): Flow<LocalTaskCheckpointEntity?>

    @Query("SELECT * FROM task_checkpoints ORDER BY updatedAtMs DESC LIMIT 10")
    fun observeRecentCheckpoints(): Flow<List<LocalTaskCheckpointEntity>>

    @Query("SELECT * FROM task_checkpoints WHERE id = :taskId LIMIT 1")
    suspend fun getCheckpointById(taskId: String): LocalTaskCheckpointEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCheckpoint(checkpoint: LocalTaskCheckpointEntity)

    @Query("DELETE FROM task_checkpoints WHERE id = :taskId")
    suspend fun deleteCheckpoint(taskId: String)

    @Query("SELECT * FROM bridge_history ORDER BY createdAtMs DESC LIMIT 40")
    fun observeHistory(): Flow<List<LocalBridgeHistoryEntity>>

    @Query("SELECT * FROM bridge_history ORDER BY createdAtMs DESC LIMIT 20")
    suspend fun getRecentHistoryOnce(): List<LocalBridgeHistoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistory(entry: LocalBridgeHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertHistoryList(entries: List<LocalBridgeHistoryEntity>)

    @Query("DELETE FROM bridge_history WHERE id = :entryId")
    suspend fun deleteHistory(entryId: String)
}
