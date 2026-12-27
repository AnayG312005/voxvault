package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.Translate
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.HomeModeToggle
import com.example.model.UiState
import com.example.ui.components.CurvedVoiceBottomDock
import com.example.ui.components.InteractivePatternLockPad
import com.example.ui.components.LightPinKeypad
import com.example.ui.components.PastelCircleButton
import com.example.ui.components.PastelGlassCard
import com.example.ui.components.PastelWaveBackground
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkNavy
import com.example.ui.theme.InkSlate
import com.example.ui.theme.LockLavenderEnd
import com.example.ui.theme.LockOrange
import com.example.ui.theme.LockPeachStart
import com.example.ui.theme.PearlCard
import com.example.ui.theme.PearlCardBorder
import com.example.ui.theme.PrivacyTeal
import com.example.ui.theme.PrivacyTealSoft
import com.example.ui.theme.RoseError
import com.example.ui.theme.SoftGlassBorder
import com.example.ui.theme.SoftGlassSurface
import com.example.ui.theme.VoxBlueBright
import com.example.ui.theme.VoxBlueSoft
import com.example.ui.theme.VoxRoyalBlue
import com.example.viewmodel.VoxVaultViewModel
import com.example.voice.VoiceEngine

@Composable
fun HomeScreen(
    viewModel: VoxVaultViewModel,
    voiceEngine: VoiceEngine,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val foldersState by viewModel.foldersState.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val homeMode by viewModel.homeModeToggle.collectAsStateWithLifecycle()
    val photosUnlocked by viewModel.photosUnlocked.collectAsStateWithLifecycle()
    val assistantBubbleText by viewModel.assistantBubbleText.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()
    val settings by viewModel.securitySettings.collectAsStateWithLifecycle()

    val isListening by voiceEngine.isListening.collectAsStateWithLifecycle()
    val partialText by voiceEngine.partialText.collectAsStateWithLifecycle()
    val rmsLevel by voiceEngine.rmsLevel.collectAsStateWithLifecycle()
    val voiceError by voiceEngine.errorMessage.collectAsStateWithLifecycle()

    LaunchedEffect(voiceError) {
        if (!voiceError.isNullOrBlank()) {
            viewModel.showError(voiceError.orEmpty())
            voiceEngine.clearError()
        }
    }

    val startVoiceCapture = {
        voiceEngine.stopSpeaking()
        voiceEngine.startListening(settings.preferredLang) { spoken ->
            viewModel.executeVoiceCommand(spoken)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startVoiceCapture()
        } else {
            viewModel.showError("Microphone permission is needed to use Tap to Speak.")
        }
    }

    val notes = (notesState as? UiState.Success)?.data.orEmpty()
    val folders = (foldersState as? UiState.Success)?.data.orEmpty()
    val photos = (mediaState as? UiState.Success)?.data.orEmpty()
    val albumCount = remember(photos) {
        photos.map { it.albumName.trim() }.filter { it.isNotEmpty() }.distinct().size
    }

    var showSettingsDialog by remember { mutableStateOf(false) }
    var showMoreDialog by remember { mutableStateOf(false) }
    var showQuickFolderDialog by remember { mutableStateOf(false) }
    var showQuickNoteDialog by remember { mutableStateOf(false) }
    var showPinSetupDialog by remember { mutableStateOf(false) }
    var showPatternSetupDialog by remember { mutableStateOf(false) }

    val logoPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_mock_sparkle_logo) else null
    val robotPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_vox_robot_clean) else null
    val notesPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_mock_notes_icon) else null
    val photosPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_mock_photos_icon) else null
    val lockPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_vox_orange_lock) else null

    val bubbleMessage = when {
        isListening && partialText.isNotBlank() -> "“$partialText”"
        isListening -> "Listening… Go ahead!"
        !assistantBubbleText.isNullOrBlank() -> assistantBubbleText.orEmpty()
        else -> "Hello ${viewModel.firstName}! \uD83D\uDC4B\nWhat would you like to access today?"
    }

    PastelWaveBackground {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 12.dp, bottom = 122.dp)
                    .widthIn(max = 540.dp)
                    .align(Alignment.TopCenter),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Top Header: Sparkle Logo + VoxVault + Settings Gear
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AsyncImage(
                        model = R.drawable.img_mock_sparkle_logo,
                        contentDescription = "VoxVault logo",
                        placeholder = logoPreview,
                        error = logoPreview,
                        modifier = Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "VoxVault",
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 26.sp,
                                fontWeight = FontWeight.ExtraBold
                            ),
                            color = InkNavy
                        )
                        Text(
                            text = "Your AI Personal Locker \uD83D\uDC99",
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Medium
                            ),
                            color = InkSlate
                        )
                    }
                    PastelCircleButton(
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier.testTag("home_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Settings",
                            tint = InkNavy,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Hero Row: Cute AI Robot + Pearl Speech Bubble
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(30.dp),
                        color = Color.White.copy(alpha = 0.55f),
                        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.9f)),
                        shadowElevation = 6.dp,
                        modifier = Modifier
                            .size(144.dp)
                            .clickable {
                                if (!isListening) viewModel.resetBubbleGreeting()
                            }
                    ) {
                        AsyncImage(
                            model = R.drawable.img_vox_robot_clean,
                            contentDescription = "VoxVault AI robot assistant",
                            placeholder = robotPreview,
                            error = robotPreview,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    // Speech Bubble with subtle left tail
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Canvas(modifier = Modifier.size(width = 10.dp, height = 18.dp)) {
                            val tail = Path().apply {
                                moveTo(size.width, 0f)
                                lineTo(0f, size.height * 0.55f)
                                lineTo(size.width, size.height)
                                close()
                            }
                            drawPath(tail, Color.White.copy(alpha = 0.94f))
                        }
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = Color.White.copy(alpha = 0.94f),
                            border = BorderStroke(1.5.dp, Color.White),
                            shadowElevation = 6.dp,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = bubbleMessage,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 21.sp,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = InkNavy,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Mode Switcher Pill (Notes Mode | Photos Mode)
                Surface(
                    shape = RoundedCornerShape(34.dp),
                    color = PearlCard,
                    border = BorderStroke(1.5.dp, PearlCardBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ModeToggleChip(
                            label = "Notes Mode",
                            icon = { tint ->
                                Icon(
                                    imageVector = Icons.Rounded.EditNote,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(24.dp)
                                )
                            },
                            selected = homeMode == HomeModeToggle.NOTES,
                            onClick = { viewModel.setHomeMode(HomeModeToggle.NOTES) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_notes_mode")
                        )
                        ModeToggleChip(
                            label = "Photos Mode",
                            icon = { tint ->
                                Icon(
                                    imageVector = Icons.Outlined.Image,
                                    contentDescription = null,
                                    tint = tint,
                                    modifier = Modifier.size(22.dp)
                                )
                            },
                            selected = homeMode == HomeModeToggle.PHOTOS,
                            onClick = { viewModel.setHomeMode(HomeModeToggle.PHOTOS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("toggle_photos_mode")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Switch between modes",
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    color = InkSlate,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Card 1: Your Notes
                HomeFeatureCard(
                    iconRes = R.drawable.img_mock_notes_icon,
                    iconPreview = notesPreview,
                    iconContentDesc = "Your notes icon",
                    title = "Your Notes",
                    subtitle = "${notes.size} ${if (notes.size == 1) "Note" else "Notes"} • ${folders.size} ${if (folders.size == 1) "Folder" else "Folders"}",
                    highlighted = homeMode == HomeModeToggle.NOTES,
                    onClick = { viewModel.openNotes() },
                    modifier = Modifier.testTag("card_your_notes")
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Card 2: Your Photos
                HomeFeatureCard(
                    iconRes = R.drawable.img_mock_photos_icon,
                    iconPreview = photosPreview,
                    iconContentDesc = "Your photos icon",
                    title = "Your Photos",
                    subtitle = "${photos.size} ${if (photos.size == 1) "Photo" else "Photos"} • $albumCount ${if (albumCount == 1) "Album" else "Albums"}",
                    highlighted = homeMode == HomeModeToggle.PHOTOS,
                    onClick = { viewModel.openPhotos() },
                    modifier = Modifier.testTag("card_your_photos")
                )

                Spacer(modifier = Modifier.height(14.dp))

                // Card 3: Peach-to-Lavender Lock Status Banner
                Surface(
                    onClick = {
                        if (photosUnlocked) viewModel.lockPhotosNow() else viewModel.openPhotos()
                    },
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.9f)),
                    shadowElevation = 5.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("card_photos_lock_status")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                if (photosUnlocked) {
                                    Brush.horizontalGradient(listOf(PrivacyTealSoft, Color(0xFFE0F2FE)))
                                } else {
                                    Brush.horizontalGradient(listOf(LockPeachStart, LockLavenderEnd))
                                }
                            )
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (photosUnlocked) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.72f))
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.LockOpen,
                                    contentDescription = "Photos unlocked",
                                    tint = PrivacyTeal,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        } else {
                            AsyncImage(
                                model = R.drawable.img_vox_orange_lock,
                                contentDescription = "Photos folder locked",
                                placeholder = lockPreview,
                                error = lockPreview,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(44.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (photosUnlocked) "Photos Folder is Unlocked" else "Photos Folder is Locked",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = 16.5.sp,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = InkNavy
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = if (photosUnlocked) "Tap to lock your private photos" else "Unlock to view your private photos",
                                style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.sp),
                                color = InkSlate
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = if (photosUnlocked) "Lock photos" else "Unlock photos",
                            tint = if (photosUnlocked) PrivacyTeal else InkNavy,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            // Sculpted Curved Pearl Bottom Navigation Dock with glowing "Tap to Speak" mic button
            CurvedVoiceBottomDock(
                isListening = isListening,
                isProcessing = isAiBusy,
                rmsLevel = rmsLevel,
                homeSelected = true,
                onHomeClick = { viewModel.resetBubbleGreeting() },
                onMicClick = {
                    if (isListening) {
                        voiceEngine.stopListening()
                    } else {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) startVoiceCapture()
                        else micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    }
                },
                onMoreClick = { showMoreDialog = true },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    // "More" quick actions sheet dialog
    if (showMoreDialog) {
        AlertDialog(
            onDismissRequest = { showMoreDialog = false },
            containerColor = Color.White,
            title = {
                Text("Quick Actions", style = MaterialTheme.typography.titleLarge, color = InkNavy)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    QuickActionRow(
                        icon = Icons.Rounded.Add,
                        title = "New Note",
                        subtitle = "Write or dictate a smart note",
                        onClick = {
                            showMoreDialog = false
                            showQuickNoteDialog = true
                        }
                    )
                    QuickActionRow(
                        icon = Icons.Rounded.CreateNewFolder,
                        title = "Create Folder",
                        subtitle = "Organize your notes neatly",
                        onClick = {
                            showMoreDialog = false
                            showQuickFolderDialog = true
                        }
                    )
                    QuickActionRow(
                        icon = Icons.Rounded.Translate,
                        title = "Voice Language: ${if (settings.preferredLang == "hi-IN") "हिन्दी (Hindi)" else "English"}",
                        subtitle = "Tap to switch EN / हिं",
                        onClick = {
                            viewModel.toggleLanguage()
                            showMoreDialog = false
                        }
                    )
                    QuickActionRow(
                        icon = Icons.Outlined.Lock,
                        title = "Lock Photos Now",
                        subtitle = "Require unlock on next visit",
                        onClick = {
                            viewModel.lockPhotosNow()
                            showMoreDialog = false
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showMoreDialog = false }) {
                    Text("Close", color = VoxRoyalBlue)
                }
            }
        )
    }

    // Settings Dialog
    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            containerColor = Color.White,
            title = {
                Column {
                    Text("Settings", style = MaterialTheme.typography.titleLarge, color = InkNavy)
                    Text(
                        viewModel.userEmail.ifBlank { viewModel.userDisplayName },
                        style = MaterialTheme.typography.bodySmall,
                        color = InkMuted
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SettingsToggleRow(
                        icon = Icons.Rounded.Translate,
                        title = "Hindi Voice Mode",
                        subtitle = if (settings.preferredLang == "hi-IN") "हिन्दी सक्रिय है" else "Currently English (India)",
                        checked = settings.preferredLang == "hi-IN",
                        onCheckedChange = { viewModel.toggleLanguage() }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.VolumeUp,
                        title = "Spoken AI Replies",
                        subtitle = "Read answers aloud via TTS",
                        checked = settings.ttsEnabled,
                        onCheckedChange = { viewModel.setTtsEnabled(it) }
                    )
                    SettingsToggleRow(
                        icon = Icons.Rounded.Lock,
                        title = "Biometric Unlock",
                        subtitle = "Allow Fingerprint / Retina Scan",
                        checked = settings.biometricEnabled,
                        onCheckedChange = { viewModel.setBiometricEnabled(it) }
                    )

                    HorizontalDivider(color = SoftGlassBorder)

                    Text(
                        "Photos Auto-Lock",
                        style = MaterialTheme.typography.labelLarge,
                        color = InkNavy
                    )
                    val timeouts = listOf(0 to "Now", 1 to "1m", 5 to "5m", 15 to "15m", 1440 to "Off")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        timeouts.forEach { (mins, label) ->
                            val selected = settings.lockTimeoutMinutes == mins
                            Surface(
                                onClick = { viewModel.setLockTimeoutMinutes(mins) },
                                shape = RoundedCornerShape(12.dp),
                                color = if (selected) VoxRoyalBlue else SoftGlassSurface,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (selected) Color.White else InkSlate,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 10.dp)
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = SoftGlassBorder)

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                showSettingsDialog = false
                                showPinSetupDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftGlassBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (settings.hasVaultPin) "Change PIN" else "Set PIN", color = VoxRoyalBlue)
                        }
                        OutlinedButton(
                            onClick = {
                                showSettingsDialog = false
                                showPatternSetupDialog = true
                            },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, SoftGlassBorder),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (settings.hasPattern) "Pattern" else "Set Pattern", color = VoxRoyalBlue)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            showSettingsDialog = false
                            onSignOut()
                        },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RoseError.copy(alpha = 0.4f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("sign_out_button")
                    ) {
                        Icon(Icons.Rounded.Logout, contentDescription = null, tint = RoseError, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sign Out", color = RoseError)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSettingsDialog = false }) {
                    Text("Done", color = VoxRoyalBlue, fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // Quick Create Folder Dialog
    if (showQuickFolderDialog) {
        var folderName by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQuickFolderDialog = false },
            containerColor = Color.White,
            title = { Text("Create Folder", color = InkNavy) },
            text = {
                OutlinedTextField(
                    value = folderName,
                    onValueChange = { folderName = it },
                    placeholder = { Text("e.g., College, Work, Ideas") },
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
                            showQuickFolderDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue)
                ) { Text("Create", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showQuickFolderDialog = false }) {
                    Text("Cancel", color = InkSlate)
                }
            }
        )
    }

    // Quick Create Note Dialog
    if (showQuickNoteDialog) {
        var rawNote by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showQuickNoteDialog = false },
            containerColor = Color.White,
            title = { Text("Smart AI Note", color = InkNavy) },
            text = {
                OutlinedTextField(
                    value = rawNote,
                    onValueChange = { rawNote = it },
                    placeholder = { Text("Type or paste your idea — VoxVault will organize it.") },
                    minLines = 3,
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
                        if (rawNote.isNotBlank()) {
                            viewModel.generateAndSaveNote(rawNote.trim())
                            viewModel.openNotes()
                            showQuickNoteDialog = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue)
                ) { Text("Save Note", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { showQuickNoteDialog = false }) {
                    Text("Cancel", color = InkSlate)
                }
            }
        )
    }

    // Setup PIN Dialog from Settings
    if (showPinSetupDialog) {
        var pinInput by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPinSetupDialog = false },
            containerColor = Color.White,
            text = {
                LightPinKeypad(
                    title = if (settings.hasVaultPin) "Update PIN" else "Create PIN",
                    subtitle = "Choose a 4–6 digit PIN to protect your private photos.",
                    pin = pinInput,
                    onDigit = { pinInput += it },
                    onBackspace = { if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1) },
                    onSubmit = {
                        viewModel.setupPin(pinInput) { ok ->
                            if (ok) showPinSetupDialog = false else pinInput = ""
                        }
                    },
                    submitLabel = "Save PIN"
                )
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPinSetupDialog = false }) {
                    Text("Cancel", color = InkSlate)
                }
            }
        )
    }

    // Setup Pattern Dialog from Settings
    if (showPatternSetupDialog) {
        AlertDialog(
            onDismissRequest = { showPatternSetupDialog = false },
            containerColor = Color.White,
            title = {
                Text(
                    if (settings.hasPattern) "Update Pattern" else "Set Lock Pattern",
                    color = InkNavy,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Connect at least 4 dots to save your unlock pattern.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSlate,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    InteractivePatternLockPad(
                        onPatternComplete = { seq ->
                            viewModel.setupPattern(seq) { ok ->
                                if (ok) showPatternSetupDialog = false
                            }
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPatternSetupDialog = false }) {
                    Text("Cancel", color = InkSlate)
                }
            }
        )
    }
}

