package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.model.MediaItem
import com.example.model.UiState
import com.example.ui.components.PastelCircleButton
import com.example.ui.components.PastelGlassCard
import com.example.ui.components.PastelWaveBackground
import com.example.ui.theme.InkMuted
import com.example.ui.theme.InkNavy
import com.example.ui.theme.InkSlate
import com.example.ui.theme.PrivacyTeal
import com.example.ui.theme.RoseError
import com.example.ui.theme.SoftGlassBorder
import com.example.ui.theme.SoftGlassSurface
import com.example.ui.theme.VoxBlueBright
import com.example.ui.theme.VoxBlueSoft
import com.example.ui.theme.VoxRoyalBlue
import com.example.viewmodel.VoxVaultViewModel
import java.io.File

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GalleryModeScreen(
    viewModel: VoxVaultViewModel
) {
    BackHandler { viewModel.navigateToHome() }

    val context = LocalContext.current
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.photosSearchQuery.collectAsStateWithLifecycle()
    val isAiBusy by viewModel.isAiBusy.collectAsStateWithLifecycle()

    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    var previewItem by remember { mutableStateOf<MediaItem?>(null) }

    // Zero-permission Photo Picker (Play Policy compliant)
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) pendingUri = uri }

    // Zero-permission SAF document picker for PDFs / files
    val docPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) pendingUri = uri }

    val itemsList = (mediaState as? UiState.Success)?.data.orEmpty()
    val filteredItems = remember(itemsList, searchQuery) {
        if (searchQuery.isBlank()) itemsList
        else itemsList.filter { item ->
            item.fileName.contains(searchQuery, ignoreCase = true) ||
                item.albumName.contains(searchQuery, ignoreCase = true) ||
                item.description.contains(searchQuery, ignoreCase = true) ||
                item.ocrText.contains(searchQuery, ignoreCase = true) ||
                item.tags.any { it.contains(searchQuery, ignoreCase = true) }
        }
    }

    val photosPreview = if (LocalInspectionMode.current) painterResource(R.drawable.img_mock_photos_icon) else null

    PastelWaveBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PastelCircleButton(
                    onClick = { viewModel.navigateToHome() },
                    modifier = Modifier.testTag("photos_back_button")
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
                    model = R.drawable.img_mock_photos_icon,
                    contentDescription = null,
                    placeholder = photosPreview,
                    error = photosPreview,
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Your Photos",
                        style = MaterialTheme.typography.headlineLarge.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                        color = InkNavy
                    )
                    Text(
                        text = "Unlocked • ${itemsList.size} private items",
                        style = MaterialTheme.typography.bodySmall,
                        color = PrivacyTeal
                    )
                }
                PastelCircleButton(
                    onClick = { viewModel.lockPhotosNow() },
                    modifier = Modifier.testTag("lock_photos_now_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Lock photos folder",
                        tint = VoxRoyalBlue,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            // Search bar (OCR + AI descriptions + tags)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { viewModel.updatePhotosSearch(it) },
                placeholder = { Text("Search photos, albums, or OCR text…", color = InkMuted) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = VoxRoyalBlue) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updatePhotosSearch("") }) {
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
                    .testTag("photos_search_input")
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Add Photo / Document Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    enabled = !isAiBusy,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_photo_button")
                ) {
                    Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null, tint = Color.White, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add Photo", color = Color.White, style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = {
                        docPickerLauncher.launch(arrayOf("application/pdf", "image/*", "text/plain"))
                    },
                    enabled = !isAiBusy,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.5.dp, Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("add_document_button")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = null, tint = VoxRoyalBlue, modifier = Modifier.size(19.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add File", color = VoxRoyalBlue, style = MaterialTheme.typography.labelLarge)
                }
            }

            if (isAiBusy) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp)
                ) {
                    CircularProgressIndicator(color = VoxRoyalBlue, strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Saving & indexing privately…", style = MaterialTheme.typography.bodySmall, color = VoxRoyalBlue)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            when (val state = mediaState) {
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
                    if (filteredItems.isEmpty()) {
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
                                        model = R.drawable.img_mock_photos_icon,
                                        contentDescription = null,
                                        placeholder = photosPreview,
                                        error = photosPreview,
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Text("No private photos yet", style = MaterialTheme.typography.titleLarge, color = InkNavy)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        "Photos are only saved when you pick and approve them. Everything stays locked behind your security method.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = InkSlate
                                    )
                                }
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 150.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            items(filteredItems, key = { it.id }) { item ->
                                PastelGlassCard(
                                    onClick = { previewItem = item },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(8.dp)) {
                                        Box(
                                            contentAlignment = Alignment.Center,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .aspectRatio(1.1f)
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(SoftGlassSurface)
                                        ) {
                                            if (item.mimeType.startsWith("image/") && item.localUri.isNotBlank()) {
                                                AsyncImage(
                                                    model = File(item.localUri),
                                                    contentDescription = item.fileName,
                                                    contentScale = ContentScale.Crop,
                                                    modifier = Modifier.fillMaxSize()
                                                )
                                            } else {
                                                Icon(
                                                    imageVector = Icons.Rounded.Description,
                                                    contentDescription = item.fileName,
                                                    tint = VoxRoyalBlue,
                                                    modifier = Modifier.size(40.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = item.fileName.ifBlank { "Private Item" },
                                            style = MaterialTheme.typography.labelLarge,
                                            color = InkNavy,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = item.albumName.ifBlank { "Private" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = InkSlate,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Explicit Consent Dialog before saving any photo/file
    val uriToSave = pendingUri
    if (uriToSave != null) {
        var album by remember(uriToSave) { mutableStateOf("Private") }
        var desc by remember(uriToSave) { mutableStateOf("") }
        var runAiOcr by remember(uriToSave) { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { pendingUri = null },
            containerColor = Color.White,
            title = { Text("Save to Private Photos?", color = InkNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "VoxVault only saves files with your permission.",
                        style = MaterialTheme.typography.bodySmall,
                        color = InkSlate
                    )
                    OutlinedTextField(
                        value = album,
                        onValueChange = { album = it },
                        label = { Text("Album") },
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
                    OutlinedTextField(
                        value = desc,
                        onValueChange = { desc = it },
                        label = { Text("Description (optional)") },
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = VoxRoyalBlue,
                            unfocusedBorderColor = SoftGlassBorder,
                            focusedTextColor = InkNavy,
                            unfocusedTextColor = InkNavy
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AI OCR & Tagging", style = MaterialTheme.typography.labelLarge, color = InkNavy)
                            Text("Makes screenshots searchable", style = MaterialTheme.typography.labelSmall, color = InkSlate)
                        }
                        Switch(
                            checked = runAiOcr,
                            onCheckedChange = { runAiOcr = it },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = VoxRoyalBlue)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.importPhotoWithConsent(context, uriToSave, album, desc, runAiOcr)
                        pendingUri = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = VoxRoyalBlue)
                ) { Text("Save Privately", color = Color.White) }
            },
            dismissButton = {
                TextButton(onClick = { pendingUri = null }) { Text("Cancel", color = InkSlate) }
            }
        )
    }

    // Preview Dialog
    val activePreview = previewItem
    if (activePreview != null) {
        AlertDialog(
            onDismissRequest = { previewItem = null },
            containerColor = Color.White,
            title = { Text(activePreview.fileName.ifBlank { "Private Item" }, color = InkNavy) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (activePreview.mimeType.startsWith("image/") && activePreview.localUri.isNotBlank()) {
                        AsyncImage(
                            model = File(activePreview.localUri),
                            contentDescription = activePreview.fileName,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(SoftGlassSurface)
                        )
                    }
                    if (activePreview.description.isNotBlank()) {
                        Text(activePreview.description, style = MaterialTheme.typography.bodySmall, color = InkNavy)
                    }
                    if (activePreview.ocrText.isNotBlank()) {
                        Text("Detected text: ${activePreview.ocrText}", style = MaterialTheme.typography.labelSmall, color = InkSlate)
                    }
                    if (activePreview.tags.isNotEmpty()) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            activePreview.tags.forEach { tag ->
                                Surface(shape = RoundedCornerShape(10.dp), color = VoxBlueSoft) {
                                    Text(tag, style = MaterialTheme.typography.labelSmall, color = VoxRoyalBlue, modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewItem = null }) { Text("Close", color = VoxRoyalBlue) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        viewModel.deletePhoto(activePreview)
                        previewItem = null
                    }
                ) {
                    Icon(Icons.Rounded.DeleteOutline, contentDescription = null, tint = RoseError, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Delete", color = RoseError)
                }
            }
        )
    }
}
