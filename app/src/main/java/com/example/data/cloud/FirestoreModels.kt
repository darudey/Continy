package com.example.data.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PromptPresetDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "BRIDGE",
    val promptText: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class TaskCheckpointDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val targetProfile: String = "profile_A",
    val status: String = "RUNNING",
    val continuationPrompt: String = "",
    val completionMarker: String = "",
    val batchesSent: Long = 0L,
    val maxBatches: Long = 5L,
    val lastResponseHash: String = "",
    val stopReason: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BridgeHistoryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val direction: String = "A_TO_B",
    val previewText: String = "",
    val charCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)
