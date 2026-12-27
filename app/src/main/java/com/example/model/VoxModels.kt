package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class AppMode(val label: String) {
    VOICE("Voice"),
    NOTES("Notes"),
    FLOWCHARTS("Flow"),
    GALLERY("Gallery"),
    CHAT("Chat"),
    VAULT("Vault")
}

enum class VoxScreen {
    HOME,
    NOTES,
    PHOTOS_LOCKED,
    PHOTOS
}

enum class HomeModeToggle {
    NOTES,
    PHOTOS
}

enum class VoiceLanguage(val code: String, val label: String, val shortLabel: String) {
    ENGLISH("en-IN", "English", "EN"),
    HINDI("hi-IN", "हिन्दी", "हिं")
}

enum class DiagramType(val label: String) {
    FLOWCHART("Flowchart"),
    MIND_MAP("Mind Map"),
    HIERARCHY("Hierarchy"),
    CONCEPT_MAP("Concept Map");

    companion object {
        fun fromRaw(raw: String?): DiagramType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: FLOWCHART
    }
}

enum class NoteViewTab(val label: String) {
    DETAILED("Detailed"),
    SUMMARY("Summary"),
    REVISION("Revision"),
    KEY_POINTS("Key Points")
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val preferredLang: String = "en-IN",
    val lockTimeoutMinutes: Long = 5L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Folder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val parentId: String = "",
    val colorHex: String = "#22D3EE",
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Note(
    @DocumentId val id: String = "",
    val userId: String = "",
    val folderId: String = "",
    val title: String = "",
    val content: String = "",
    val rawTranscript: String = "",
    val summary: String = "",
    val revisionNotes: String = "",
    val keyPoints: List<String> = emptyList(),
    val keywords: List<String> = emptyList(),
    val language: String = "en-IN",
    val favorite: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DiagramNode(
    val id: String = "",
    val label: String = "",
    val level: Long = 0L,
    val parentId: String = ""
)

@Keep
@IgnoreExtraProperties
data class DiagramEdge(
    val from: String = "",
    val to: String = "",
    val label: String = ""
)

@Keep
@IgnoreExtraProperties
data class Flowchart(
    @DocumentId val id: String = "",
    val userId: String = "",
    val noteId: String = "",
    val title: String = "",
    val diagramType: String = DiagramType.FLOWCHART.name,
    val nodes: List<DiagramNode> = emptyList(),
    val edges: List<DiagramEdge> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MediaItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val albumName: String = "General",
    val fileName: String = "",
    val mimeType: String = "image/jpeg",
    val localUri: String = "",
    val description: String = "",
    val ocrText: String = "",
    val tags: List<String> = emptyList(),
    val byteSize: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VaultEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = "Secret",
    val cipherText: String = "",
    val iv: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SourceRef(
    val type: String = "",
    val refId: String = "",
    val title: String = ""
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val role: String = "user",
    val text: String = "",
    val refs: List<SourceRef> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null
)

// --- AI Result Domain Models ---
data class StructuredNoteResult(
    val title: String,
    val content: String,
    val summary: String,
    val revisionNotes: String,
    val keyPoints: List<String>,
    val keywords: List<String>,
    val suggestedFolder: String
)

data class GeneratedDiagramResult(
    val title: String,
    val diagramType: DiagramType,
    val nodes: List<DiagramNode>,
    val edges: List<DiagramEdge>
)

data class MediaAnalysisResult(
    val description: String,
    val ocrText: String,
    val tags: List<String>,
    val suggestedAlbum: String
)

data class VoiceCommandResult(
    val action: String,
    val targetName: String,
    val secondaryTarget: String,
    val content: String,
    val diagramType: String,
    val targetMode: String,
    val reply: String
)

data class VoiceExecutionLog(
    val id: String,
    val userTranscript: String,
    val actionLabel: String,
    val aiReply: String,
    val language: String,
    val success: Boolean,
    val timestampMillis: Long = System.currentTimeMillis()
)
