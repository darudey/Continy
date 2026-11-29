package com.example.data.cloud

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Cloud Firestore repository for DualBridge user-scoped presets, task checkpoints, and history.
 * Strictly initializes Firestore with R.string.firestore_database_id (NEVER default instance).
 */
class DualBridgeCloudRepository(
    private val dbProvider: () -> FirebaseFirestore,
    private val authProvider: () -> FirebaseAuth = { Firebase.auth }
) {
    private val db: FirebaseFirestore by lazy { dbProvider() }
    private val auth: FirebaseAuth by lazy { authProvider() }

    constructor(db: FirebaseFirestore, auth: FirebaseAuth = Firebase.auth) : this(
        dbProvider = { db },
        authProvider = { auth }
    )

    constructor(context: Context) : this(
        dbProvider = {
            FirebaseFirestore.getInstance(
                context.applicationContext.getString(R.string.firestore_database_id)
            )
        },
        authProvider = { Firebase.auth }
    )

    private fun requireUserId(expectedUserId: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        if (expectedUserId != null) {
            check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user Firestore operation." }
        }
        return uid
    }

    private fun sanitizeDocId(rawId: String): String {
        val cleaned = rawId.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(120)
        return cleaned.ifBlank { "doc_${System.currentTimeMillis()}" }
    }

    fun observePresets(userId: String): Flow<List<PromptPresetDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/presets"
        emitAll(
            db.collection("users").document(uid).collection("presets")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        PromptPresetDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeTasks(userId: String): Flow<List<TaskCheckpointDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/tasks"
        emitAll(
            db.collection("users").document(uid).collection("tasks")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(10)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TaskCheckpointDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeHistory(userId: String): Flow<List<BridgeHistoryDoc>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/history"
        emitAll(
            db.collection("users").document(uid).collection("history")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(30)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        BridgeHistoryDoc::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val ex = firestoreError ?: (error as? Exception)
                    if (ex != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(ex, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createPreset(
        userId: String,
        presetId: String,
        title: String,
        category: String,
        promptText: String
    ): Result<Unit> {
        val safeId = sanitizeDocId(presetId)
        val path = "users/$userId/presets/$safeId"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().take(80)
            val safePrompt = promptText.trim().take(4000)
            val safeCategory = if (category == "CONTINUATION") "CONTINUATION" else "BRIDGE"
            require(safeTitle.isNotEmpty()) { "Preset title cannot be empty" }
            require(safePrompt.isNotEmpty()) { "Preset prompt cannot be empty" }

            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "category" to safeCategory,
                "promptText" to safePrompt,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("presets").document(safeId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePreset(
        userId: String,
        presetId: String,
        title: String,
        category: String,
        promptText: String
    ): Result<Unit> {
        val safeId = sanitizeDocId(presetId)
        val path = "users/$userId/presets/$safeId"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().take(80)
            val safePrompt = promptText.trim().take(4000)
            val safeCategory = if (category == "CONTINUATION") "CONTINUATION" else "BRIDGE"
            require(safeTitle.isNotEmpty()) { "Preset title cannot be empty" }
            require(safePrompt.isNotEmpty()) { "Preset prompt cannot be empty" }

            db.collection("users").document(uid)
                .collection("presets").document(safeId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "category" to safeCategory,
                        "promptText" to safePrompt,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePreset(userId: String, presetId: String): Result<Unit> {
        val safeId = sanitizeDocId(presetId)
        val path = "users/$userId/presets/$safeId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("presets").document(safeId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun createTaskCheckpoint(
        userId: String,
        taskId: String,
        targetProfile: String,
        status: String,
        continuationPrompt: String,
        completionMarker: String,
        batchesSent: Int,
        maxBatches: Int,
        lastResponseHash: String,
        stopReason: String
    ): Result<Unit> {
        val safeId = sanitizeDocId(taskId)
        val path = "users/$userId/tasks/$safeId"
        return try {
            val uid = requireUserId(userId)
            val safeProfile = if (targetProfile == "profile_B") "profile_B" else "profile_A"
            val safeStatus = status.takeIf {
                it in setOf("RUNNING", "PAUSED", "WAITING_FOR_USER", "COMPLETED", "STOPPED")
            } ?: "RUNNING"
            val safePrompt = continuationPrompt.trim().take(2000).ifEmpty { "Continue." }

            val payload = mapOf(
                "userId" to uid,
                "targetProfile" to safeProfile,
                "status" to safeStatus,
                "continuationPrompt" to safePrompt,
                "completionMarker" to completionMarker.trim().take(120),
                "batchesSent" to batchesSent.coerceIn(0, 100),
                "maxBatches" to maxBatches.coerceIn(1, 20),
                "lastResponseHash" to lastResponseHash.take(128),
                "stopReason" to stopReason.take(300),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("tasks").document(safeId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTaskCheckpoint(
        userId: String,
        taskId: String,
        status: String,
        batchesSent: Int,
        lastResponseHash: String,
        stopReason: String
    ): Result<Unit> {
        val safeId = sanitizeDocId(taskId)
        val path = "users/$userId/tasks/$safeId"
        return try {
            val uid = requireUserId(userId)
            val safeStatus = status.takeIf {
                it in setOf("RUNNING", "PAUSED", "WAITING_FOR_USER", "COMPLETED", "STOPPED")
            } ?: "PAUSED"

            db.collection("users").document(uid)
                .collection("tasks").document(safeId)
                .update(
                    mapOf(
                        "status" to safeStatus,
                        "batchesSent" to batchesSent.coerceIn(0, 100),
                        "lastResponseHash" to lastResponseHash.take(128),
                        "stopReason" to stopReason.take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addHistoryEntry(
        userId: String,
        entryId: String,
        direction: String,
        previewText: String,
        charCount: Int
    ): Result<Unit> {
        val safeId = sanitizeDocId(entryId)
        val path = "users/$userId/history/$safeId"
        return try {
            val uid = requireUserId(userId)
            val safeDir = direction.takeIf {
                it in setOf("A_TO_B", "B_TO_A", "TO_A", "TO_B", "AUTO_A", "AUTO_B")
            } ?: "A_TO_B"
            val safePreview = previewText.trim().take(4000).ifEmpty { "(empty)" }

            val payload = mapOf(
                "userId" to uid,
                "direction" to safeDir,
                "previewText" to safePreview,
                "charCount" to charCount.coerceIn(0, 500000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid)
                .collection("history").document(safeId)
                .set(payload)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteHistoryEntry(userId: String, entryId: String): Result<Unit> {
        val safeId = sanitizeDocId(entryId)
        val path = "users/$userId/history/$safeId"
        return try {
            val uid = requireUserId(userId)
            db.collection("users").document(uid)
                .collection("history").document(safeId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
