package com.example.data

import com.example.data.cloud.BridgeHistoryDoc
import com.example.data.cloud.DualBridgeCloudRepository
import com.example.data.cloud.PromptPresetDoc
import com.example.data.cloud.TaskCheckpointDoc
import com.example.data.local.BridgeDirection
import com.example.data.local.DualBridgeDao
import com.example.data.local.DualBridgeDatabase
import com.example.data.local.LocalBridgeHistoryEntity
import com.example.data.local.LocalPresetEntity
import com.example.data.local.LocalTaskCheckpointEntity
import com.example.data.local.PresetCategory
import com.example.data.local.TaskRunStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import java.util.UUID

/**
 * Unified offline-first repository combining local Room persistence (works immediately with zero sign-in)
 * with optional Cloud Firestore sync activated ONLY when a Google user is signed in.
 */
class DualBridgeRepository(
    private val dao: DualBridgeDao,
    private val cloud: DualBridgeCloudRepository?
) {
    @Volatile
    private var activeUserId: String? = null
    private var initialPresetMergeDoneForUid: String? = null
    private var initialHistoryMergeDoneForUid: String? = null
    private val knownCloudPresetIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val knownCloudHistoryIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    val localPresets: Flow<List<LocalPresetEntity>> = dao.observePresets()
    val localHistory: Flow<List<LocalBridgeHistoryEntity>> = dao.observeHistory()
    val latestCheckpoint: Flow<LocalTaskCheckpointEntity?> = dao.observeLatestCheckpoint()

    fun setAuthenticatedUserId(userId: String?) {
        val clean = userId?.takeIf { it.isNotBlank() }
        if (clean != activeUserId) {
            initialPresetMergeDoneForUid = null
            initialHistoryMergeDoneForUid = null
            knownCloudPresetIds.clear()
            knownCloudHistoryIds.clear()
        }
        activeUserId = clean
    }

    fun observeCloudPresets(userId: String?): Flow<List<PromptPresetDoc>> {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return emptyFlow()
        return cloud?.observePresets(uid) ?: emptyFlow()
    }

    fun observeCloudHistory(userId: String?): Flow<List<BridgeHistoryDoc>> {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return emptyFlow()
        return cloud?.observeHistory(uid) ?: emptyFlow()
    }

    fun observeCloudTasks(userId: String?): Flow<List<TaskCheckpointDoc>> {
        val uid = userId?.takeIf { it.isNotBlank() } ?: return emptyFlow()
        return cloud?.observeTasks(uid) ?: emptyFlow()
    }

    suspend fun ensureStarterPresets() {
        if (dao.countPresets() == 0) {
            dao.upsertPresets(DualBridgeDatabase.defaultStarterPresets)
        }
    }

    suspend fun syncPresetsFromCloud(cloudPresets: List<PromptPresetDoc>) {
        val uid = activeUserId ?: return
        val cloudIds = cloudPresets.map { it.id }.toSet()

        if (initialPresetMergeDoneForUid != uid) {
            // First live snapshot after sign-in: push any pre-existing local-only presets up to cloud.
            // Track only IDs confirmed in Firestore snapshots so staggered uploads never look deleted.
            val localOnly = dao.getAllPresetsOnce().filter { it.id !in cloudIds }
            for (local in localOnly) {
                cloud?.createPreset(
                    userId = uid,
                    presetId = local.id,
                    title = local.title,
                    category = PresetCategory.safeFrom(local.category).name,
                    promptText = local.promptText
                )
            }
            knownCloudPresetIds.clear()
            knownCloudPresetIds.addAll(cloudIds)
            initialPresetMergeDoneForUid = uid
        } else {
            // Subsequent snapshots: mirror remote deletions for IDs previously confirmed in cloud
            val remotelyDeleted = knownCloudPresetIds.filter { it !in cloudIds }
            for (deletedId in remotelyDeleted) {
                dao.deletePreset(deletedId)
            }
            knownCloudPresetIds.clear()
            knownCloudPresetIds.addAll(cloudIds)
        }

        if (cloudPresets.isNotEmpty()) {
            val entities = cloudPresets.map { doc ->
                LocalPresetEntity(
                    id = doc.id,
                    title = doc.title,
                    category = PresetCategory.safeFrom(doc.category).name,
                    promptText = doc.promptText,
                    updatedAtMs = doc.updatedAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            }
            dao.upsertPresets(entities)
        }
    }

    suspend fun syncHistoryFromCloud(cloudHistory: List<BridgeHistoryDoc>) {
        val uid = activeUserId ?: return
        val cloudIds = cloudHistory.map { it.id }.toSet()

        if (initialHistoryMergeDoneForUid != uid) {
            // First live snapshot after sign-in: upload recent local-only history entries to cloud
            val localOnly = dao.getRecentHistoryOnce().filter { it.id !in cloudIds }
            for (local in localOnly) {
                cloud?.addHistoryEntry(
                    userId = uid,
                    entryId = local.id,
                    direction = BridgeDirection.safeFrom(local.direction).name,
                    previewText = local.previewText,
                    charCount = local.charCount
                )
            }
            knownCloudHistoryIds.clear()
            knownCloudHistoryIds.addAll(cloudIds)
            initialHistoryMergeDoneForUid = uid
        } else {
            val remotelyDeleted = knownCloudHistoryIds.filter { it !in cloudIds }
            for (deletedId in remotelyDeleted) {
                dao.deleteHistory(deletedId)
            }
            knownCloudHistoryIds.clear()
            knownCloudHistoryIds.addAll(cloudIds)
        }

        if (cloudHistory.isNotEmpty()) {
            val entities = cloudHistory.map { doc ->
                LocalBridgeHistoryEntity(
                    id = doc.id,
                    direction = BridgeDirection.safeFrom(doc.direction).name,
                    previewText = doc.previewText,
                    charCount = doc.charCount.toInt(),
                    createdAtMs = doc.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                )
            }
            dao.upsertHistoryList(entities)
        }
    }

    suspend fun savePreset(
        title: String,
        category: PresetCategory,
        promptText: String,
        existingId: String? = null
    ): Result<Boolean> {
        val cleanTitle = title.trim().take(80)
        val cleanPrompt = promptText.trim().take(4000)
        if (cleanTitle.isEmpty() || cleanPrompt.isEmpty()) {
            return Result.failure(IllegalArgumentException("Title and prompt cannot be empty"))
        }
        val id = existingId ?: "preset_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val entity = LocalPresetEntity(
            id = id,
            title = cleanTitle,
            category = category.name,
            promptText = cleanPrompt,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertPreset(entity)

        val uid = activeUserId ?: return Result.success(false)
        val cloudRepo = cloud ?: return Result.success(false)
        val cloudResult = if (existingId != null) {
            cloudRepo.updatePreset(uid, id, cleanTitle, category.name, cleanPrompt)
                .recoverCatching {
                    cloudRepo.createPreset(uid, id, cleanTitle, category.name, cleanPrompt).getOrThrow()
                }
        } else {
            cloudRepo.createPreset(uid, id, cleanTitle, category.name, cleanPrompt)
        }
        return cloudResult.map { true }
    }

    suspend fun deletePreset(presetId: String): Result<Unit> {
        dao.deletePreset(presetId)
        knownCloudPresetIds.remove(presetId)
        val uid = activeUserId ?: return Result.success(Unit)
        return cloud?.deletePreset(uid, presetId) ?: Result.success(Unit)
    }

    suspend fun recordBridgeHistory(
        direction: BridgeDirection,
        text: String
    ): Result<Unit> {
        val id = "hist_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val preview = text.trim().take(4000).ifEmpty { "(empty)" }
        val entity = LocalBridgeHistoryEntity(
            id = id,
            direction = direction.name,
            previewText = preview,
            charCount = text.length,
            createdAtMs = System.currentTimeMillis()
        )
        dao.upsertHistory(entity)

        val uid = activeUserId ?: return Result.success(Unit)
        return cloud?.addHistoryEntry(
            userId = uid,
            entryId = id,
            direction = direction.name,
            previewText = preview,
            charCount = text.length
        ) ?: Result.success(Unit)
    }

    suspend fun deleteHistory(entryId: String): Result<Unit> {
        dao.deleteHistory(entryId)
        knownCloudHistoryIds.remove(entryId)
        val uid = activeUserId ?: return Result.success(Unit)
        return cloud?.deleteHistoryEntry(uid, entryId) ?: Result.success(Unit)
    }

    suspend fun createTaskCheckpoint(
        taskId: String,
        targetProfile: String,
        status: TaskRunStatus,
        continuationPrompt: String,
        completionMarker: String,
        batchesSent: Int,
        maxBatches: Int,
        lastResponseHash: String,
        stopReason: String
    ): Result<Unit> {
        val entity = LocalTaskCheckpointEntity(
            id = taskId,
            targetProfile = targetProfile,
            status = status.name,
            continuationPrompt = continuationPrompt,
            completionMarker = completionMarker,
            batchesSent = batchesSent,
            maxBatches = maxBatches,
            lastResponseHash = lastResponseHash,
            stopReason = stopReason,
            updatedAtMs = System.currentTimeMillis()
        )
        dao.upsertCheckpoint(entity)

        val uid = activeUserId ?: return Result.success(Unit)
        return cloud?.createTaskCheckpoint(
            userId = uid,
            taskId = taskId,
            targetProfile = targetProfile,
            status = status.name,
            continuationPrompt = continuationPrompt,
            completionMarker = completionMarker,
            batchesSent = batchesSent,
            maxBatches = maxBatches,
            lastResponseHash = lastResponseHash,
            stopReason = stopReason
        ) ?: Result.success(Unit)
    }

    suspend fun updateTaskCheckpoint(
        taskId: String,
        status: TaskRunStatus,
        batchesSent: Int,
        lastResponseHash: String,
        stopReason: String
    ): Result<Unit> {
        val existing = dao.getCheckpointById(taskId)
        if (existing != null) {
            dao.upsertCheckpoint(
                existing.copy(
                    status = status.name,
                    batchesSent = batchesSent,
                    lastResponseHash = lastResponseHash,
                    stopReason = stopReason,
                    updatedAtMs = System.currentTimeMillis()
                )
            )
        }
        val uid = activeUserId ?: return Result.success(Unit)
        return cloud?.updateTaskCheckpoint(
            userId = uid,
            taskId = taskId,
            status = status.name,
            batchesSent = batchesSent,
            lastResponseHash = lastResponseHash,
            stopReason = stopReason
        ) ?: Result.success(Unit)
    }

    suspend fun dismissCheckpoint(taskId: String) {
        dao.deleteCheckpoint(taskId)
    }

    fun observeRecoverableCheckpoint(): Flow<LocalTaskCheckpointEntity?> =
        latestCheckpoint.map { cp ->
            if (cp != null && cp.status in setOf(
                    TaskRunStatus.RUNNING.name,
                    TaskRunStatus.PAUSED.name,
                    TaskRunStatus.WAITING_FOR_USER.name
                )
            ) cp else null
        }
}
