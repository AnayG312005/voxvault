package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RemoveRedEye
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Pattern
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.canUseBiometric
import com.example.core.findFragmentActivity
import com.example.core.showBiometricPrompt
import com.example.ui.components.InteractivePatternLockPad
import com.example.ui.components.LightPinKeypad
import com.example.ui.components.PastelCircleButton
import com.example.ui.components.PastelGlassCard
import com.example.ui.components.PastelWaveBackground
import com.example.ui.theme.InkNavy
import com.example.ui.theme.InkSlate
import com.example.ui.theme.PearlCardBorder
import com.example.ui.theme.PrivacyTeal
import com.example.ui.theme.RetinaPurple
import com.example.ui.theme.RetinaPurpleSoft
import com.example.ui.theme.VoxBlueSoft
import com.example.ui.theme.VoxRoyalBlue
import com.example.viewmodel.VoxVaultViewModel

@Composable
fun PhotosLockedScreen(
    viewModel: VoxVaultViewModel
) {
    BackHandler { viewModel.navigateToHome() }

    val context = LocalContext.current
    val settings by viewModel.securitySettings.collectAsStateWithLifecycle()
    val shieldPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_mock_lock_shield) else null

    var showPinDialog by remember { mutableStateOf(false) }
    var showPatternDialog by remember { mutableStateOf(false) }
    var pinInput by remember { mutableStateOf("") }

    val launchBiometric: (String, String) -> Unit = { title, subtitle ->
        val activity = context.findFragmentActivity()
        when {
            !settings.biometricEnabled -> {
                viewModel.showError("Biometric unlock is disabled in Settings.")
            }
            !canUseBiometric(context) -> {
                viewModel.showError("Biometric hardware isn't enrolled on this device. Please use PIN or Pattern.")
            }
            activity != null -> {
                showBiometricPrompt(
                    activity = activity,
                    title = title,
                    subtitle = subtitle,
                    negativeButtonText = "Use PIN",
                    onSuccess = { viewModel.onUnlockSuccess() },
                    onError = { msg -> viewModel.showError(msg) }
                )
            }
            else -> viewModel.showError("Unable to open biometric prompt.")
        }
    }

    PastelWaveBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top Bar: Back Button + Centered "Photos" + Photo Gallery Icon
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                PastelCircleButton(
                    onClick = { viewModel.navigateToHome() },
                    modifier = Modifier.testTag("locked_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back to Home",
                        tint = InkNavy,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Text(
                    text = "Photos",
                    style = MaterialTheme.typography.headlineLarge.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    color = InkNavy
                )

                PastelCircleButton(
                    onClick = { showPinDialog = true },
                    modifier = Modifier.testTag("locked_photos_icon_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PhotoLibrary,
                        contentDescription = "Unlock photos",
                        tint = InkNavy,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Glowing Blue Translucent Lock Shield Emblem
            AsyncImage(
                model = R.drawable.img_mock_lock_shield,
                contentDescription = "Private photos lock shield",
                placeholder = shieldPreview,
                error = shieldPreview,
                contentScale = ContentScale.Fit,
                modifier = Modifier.size(196.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = "This Folder is Locked",
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontSize = 24.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = InkNavy,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "Use your preferred method to unlock",
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.5.sp),
                color = InkSlate,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(24.dp))

            // 2×2 Unlock Method Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                UnlockMethodCard(
                    title = "Fingerprint",
                    subtitle = "Unlock with\nfingerprint",
                    icon = Icons.Rounded.Fingerprint,
                    iconTint = VoxRoyalBlue,
                    iconBg = Color.Transparent,
                    iconSize = 50.dp,
                    onClick = {
                        launchBiometric("Unlock Photos", "Touch the fingerprint sensor to access your private photos")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("unlock_method_fingerprint")
                )
                UnlockMethodCard(
                    title = "PIN",
                    subtitle = if (settings.hasVaultPin) "Enter your PIN" else "Set up a PIN",
                    icon = Icons.Rounded.Dialpad,
                    iconTint = VoxRoyalBlue,
                    iconBg = VoxBlueSoft,
                    iconSize = 28.dp,
                    onClick = {
                        pinInput = ""
                        showPinDialog = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("unlock_method_pin")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                UnlockMethodCard(
                    title = "Pattern",
                    subtitle = if (settings.hasPattern) "Draw your pattern" else "Set your pattern",
                    icon = Icons.Rounded.Pattern,
                    iconTint = VoxRoyalBlue,
                    iconBg = Color.Transparent,
                    iconSize = 46.dp,
                    onClick = { showPatternDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("unlock_method_pattern")
                )
                UnlockMethodCard(
                    title = "Retina Scan",
                    subtitle = "Scan your eyes",
                    icon = Icons.Outlined.RemoveRedEye,
                    iconTint = RetinaPurple,
                    iconBg = RetinaPurpleSoft,
                    iconSize = 30.dp,
                    onClick = {
                        launchBiometric("Retina / Biometric Scan", "Use your device biometric sensor to unlock your private photos")
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("unlock_method_retina")
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Bottom Privacy Guarantee Pill
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.White.copy(alpha = 0.72f),
                border = BorderStroke(1.5.dp, PearlCardBorder),
                shadowElevation = 3.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = "Protected privacy badge",
                        tint = PrivacyTeal,
                        modifier = Modifier.size(30.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "Your photos are safe & private",
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = InkNavy
                        )
                        Text(
                            text = "Only you can access them \uD83D\uDC99",
                            style = MaterialTheme.typography.bodySmall.copy(fontSize = 12.5.sp),
                            color = InkSlate
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
        }
    }

    // PIN Setup / Verify Dialog
    if (showPinDialog) {
        val isSetup = !settings.hasVaultPin
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            containerColor = Color.White,
            text = {
                LightPinKeypad(
                    title = if (isSetup) "Create Photos PIN" else "Enter Photos PIN",
                    subtitle = if (isSetup) "Set a 4–6 digit PIN to lock and unlock your private photos." else "Enter your PIN to open your private photos.",
                    pin = pinInput,
                    onDigit = { pinInput += it },
                    onBackspace = { if (pinInput.isNotEmpty()) pinInput = pinInput.dropLast(1) },
                    onSubmit = {
                        if (isSetup) {
                            viewModel.setupPin(pinInput) { ok ->
                                if (ok) showPinDialog = false else pinInput = ""
                            }
                        } else {
                            viewModel.verifyPin(pinInput) { ok ->
                                if (ok) showPinDialog = false else pinInput = ""
                            }
                        }
                    },
                    submitLabel = if (isSetup) "Save & Unlock" else "Unlock"
                )
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPinDialog = false }) {
                    Text("Cancel", color = InkSlate)
                }
            }
        )
    }

    // Pattern Setup / Verify Dialog
    if (showPatternDialog) {
        val isSetup = !settings.hasPattern
        AlertDialog(
            onDismissRequest = { showPatternDialog = false },
            containerColor = Color.White,
            title = {
                Text(
                    text = if (isSetup) "Create Lock Pattern" else "Draw Your Pattern",
                    style = MaterialTheme.typography.titleLarge,
                    color = InkNavy,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            text = {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isSetup) "Connect at least 4 dots to protect your photos." else "Trace your saved pattern to unlock.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSlate,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    InteractivePatternLockPad(
                        onPatternComplete = { seq ->
                            if (isSetup) {
                                viewModel.setupPattern(seq) { ok ->
                                    if (ok) showPatternDialog = false
                                }
                            } else {
                                viewModel.verifyPattern(seq) { ok ->
                                    if (ok) showPatternDialog = false
                                }
                            }
                        }
                    )
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showPatternDialog = false }) {
                    Text("Cancel", color = InkSlate)
                }
            }
        )
    }
}

@Composable
private fun UnlockMethodCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    iconSize: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    PastelGlassCard(
        onClick = onClick,
        modifier = modifier.height(158.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(iconBg)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = iconTint,
                    modifier = Modifier.size(iconSize)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                ),
                color = InkNavy,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall.copy(
                    fontSize = 12.5.sp,
                    lineHeight = 16.sp
                ),
                color = InkSlate,
                textAlign = TextAlign.Center
            )
        }
    }
}
