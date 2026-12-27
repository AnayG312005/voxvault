package com.example.data

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.model.ChatMessage
import com.example.model.DiagramEdge
import com.example.model.DiagramNode
import com.example.model.DiagramType
import com.example.model.Flowchart
import com.example.model.Folder
import com.example.model.MediaItem
import com.example.model.Note
import com.example.model.SourceRef
import com.example.model.UserProfile
import com.example.model.VaultEntry
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class VoxRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireOwner(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google first.")
        check(uid == expectedUserId) { "Signed-in account changed; refusing cross-user operation." }
        return uid
    }

    private fun userDoc(userId: String) = db.collection("users").document(userId)

    private fun <T> Flow<List<T>>.logAndRethrow(uid: String, path: String): Flow<List<T>> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, OperationType.LIST, path)
        }
        throw error
    }

    // --- Profile ---
    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        email: String,
        preferredLang: String,
        lockTimeoutMinutes: Int
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireOwner(userId)
            val docRef = userDoc(userId)
            val existing = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "VoxVault User" }.take(120)
            val safeLang = if (preferredLang == "hi-IN") "hi-IN" else "en-IN"
            val safeTimeout = lockTimeoutMinutes.coerceIn(0, 1440)
            if (!existing.exists()) {
                val payload = buildMap<String, Any> {
                    put("userId", userId)
                    put("displayName", safeName)
                    if (email.isNotBlank()) put("email", email.take(254))
                    put("preferredLang", safeLang)
                    put("lockTimeoutMinutes", safeTimeout)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserPreferences(
        userId: String,
        preferredLang: String,
        lockTimeoutMinutes: Int
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            requireOwner(userId)
            val safeLang = if (preferredLang == "hi-IN") "hi-IN" else "en-IN"
            userDoc(userId).update(
                mapOf(
                    "preferredLang" to safeLang,
                    "lockTimeoutMinutes" to lockTimeoutMinutes.coerceIn(0, 1440),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    fun observeProfile(userId: String): Flow<UserProfile?> =
        userDoc(userId).snapshots()
            .map { snap -> snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                if (auth.currentUser?.uid == userId && (firestoreError ?: error) is Exception) {
                    handleFirestoreError(firestoreError ?: error, OperationType.GET, "users/$userId")
                }
                throw error
            }

    // --- Folders ---
    fun observeFolders(userId: String): Flow<List<Folder>> =
        userDoc(userId).collection("folders").snapshots()
            .map { snap ->
                snap.toObjects(Folder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<Folder> { it.favorite }.thenByDescending { it.updatedAt ?: Timestamp(0, 0) })
            }
            .logAndRethrow(userId, "users/$userId/folders")

    suspend fun createFolder(
        userId: String,
        name: String,
        parentId: String = "",
        colorHex: String = "#22D3EE",
        favorite: Boolean = false
    ): Result<String> {
        val docRef = userDoc(userId).collection("folders").document()
        return try {
            requireOwner(userId)
            val safeName = name.trim().take(80)
            require(safeName.isNotEmpty()) { "Folder name cannot be empty." }
            val payload = buildMap<String, Any> {
                put("userId", userId)
                put("name", safeName)
                if (parentId.isNotBlank()) put("parentId", parentId.take(128))
                put("colorHex", colorHex.ifBlank { "#22D3EE" }.take(9))
                put("favorite", favorite)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateFolder(
        userId: String,
        folderId: String,
        name: String? = null,
        favorite: Boolean? = null,
        parentId: String? = null,
        colorHex: String? = null
    ): Result<Unit> {
        val docRef = userDoc(userId).collection("folders").document(folderId)
        return try {
            requireOwner(userId)
            require(folderId.isNotBlank()) { "Folder ID is required." }
            val updates = buildMap<String, Any> {
                name?.trim()?.take(80)?.takeIf { it.isNotEmpty() }?.let { put("name", it) }
                favorite?.let { put("favorite", it) }
                parentId?.let { put("parentId", it.take(128)) }
                colorHex?.let { put("colorHex", it.take(9)) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteFolder(userId: String, folderId: String): Result<Unit> {
        val docRef = userDoc(userId).collection("folders").document(folderId)
        return try {
            requireOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Notes ---
    fun observeNotes(userId: String): Flow<List<Note>> =
        userDoc(userId).collection("notes").snapshots()
            .map { snap ->
                snap.toObjects(Note::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<Note> { it.favorite }.thenByDescending { it.updatedAt ?: Timestamp(0, 0) })
            }
            .logAndRethrow(userId, "users/$userId/notes")

    suspend fun createNote(
        userId: String,
        title: String,
        content: String,
        folderId: String = "",
        rawTranscript: String = "",
        summary: String = "",
        revisionNotes: String = "",
        keyPoints: List<String> = emptyList(),
        keywords: List<String> = emptyList(),
        language: String = "en-IN",
        favorite: Boolean = false
    ): Result<String> {
        val docRef = userDoc(userId).collection("notes").document()
        return try {
            requireOwner(userId)
            val safeTitle = title.trim().ifBlank { "Untitled Note" }.take(200)
            val safeLang = if (language == "hi-IN") "hi-IN" else "en-IN"
            val payload = buildMap<String, Any> {
                put("userId", userId)
                if (folderId.isNotBlank()) put("folderId", folderId.take(128))
                put("title", safeTitle)
                put("content", content.take(50000))
                if (rawTranscript.isNotBlank()) put("rawTranscript", rawTranscript.take(50000))
                if (summary.isNotBlank()) put("summary", summary.take(10000))
                if (revisionNotes.isNotBlank()) put("revisionNotes", revisionNotes.take(20000))
                put("keyPoints", keyPoints.map { it.take(300) }.take(40))
                put("keywords", keywords.map { it.take(60) }.take(30))
                put("language", safeLang)
                put("favorite", favorite)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateNote(
        userId: String,
        noteId: String,
        title: String? = null,
        content: String? = null,
        folderId: String? = null,
        summary: String? = null,
        revisionNotes: String? = null,
        keyPoints: List<String>? = null,
        keywords: List<String>? = null,
        favorite: Boolean? = null
    ): Result<Unit> {
        val docRef = userDoc(userId).collection("notes").document(noteId)
        return try {
            requireOwner(userId)
            require(noteId.isNotBlank()) { "Note ID is required." }
            val updates = buildMap<String, Any> {
                title?.trim()?.take(200)?.takeIf { it.isNotEmpty() }?.let { put("title", it) }
                content?.let { put("content", it.take(50000)) }
                folderId?.let { put("folderId", it.take(128)) }
                summary?.let { put("summary", it.take(10000)) }
                revisionNotes?.let { put("revisionNotes", it.take(20000)) }
                keyPoints?.let { put("keyPoints", it.map { p -> p.take(300) }.take(40)) }
                keywords?.let { put("keywords", it.map { k -> k.take(60) }.take(30)) }
                favorite?.let { put("favorite", it) }
                put("updatedAt", FieldValue.serverTimestamp())
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteNote(userId: String, noteId: String): Result<Unit> {
        val docRef = userDoc(userId).collection("notes").document(noteId)
        return try {
            requireOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Flowcharts ---
    fun observeFlowcharts(userId: String): Flow<List<Flowchart>> =
        userDoc(userId).collection("flowcharts").snapshots()
            .map { snap ->
                snap.toObjects(Flowchart::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(userId, "users/$userId/flowcharts")

    suspend fun saveFlowchart(
        userId: String,
        title: String,
        diagramType: DiagramType,
        nodes: List<DiagramNode>,
        edges: List<DiagramEdge>,
        noteId: String = "",
        existingId: String? = null
    ): Result<String> {
        val docRef = if (existingId.isNullOrBlank()) {
            userDoc(userId).collection("flowcharts").document()
        } else {
            userDoc(userId).collection("flowcharts").document(existingId)
        }
        return try {
            requireOwner(userId)
            val safeTitle = title.trim().ifBlank { "Concept Diagram" }.take(200)
            val nodeMaps = nodes.take(60).map {
                mapOf(
                    "id" to it.id.take(64),
                    "label" to it.label.take(120),
                    "level" to it.level,
                    "parentId" to it.parentId.take(64)
                )
            }
            val edgeMaps = edges.take(100).map {
                mapOf(
                    "from" to it.from.take(64),
                    "to" to it.to.take(64),
                    "label" to it.label.take(60)
                )
            }
            if (existingId.isNullOrBlank()) {
                val payload = buildMap<String, Any> {
                    put("userId", userId)
                    if (noteId.isNotBlank()) put("noteId", noteId.take(128))
                    put("title", safeTitle)
                    put("diagramType", diagramType.name)
                    put("nodes", nodeMaps)
                    put("edges", edgeMaps)
                    put("createdAt", FieldValue.serverTimestamp())
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.set(payload).await()
            } else {
                val updates = buildMap<String, Any> {
                    put("title", safeTitle)
                    put("diagramType", diagramType.name)
                    put("nodes", nodeMaps)
                    put("edges", edgeMaps)
                    put("updatedAt", FieldValue.serverTimestamp())
                }
                docRef.update(updates).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteFlowchart(userId: String, flowchartId: String): Result<Unit> {
        val docRef = userDoc(userId).collection("flowcharts").document(flowchartId)
        return try {
            requireOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Private Gallery & Documents ---
    fun observeMedia(userId: String): Flow<List<MediaItem>> =
        userDoc(userId).collection("media").snapshots()
            .map { snap ->
                snap.toObjects(MediaItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(userId, "users/$userId/media")

    suspend fun addMediaItem(
        userId: String,
        albumName: String,
        fileName: String,
        mimeType: String,
        localUri: String,
        description: String,
        ocrText: String,
        tags: List<String>,
        byteSize: Long
    ): Result<String> {
        val docRef = userDoc(userId).collection("media").document()
        return try {
            requireOwner(userId)
            val payload = mapOf(
                "userId" to userId,
                "albumName" to albumName.trim().ifBlank { "General" }.take(80),
                "fileName" to fileName.trim().ifBlank { "file" }.take(255),
                "mimeType" to mimeType.ifBlank { "application/octet-stream" }.take(120),
                "localUri" to localUri.take(1024),
                "description" to description.take(5000),
                "ocrText" to ocrText.take(20000),
                "tags" to tags.map { it.trim().take(50) }.filter { it.isNotEmpty() }.take(40),
                "byteSize" to byteSize.coerceIn(0L, 524_288_000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateMediaItem(
        userId: String,
        mediaId: String,
        albumName: String,
        description: String,
        tags: List<String>
    ): Result<Unit> {
        val docRef = userDoc(userId).collection("media").document(mediaId)
        return try {
            requireOwner(userId)
            docRef.update(
                mapOf(
                    "albumName" to albumName.trim().ifBlank { "General" }.take(80),
                    "description" to description.take(5000),
                    "tags" to tags.map { it.trim().take(50) }.filter { it.isNotEmpty() }.take(40),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteMediaItem(userId: String, mediaId: String): Result<Unit> {
        val docRef = userDoc(userId).collection("media").document(mediaId)
        return try {
            requireOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- Encrypted Private Vault ---
    fun observeVaultEntries(userId: String): Flow<List<VaultEntry>> =
        userDoc(userId).collection("vault").snapshots()
            .map { snap ->
                snap.toObjects(VaultEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.updatedAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(userId, "users/$userId/vault")

    suspend fun saveVaultEntry(
        userId: String,
        title: String,
        category: String,
        cipherText: String,
        iv: String,
        existingId: String? = null
    ): Result<String> {
        val docRef = if (existingId.isNullOrBlank()) {
            userDoc(userId).collection("vault").document()
        } else {
            userDoc(userId).collection("vault").document(existingId)
        }
        return try {
            requireOwner(userId)
            val safeTitle = title.trim().ifBlank { "Secret Entry" }.take(160)
            val safeCat = category.trim().ifBlank { "Secret" }.take(60)
            if (existingId.isNullOrBlank()) {
                val payload = mapOf(
                    "userId" to userId,
                    "title" to safeTitle,
                    "category" to safeCat,
                    "cipherText" to cipherText.take(100_000),
                    "iv" to iv.take(128),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "title" to safeTitle,
                        "category" to safeCat,
                        "cipherText" to cipherText.take(100_000),
                        "iv" to iv.take(128),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingId.isNullOrBlank()) OperationType.CREATE else OperationType.UPDATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun deleteVaultEntry(userId: String, entryId: String): Result<Unit> {
        val docRef = userDoc(userId).collection("vault").document(entryId)
        return try {
            requireOwner(userId)
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docRef.path)
            Result.failure(e)
        }
    }

    // --- AI Chat History ---
    fun observeChat(userId: String): Flow<List<ChatMessage>> =
        userDoc(userId).collection("chat").snapshots()
            .map { snap ->
                snap.toObjects(ChatMessage::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt ?: Timestamp(0, 0) }
            }
            .logAndRethrow(userId, "users/$userId/chat")

    suspend fun appendChatMessage(
        userId: String,
        role: String,
        text: String,
        refs: List<SourceRef> = emptyList()
    ): Result<String> {
        val docRef = userDoc(userId).collection("chat").document()
        return try {
            requireOwner(userId)
            val safeRole = if (role == "model") "model" else "user"
            val refMaps = refs.take(20).map {
                mapOf(
                    "type" to it.type.take(30),
                    "refId" to it.refId.take(128),
                    "title" to it.title.take(120)
                )
            }
            val payload = mapOf(
                "userId" to userId,
                "role" to safeRole,
                "text" to text.trim().ifBlank { "..." }.take(20_000),
                "refs" to refMaps,
                "createdAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun clearChatHistory(userId: String, messageIds: List<String>): Result<Unit> {
        return try {
            requireOwner(userId)
            val batch = db.batch()
            messageIds.take(400).forEach { id ->
                batch.delete(userDoc(userId).collection("chat").document(id))
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, "users/$userId/chat")
            Result.failure(e)
        }
    }
}