@Composable
private fun ModeToggleChip(
    label: String,
    icon: @Composable (Color) -> Unit,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = if (selected) VoxBlueSoft.copy(alpha = 0.85f) else Color.Transparent,
        border = if (selected) BorderStroke(1.5.dp, VoxBlueBright) else null,
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 10.dp)
        ) {
            icon(if (selected) VoxRoyalBlue else InkSlate)
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                ),
                color = if (selected) VoxRoyalBlue else InkSlate
            )
        }
    }
}

@Composable
private fun HomeFeatureCard(
    iconRes: Int,
    iconPreview: androidx.compose.ui.graphics.painter.Painter?,
    iconContentDesc: String,
    title: String,
    subtitle: String,
    highlighted: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    PastelGlassCard(
        onClick = onClick,
        borderColor = if (highlighted) VoxBlueBright.copy(alpha = 0.45f) else PearlCardBorder,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AsyncImage(
                model = iconRes,
                contentDescription = iconContentDesc,
                placeholder = iconPreview,
                error = iconPreview,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(54.dp)
            )
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = InkNavy
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 13.5.sp),
                    color = InkSlate
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "Open $title",
                tint = InkNavy,
                modifier = Modifier.size(26.dp)
            )
        }
    }
}

@Composable
private fun QuickActionRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = SoftGlassSurface.copy(alpha = 0.65f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(VoxBlueSoft)
            ) {
                Icon(icon, contentDescription = null, tint = VoxRoyalBlue, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = InkNavy)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkSlate)
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = VoxRoyalBlue, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = InkNavy)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkSlate)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = VoxRoyalBlue
            )
        )
    }
}
