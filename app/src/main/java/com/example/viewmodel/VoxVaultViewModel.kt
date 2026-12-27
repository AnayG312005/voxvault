package com.example.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.ai.VoxAiService
import com.example.core.SecuritySettings
import com.example.core.VaultCryptoManager
import com.example.data.VoxRepository
import com.example.model.Folder
import com.example.model.HomeModeToggle
import com.example.model.MediaItem
import com.example.model.Note
import com.example.model.UiState
import com.example.model.VoxScreen
import com.example.util.MediaStorageHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class VoxVaultViewModel(
    private val repository: VoxRepository,
    private val aiService: VoxAiService,
    private val cryptoManager: VaultCryptoManager,
    val currentUserId: String,
    val userDisplayName: String,
    val userEmail: String
) : ViewModel() {

    private companion object {
        const val TAG = "VoxVaultVM"
        const val STOP_TIMEOUT_MS = 5000L
    }

    val firstName: String
        get() = userDisplayName.trim().substringBefore(' ').ifBlank { "there" }

    private fun <T> Flow<T>.toUiStateFlow(): Flow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, "Stream error", root)
                emit(UiState.Error(root.message ?: "Unable to sync data."))
            }

    // --- Real-time Cloud Data Streams ---
    val foldersState: StateFlow<UiState<List<Folder>>> =
        repository.observeFolders(currentUserId)
            .toUiStateFlow()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val notesState: StateFlow<UiState<List<Note>>> =
        repository.observeNotes(currentUserId)
            .toUiStateFlow()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val mediaState: StateFlow<UiState<List<MediaItem>>> =
        repository.observeMedia(currentUserId)
            .toUiStateFlow()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val securitySettings: StateFlow<SecuritySettings> =
        cryptoManager.settingsFlow
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), SecuritySettings())

    // --- Focused Navigation State matching User Mockup ---
    private val _activeScreen = MutableStateFlow(VoxScreen.HOME)
    val activeScreen: StateFlow<VoxScreen> = _activeScreen.asStateFlow()

    private val _homeModeToggle = MutableStateFlow(HomeModeToggle.NOTES)
    val homeModeToggle: StateFlow<HomeModeToggle> = _homeModeToggle.asStateFlow()

    private val _selectedNoteId = MutableStateFlow<String?>(null)
    val selectedNoteId: StateFlow<String?> = _selectedNoteId.asStateFlow()

    private val _selectedFolderId = MutableStateFlow<String?>(null)
    val selectedFolderId: StateFlow<String?> = _selectedFolderId.asStateFlow()

    private val _photosSearchQuery = MutableStateFlow("")
    val photosSearchQuery: StateFlow<String> = _photosSearchQuery.asStateFlow()

    // --- AI Bubble / Status ---
    private val _isAiBusy = MutableStateFlow(false)
    val isAiBusy: StateFlow<Boolean> = _isAiBusy.asStateFlow()

    private val _assistantBubbleText = MutableStateFlow<String?>(null)
    val assistantBubbleText: StateFlow<String?> = _assistantBubbleText.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _errorBanner = MutableStateFlow<String?>(null)
    val errorBanner: StateFlow<String?> = _errorBanner.asStateFlow()

    // --- Photos Folder Lock State ---
    private val _photosUnlocked = MutableStateFlow(false)
    val photosUnlocked: StateFlow<Boolean> = _photosUnlocked.asStateFlow()

    private var lastBackgroundTimestamp: Long = 0L
    private var ttsSpeakCallback: ((String, String) -> Unit)? = null

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(
                userId = currentUserId,
                displayName = userDisplayName,
                email = userEmail,
                preferredLang = "en-IN",
                lockTimeoutMinutes = 5
            )
        }
    }

    fun attachTtsCallback(callback: (String, String) -> Unit) {
        ttsSpeakCallback = callback
    }

    fun setHomeMode(mode: HomeModeToggle) {
        _homeModeToggle.value = mode
    }

    fun navigateToHome() {
        _selectedNoteId.value = null
        _activeScreen.value = VoxScreen.HOME
    }

    fun openNotes() {
        _homeModeToggle.value = HomeModeToggle.NOTES
        _activeScreen.value = VoxScreen.NOTES
    }

    fun openPhotos() {
        _homeModeToggle.value = HomeModeToggle.PHOTOS
        _activeScreen.value = if (_photosUnlocked.value) VoxScreen.PHOTOS else VoxScreen.PHOTOS_LOCKED
    }

    fun selectNote(noteId: String?) {
        _selectedNoteId.value = noteId
    }

    fun selectFolder(folderId: String?) {
        _selectedFolderId.value = folderId
    }

    fun updatePhotosSearch(query: String) {
        _photosSearchQuery.value = query
    }

    fun clearBanners() {
        _statusBanner.value = null
        _errorBanner.value = null
    }

    fun showError(message: String) {
        _errorBanner.value = message
    }

    fun resetBubbleGreeting() {
        _assistantBubbleText.value = null
    }

    // --- Lifecycle Auto-Lock ---
    fun onAppBackgrounded() {
        lastBackgroundTimestamp = System.currentTimeMillis()
    }

    fun onAppResumed() {
        val settings = securitySettings.value
        if (lastBackgroundTimestamp == 0L) return
        val timeoutMs = settings.lockTimeoutMinutes * 60_000L
        val elapsed = System.currentTimeMillis() - lastBackgroundTimestamp
        if (timeoutMs == 0L || (settings.lockTimeoutMinutes < 1440 && elapsed >= timeoutMs)) {
            _photosUnlocked.value = false
            if (_activeScreen.value == VoxScreen.PHOTOS) {
                _activeScreen.value = VoxScreen.PHOTOS_LOCKED
            }
        }
        lastBackgroundTimestamp = 0L
    }

    // --- Lock / Unlock Methods (Fingerprint, PIN, Pattern, Retina/Biometric) ---
    fun lockPhotosNow() {
        _photosUnlocked.value = false
        _activeScreen.value = VoxScreen.PHOTOS_LOCKED
        _statusBanner.value = "Photos folder locked."
    }

    fun onUnlockSuccess() {
        _photosUnlocked.value = true
        _activeScreen.value = VoxScreen.PHOTOS
        _statusBanner.value = "Photos unlocked."
    }

    fun setupPin(pin: String, onDone: (Boolean) -> Unit) {
        if (pin.length < 4) {
            _errorBanner.value = "PIN must be at least 4 digits."
            onDone(false)
            return
        }
        viewModelScope.launch {
            cryptoManager.setVaultPin(pin)
            onUnlockSuccess()
            onDone(true)
        }
    }

    fun verifyPin(pin: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = cryptoManager.verifyVaultPin(pin)
            if (ok) {
                onUnlockSuccess()
            } else {
                _errorBanner.value = "Incorrect PIN. Please try again."
            }
            onResult(ok)
        }
    }

    fun setupPattern(patternSeq: String, onDone: (Boolean) -> Unit) {
        if (patternSeq.split("-").size < 4) {
            _errorBanner.value = "Connect at least 4 dots."
            onDone(false)
            return
        }
        viewModelScope.launch {
            cryptoManager.setPattern(patternSeq)
            onUnlockSuccess()
            onDone(true)
        }
    }

    fun verifyPattern(patternSeq: String, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val ok = cryptoManager.verifyPattern(patternSeq)
            if (ok) {
                onUnlockSuccess()
            } else {
                _errorBanner.value = "Pattern didn't match. Try again."
            }
            onResult(ok)
        }
    }

    // --- Preferences ---
    fun toggleLanguage() {
        val next = if (securitySettings.value.preferredLang == "hi-IN") "en-IN" else "hi-IN"
        viewModelScope.launch {
            cryptoManager.setPreferredLang(next)
            repository.updateUserPreferences(currentUserId, next, securitySettings.value.lockTimeoutMinutes)
        }
    }

    fun setTtsEnabled(enabled: Boolean) {
        viewModelScope.launch { cryptoManager.setTtsEnabled(enabled) }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch { cryptoManager.setBiometricEnabled(enabled) }
    }

    fun setLockTimeoutMinutes(minutes: Int) {
        viewModelScope.launch {
            cryptoManager.setLockTimeoutMinutes(minutes)
            repository.updateUserPreferences(currentUserId, securitySettings.value.preferredLang, minutes)
            _statusBanner.value = "Auto-lock updated."
        }
    }

    private fun currentFolders(): List<Folder> =
        (foldersState.value as? UiState.Success)?.data.orEmpty()

    private fun currentNotes(): List<Note> =
        (notesState.value as? UiState.Success)?.data.orEmpty()

    private fun speakIfEnabled(text: String, lang: String) {
        if (securitySettings.value.ttsEnabled) {
            ttsSpeakCallback?.invoke(text, lang)
        }
    }

    // --- Voice Command Execution ---
    fun executeVoiceCommand(transcript: String) {
        val clean = transcript.trim()
        if (clean.isEmpty()) return
        val lang = securitySettings.value.preferredLang

        viewModelScope.launch {
            _isAiBusy.value = true
            _assistantBubbleText.value = "Thinking…"
            _errorBanner.value = null
            try {
                val folders = currentFolders()
                val notes = currentNotes()
                val parsed = aiService.parseVoiceCommand(
                    transcript = clean,
                    languageCode = lang,
                    existingFolders = folders.map { it.name },
                    recentNoteTitles = notes.map { it.title }
                )

                var replyText = parsed.reply
                when (parsed.action) {
                    "CREATE_FOLDER" -> {
                        val name = parsed.targetName.ifBlank { "New Folder" }
                        repository.createFolder(currentUserId, name).onSuccess {
                            replyText = "Created folder \"$name\"."
                            _statusBanner.value = replyText
                        }.onFailure {
                            replyText = it.localizedMessage ?: "Couldn't create folder."
                            _errorBanner.value = replyText
                        }
                    }

                    "CREATE_NOTE" -> {
                        val raw = parsed.content.ifBlank { clean }
                        val structured = aiService.structureNoteFromSpeech(raw, lang, folders.map { it.name })
                        val folderId = folders.firstOrNull {
                            it.name.equals(structured.suggestedFolder, ignoreCase = true)
                        }?.id.orEmpty()
                        repository.createNote(
                            userId = currentUserId,
                            title = structured.title,
                            content = structured.content,
                            folderId = folderId,
                            rawTranscript = raw,
                            summary = structured.summary,
                            revisionNotes = structured.revisionNotes,
                            keyPoints = structured.keyPoints,
                            keywords = structured.keywords,
                            language = lang
                        ).onSuccess { id ->
                            replyText = "Saved note \"${structured.title}\"!"
                            _statusBanner.value = replyText
                            _selectedNoteId.value = id
                            _activeScreen.value = VoxScreen.NOTES
                        }.onFailure {
                            replyText = it.localizedMessage ?: "Couldn't save note."
                            _errorBanner.value = replyText
                        }
                    }

                    "LIST_NOTES" -> {
                        openNotes()
                        replyText = "Here are your ${notes.size} notes."
                    }

                    "SEARCH_MEDIA" -> {
                        _photosSearchQuery.value = parsed.targetName
                        openPhotos()
                    }

                    "MOVE_NOTE" -> {
                        val note = notes.firstOrNull {
                            parsed.targetName.isNotBlank() && it.title.contains(parsed.targetName, ignoreCase = true)
                        }
                        val destName = parsed.secondaryTarget.ifBlank { parsed.targetName }
                        val folder = folders.firstOrNull { it.name.contains(destName, ignoreCase = true) }
                        if (note != null) {
                            val fid = folder?.id ?: repository.createFolder(currentUserId, destName).getOrNull().orEmpty()
                            if (fid.isNotBlank()) {
                                repository.updateNote(currentUserId, note.id, folderId = fid)
                                replyText = "Moved \"${note.title}\" to \"$destName\"."
                                _statusBanner.value = replyText
                            }
                        } else {
                            replyText = "I couldn't find that note."
                        }
                    }

                    "NAVIGATE_MODE" -> {
                        when (parsed.targetMode.uppercase()) {
                            "NOTES" -> openNotes()
                            "GALLERY", "VAULT" -> openPhotos()
                            else -> navigateToHome()
                        }
                    }

                    else -> {
                        // Answer directly inside the robot's speech bubble
                    }
                }

                _assistantBubbleText.value = replyText
                speakIfEnabled(replyText, lang)
            } catch (e: TimeoutCancellationException) {
                _assistantBubbleText.value = "Request timed out. Please try again."
                _errorBanner.value = "AI request timed out."
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Voice command failed", e)
                _assistantBubbleText.value = "Oops, I ran into an error."
                _errorBanner.value = e.localizedMessage ?: "Voice command failed."
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    // --- Folders & Notes CRUD ---
    fun createFolder(name: String) {
        viewModelScope.launch {
            repository.createFolder(currentUserId, name, colorHex = "#3B82F6")
                .onSuccess { _statusBanner.value = "Folder \"$name\" created." }
                .onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to create folder." }
        }
    }

    fun deleteFolder(folderId: String) {
        viewModelScope.launch {
            repository.deleteFolder(currentUserId, folderId)
                .onSuccess {
                    if (_selectedFolderId.value == folderId) _selectedFolderId.value = null
                    _statusBanner.value = "Folder deleted."
                }
        }
    }

    fun generateAndSaveNote(rawText: String, targetFolderId: String = "") {
        val clean = rawText.trim()
        if (clean.isEmpty()) return
        val lang = securitySettings.value.preferredLang
        viewModelScope.launch {
            _isAiBusy.value = true
            try {
                val folders = currentFolders()
                val structured = aiService.structureNoteFromSpeech(clean, lang, folders.map { it.name })
                val fid = targetFolderId.ifBlank {
                    folders.firstOrNull { it.name.equals(structured.suggestedFolder, ignoreCase = true) }?.id.orEmpty()
                }
                repository.createNote(
                    userId = currentUserId,
                    title = structured.title,
                    content = structured.content,
                    folderId = fid,
                    rawTranscript = clean,
                    summary = structured.summary,
                    revisionNotes = structured.revisionNotes,
                    keyPoints = structured.keyPoints,
                    keywords = structured.keywords,
                    language = lang
                ).onSuccess { id ->
                    _selectedNoteId.value = id
                    _statusBanner.value = "Saved \"${structured.title}\""
                }.onFailure {
                    _errorBanner.value = it.localizedMessage ?: "Failed to save note."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorBanner.value = e.localizedMessage ?: "AI note generation failed."
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun updateNoteDetails(noteId: String, title: String, content: String, folderId: String) {
        viewModelScope.launch {
            repository.updateNote(currentUserId, noteId, title = title, content = content, folderId = folderId)
                .onSuccess { _statusBanner.value = "Note saved." }
                .onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to update note." }
        }
    }

    fun toggleNoteFavorite(note: Note) {
        viewModelScope.launch {
            repository.updateNote(currentUserId, note.id, favorite = !note.favorite)
        }
    }

    fun deleteNote(noteId: String) {
        viewModelScope.launch {
            repository.deleteNote(currentUserId, noteId)
                .onSuccess {
                    if (_selectedNoteId.value == noteId) _selectedNoteId.value = null
                    _statusBanner.value = "Note deleted."
                }
        }
    }

    // --- Photos CRUD ---
    fun importPhotoWithConsent(
        context: Context,
        uri: Uri,
        albumName: String,
        manualDescription: String,
        runAiOcr: Boolean
    ) {
        viewModelScope.launch {
            _isAiBusy.value = true
            try {
                val copied = MediaStorageHelper.copyUriToPrivateVault(context, uri)
                var desc = manualDescription.trim()
                var ocr = ""
                var tags = emptyList<String>()
                var album = albumName.trim().ifBlank { "Private" }

                if (runAiOcr && copied.mimeType.startsWith("image/")) {
                    val bitmap = MediaStorageHelper.decodeSampledBitmap(copied.absolutePath)
                    if (bitmap != null) {
                        val analysis = aiService.analyzeImageForVault(bitmap, copied.fileName)
                        bitmap.recycle()
                        if (desc.isBlank()) desc = analysis.description
                        ocr = analysis.ocrText
                        tags = analysis.tags
                        if (albumName.isBlank()) album = analysis.suggestedAlbum
                    }
                }

                repository.addMediaItem(
                    userId = currentUserId,
                    albumName = album,
                    fileName = copied.fileName,
                    mimeType = copied.mimeType,
                    localUri = copied.absolutePath,
                    description = desc,
                    ocrText = ocr,
                    tags = tags,
                    byteSize = copied.byteSize
                ).onSuccess {
                    _statusBanner.value = "Saved \"${copied.fileName}\" privately."
                }.onFailure {
                    _errorBanner.value = it.localizedMessage ?: "Failed to save photo."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _errorBanner.value = e.localizedMessage ?: "Failed to import photo."
            } finally {
                _isAiBusy.value = false
            }
        }
    }

    fun deletePhoto(item: MediaItem) {
        viewModelScope.launch {
            MediaStorageHelper.deleteLocalFile(item.localUri)
            repository.deleteMediaItem(currentUserId, item.id)
                .onSuccess { _statusBanner.value = "Photo removed." }
        }
    }
}
