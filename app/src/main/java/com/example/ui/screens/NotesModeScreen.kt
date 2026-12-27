package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.Folder
import com.example.model.Note
import com.example.model.NoteViewTab
import com.example.model.UiState
import com.example.ui.components.PastelCircleButton
import com.example.ui.components.PastelGlassCard
import com.example.ui.components.PastelWaveBackground
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkNavy
import com.example.ui.theme.InkSlate
import com.example.ui.theme.RoseError
import com.example.ui.theme.SoftGlassBorder
import com.example.ui.theme.SoftGlassSurface
import com.example.ui.theme.VoxBlueBright
import com.example.ui.theme.VoxBlueSoft
import com.example.ui.theme.VoxRoyalBlue
import com.example.ui.theme.WarmStar
import com.example.viewmodel.VoxVaultViewModel
import com.example.voice.VoiceEngine

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotesModeScreen(
    viewModel: VoxVaultViewModel,
    voiceEngine: VoiceEngine
) {
    val context = LocalContext.current
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val foldersState by viewModel.foldersState.collectAsStateWithLifecycle()
    val selectedNoteId by viewModel.selectedNoteId.collectAsStateWithLifecycle()
    val selectedFolderId by viewModel.selectedFolderId.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val settings by viewModel.securitySettings.collectAsStateWithLifecycle()

    val isListening by voiceEngine.isListening.collectAsStateWithLifecycle()
    val partialText by voiceEngine.partialText.collectAsStateWithLifecycle()

    val folders = (foldersState as? UiState.Success)?.data.orEmpty()
    val allNotes = (notesState as? UiState.Success)?.data.orEmpty()
    val activeNote = allNotes.firstOrNull { it.id == selectedNoteId }

    var searchQuery by remember { mutableStateOf("") }
    var showCreateNoteDialog by remember { mutableStateOf(false) }
    var showCreateFolderDialog by remember { mutableStateOf(false) }
    var newNoteRawText by remember { mutableStateOf("") }

    BackHandler {
        if (activeNote != null) {
            viewModel.selectNote(null)
        } else {
            viewModel.navigateToHome()
        }
    }

    LaunchedEffect(partialText, showCreateNoteDialog) {
        if (showCreateNoteDialog && partialText.isNotBlank()) {
            newNoteRawText = partialText
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voiceEngine.startListening(settings.preferredLang) { spoken ->
                newNoteRawText = spoken
                showCreateNoteDialog = true
            }
        } else {
            viewModel.showError("Microphone permission is required for voice notes.")
        }
    }

    val filteredNotes = remember(allNotes, selectedFolderId, searchQuery) {
        allNotes.filter { note ->
            val matchFolder = selectedFolderId.isNullOrBlank() || note.folderId == selectedFolderId
            val matchSearch = searchQuery.isBlank() ||
                note.title.contains(searchQuery, ignoreCase = true) ||
                note.content.contains(searchQuery, ignoreCase = true) ||
                note.keywords.any { it.contains(searchQuery, ignoreCase = true) }
            matchFolder && matchSearch
        }
    }

    val notesPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_mock_notes_icon) else null

    PastelWaveBackground {
        if (activeNote != null) {
            NoteDetailView(
                note = activeNote,
                folders = folders,
                onBack = { viewModel.selectNote(null) },
                onSave = { title, content, fid ->
                    viewModel.updateNoteDetails(activeNote.id, title, content, fid)
                },
                onToggleFavorite = { viewModel.toggleNoteFavorite(activeNote) },
                onDelete = { viewModel.deleteNote(activeNote.id) }
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PastelCircleButton(
                        onClick = { viewModel.navigateToHome() },
                        modifier = Modifier.testTag("notes_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back to Home",
                            tint = InkNavy,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    AsyncImage(
                        model = R.drawable.img_mock_notes_icon,
                        contentDescription = null,
                        placeholder = notesPreview,
                        error = notesPreview,
                        modifier = Modifier.size(34.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Your Notes",
                            style = MaterialTheme.typography.headlineLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                            color = InkNavy
                        )
                        Text(
                            text = "${allNotes.size} notes • ${folders.size} folders",
                            style = MaterialTheme.typography.bodySmall,
                            color = InkSlate
                        )
                    }
                    PastelCircleButton(
                        onClick = { showCreateFolderDialog = true },
                        modifier = Modifier.testTag("create_folder_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CreateNewFolder,
                            contentDescription = "Create folder",
                            tint = VoxRoyalBlue,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    PastelCircleButton(
                        onClick = {
                            newNoteRawText = ""
                            showCreateNoteDialog = true
                        },
                        modifier = Modifier.testTag("create_note_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New note",
                            tint = VoxRoyalBlue,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Search bar
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search notes or keywords…", color = InkMuted) },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = VoxRoyalBlue) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search", tint = InkSlate)
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(20.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = Color.White.copy(alpha = 0.9f),
                        unfocusedContainerColor = Color.White.copy(alpha = 0.8f),
                        focusedBorderColor = VoxBlueBright,
                        unfocusedBorderColor = Color.White,
                        focusedTextColor = InkNavy,
                        unfocusedTextColor = InkNavy
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .testTag("notes_search_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Folder Filter Chips
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        FolderPillChip(
                            label = "All",
                            selected = selectedFolderId.isNullOrBlank(),
                            onClick = { viewModel.selectFolder(null) },
                            onDelete = null
                        )
                    }
                    items(folders, key = { it.id }) { folder ->
                        FolderPillChip(
                            label = folder.name,
                            selected = selectedFolderId == folder.id,
                            onClick = { viewModel.selectFolder(folder.id) },
                            onDelete = { viewModel.deleteFolder(folder.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                when (val state = notesState) {
                    is UiState.Loading -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = VoxRoyalBlue)
                        }
                    }

                    is UiState.Error -> {
                        Box(modifier = Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                            Text(state.message, color = RoseError, style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    is UiState.Success -> {
                        if (filteredNotes.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .padding(32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                PastelGlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        modifier = Modifier.padding(24.dp)
                                    ) {
                                        AsyncImage(
                                            model = R.drawable.img_mock_notes_icon,
                                            contentDescription = null,
                                            placeholder = notesPreview,
                                            error = notesPreview,
                                            modifier = Modifier.size(64.dp)
                                        )
                                        Spacer(modifier = Modifier.height(10.dp))
                                        Text(
                                            text = "No notes yet",
                                            style = MaterialTheme.typography.titleLarge,
                                            color = InkNavy
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Tap + or dictate by voice and VoxVault will organize your thoughts automatically.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = InkSlate
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Button(
                                            onClick = {
                                                newNoteRawText = ""
                                                showCreateNoteDialog = true
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue),
                                            shape = RoundedCornerShape(16.dp)
                                        ) {
                                            Icon(Icons.Rounded.Add, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Create Note", color = Color.White)
                                        }
                                    }
                                }
                            }
                        } else {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                items(filteredNotes, key = { it.id }) { note ->
                                    val folderName = folders.firstOrNull { it.id == note.folderId }?.name
                                    PastelGlassCard(
                                        onClick = { viewModel.selectNote(note.id) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("note_card_${note.id}")
                                    ) {
                                        Column(modifier = Modifier.padding(16.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    text = note.title.ifBlank { "Untitled Note" },
                                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                                    color = InkNavy,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f)
                                                )
                                                IconButton(
                                                    onClick = { viewModel.toggleNoteFavorite(note) }
                                                ) {
                                                    Icon(
                                                        imageVector = if (note.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                                        contentDescription = "Favorite note",
                                                        tint = if (note.favorite) WarmStar else InkMuted
                                                    )
                                                }
                                            }
                                            if (note.summary.isNotBlank() || note.content.isNotBlank()) {
                                                Text(
                                                    text = note.summary.ifBlank { note.content },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = InkSlate,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(8.dp))
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (!folderName.isNullOrBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = VoxBlueSoft
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        ) {
                                                            Icon(Icons.Rounded.Folder, contentDescription = null, tint = VoxRoyalBlue, modifier = Modifier.size(13.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(folderName, style = MaterialTheme.typography.labelSmall, color = VoxRoyalBlue)
                                                        }
                                                    }
                                                }
                                                note.keywords.take(3).forEach { kw ->
                                                    Surface(
                                                        shape = RoundedCornerShape(10.dp),
                                                        color = SoftGlassSurface
                                                    ) {
                                                        Text(
                                                            text = kw,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = InkSlate,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                                item { Spacer(modifier = Modifier.height(20.dp)) }
                            }
                        }
                    }
                }
            }
        }
    }

    // Create Folder Dialog
    if (showCreateFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateFolderDialog = false },
            containerColor = Color.White,
            title = { Text("New Folder", color = InkNavy) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    placeholder = { Text("e.g., College, Personal, Work") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VoxRoyalBlue,
                        unfocusedBorderColor = SoftGlassBorder,
                        focusedTextColor = InkNavy,
                        unfocusedTextColor = InkNavy
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (folderName.isNotBlank()) {
                            viewModel.createFolder(folderName.trim())
                            showCreateFolderDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue)
                ) { Text("Create", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showCreateFolderDialog = false }) { Text("Cancel", color = InkSlate) }
            }
        )
    }

    // Create / Dictate Smart Note Dialog
    if (showCreateNoteDialog) {
        AlertDialog(
            onDismissRequest = {
                voiceEngine.stopListening()
                showCreateNoteDialog = false
            },
            containerColor = Color.White,
            title = {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("New AI Note", color = InkNavy, modifier = Modifier.weight(1f))
                    Surface(
                        onClick = {
                            if (isListening) {
                                voiceEngine.stopListening()
                            } else {
                                val granted = ContextCompat.checkSelfPermission(
                                    context, Manifest.permission.RECORD_AUDIO
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    voiceEngine.startListening(settings.preferredLang) { spoken ->
                                        newNoteRawText = spoken
                                    }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        },
                        shape = CircleShape,
                        color = if (isListening) RoseError else VoxBlueSoft,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isListening) "Stop dictation" else "Dictate note",
                                tint = if (isListening) Color.White else VoxRoyalBlue
                            )
                        }
                    }
                }
            },
            text = {
                OutlinedTextField(
                    value = newNoteRawText,
                    onValueChange = { newNoteRawText = it },
                    placeholder = {
                        Text(
                            if (isListening) "Listening…" else "Speak or type anything — VoxVault will summarize and structure it."
                        )
                    },
                    minLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = VoxRoyalBlue,
                        unfocusedBorderColor = SoftGlassBorder,
                        focusedTextColor = InkNavy,
                        unfocusedTextColor = InkNavy
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (newNoteRawText.isNotBlank()) {
                            voiceEngine.stopListening()
                            viewModel.generateAndSaveNote(newNoteRawText, selectedFolderId.orEmpty())
                            showCreateNoteDialog = false
                        }
                    },
                    enabled = !isAiBusy && newNoteRawText.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue)
                ) {
                    if (isAiBusy) {
                        CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    } else {
                        Text("Save Note", color = Color.White)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    voiceEngine.stopListening()
                    showCreateNoteDialog = false
                }) { Text("Cancel", color = InkSlate) }
            }
        )
    }
}

@Composable
private fun FolderPillChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) VoxRoyalBlue else Color.White.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, if (selected) VoxRoyalBlue else SoftGlassBorder),
        modifier = Modifier.height(40.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = if (onDelete != null && selected) 6.dp else 14.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp),
                color = if (selected) Color.White else InkNavy
            )
            if (onDelete != null && selected) {
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Delete folder $label",
                    tint = Color.White,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { onDelete() }
                )
            }
        }
    }
}

@Composable
private fun NoteDetailView(
    note: Note,
    folders: List<Folder>,
    onBack: () -> Unit,
    onSave: (String, String, String) -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    var title by remember(note.id) { mutableStateOf(note.title) }
    var content by remember(note.id) { mutableStateOf(note.content) }
    var folderId by remember(note.id) { mutableStateOf(note.folderId) }
    var activeTab by remember(note.id) { mutableStateOf(NoteViewTab.DETAILED) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            PastelCircleButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Back to Notes",
                    tint = InkNavy,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            PastelCircleButton(onClick = onToggleFavorite) {
                Icon(
                    imageVector = if (note.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                    contentDescription = "Toggle favorite",
                    tint = if (note.favorite) WarmStar else InkSlate
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            PastelCircleButton(onClick = { showDeleteConfirm = true }) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete note", tint = RoseError)
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Tab Switcher
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(NoteViewTab.entries) { tab ->
                val selected = activeTab == tab
                Surface(
                    onClick = { activeTab = tab },
                    shape = RoundedCornerShape(18.dp),
                    color = if (selected) VoxRoyalBlue else Color.White.copy(alpha = 0.85f),
                    border = BorderStroke(1.dp, if (selected) VoxRoyalBlue else SoftGlassBorder)
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.5.sp),
                        color = if (selected) Color.White else InkSlate,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (activeTab) {
                NoteViewTab.DETAILED -> {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Title") },
                        singleLine = true,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White.copy(alpha = 0.85f),
                            focusedBorderColor = VoxBlueBright,
                            unfocusedBorderColor = Color.White,
                            focusedTextColor = InkNavy,
                            unfocusedTextColor = InkNavy
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (folders.isNotEmpty()) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(folders, key = { it.id }) { folder ->
                                val picked = folderId == folder.id
                                Surface(
                                    onClick = { folderId = if (picked) "" else folder.id },
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (picked) VoxBlueSoft else Color.White.copy(alpha = 0.7f),
                                    border = BorderStroke(1.dp, if (picked) VoxBlueBright else SoftGlassBorder)
                                ) {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (picked) VoxRoyalBlue else InkSlate,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = content,
                        onValueChange = { content = it },
                        label = { Text("Notes") },
                        minLines = 10,
                        shape = RoundedCornerShape(18.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White.copy(alpha = 0.85f),
                            focusedBorderColor = VoxBlueBright,
                            unfocusedBorderColor = Color.White,
                            focusedTextColor = InkNavy,
                            unfocusedTextColor = InkNavy
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { onSave(title.trim(), content.trim(), folderId) },
                        shape = RoundedCornerShape(18.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("save_note_button")
                    ) {
                        Text("Save Changes", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    }
                }

                NoteViewTab.SUMMARY -> {
                    PastelGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = note.summary.ifBlank { "No summary generated yet." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkNavy,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }

                NoteViewTab.REVISION -> {
                    PastelGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = note.revisionNotes.ifBlank { note.content.ifBlank { "No revision notes yet." } },
                            style = MaterialTheme.typography.bodyMedium,
                            color = InkNavy,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }

                NoteViewTab.KEY_POINTS -> {
                    PastelGlassCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (note.keyPoints.isEmpty()) {
                                Text("No key points extracted yet.", style = MaterialTheme.typography.bodyMedium, color = InkSlate)
                            } else {
                                note.keyPoints.forEach { pt ->
                                    Row(verticalAlignment = Alignment.Top) {
                                        Box(
                                            modifier = Modifier
                                                .padding(top = 7.dp)
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(VoxRoyalBlue)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(pt, style = MaterialTheme.typography.bodyMedium, color = InkNavy)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = Color.White,
            title = { Text("Delete Note?", color = InkNavy) },
            text = { Text("This note will be permanently removed.", color = InkSlate) },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoseError)
                ) { Text("Delete", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel", color = InkSlate) }
            }
        )
    }
}
