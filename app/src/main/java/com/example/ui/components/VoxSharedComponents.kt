package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.InkNavy
import com.example.ui.theme.InkSlate
import com.example.ui.theme.PearlCard
import com.example.ui.theme.PearlCardBorder
import com.example.ui.theme.RoseError
import com.example.ui.theme.RoseErrorSoft
import com.example.ui.theme.SkyCanvasBottom
import com.example.ui.theme.SkyCanvasMid
import com.example.ui.theme.SkyCanvasTop
import com.example.ui.theme.SoftGlassBorder
import com.example.ui.theme.SoftGlassSurface
import com.example.ui.theme.VoxBlueBright
import com.example.ui.theme.VoxBlueDeep
import com.example.ui.theme.VoxBlueSoft
import com.example.ui.theme.VoxRoyalBlue
import com.example.ui.theme.VoxSkyGlow
import kotlin.math.hypot

/** Full-screen luminous pastel sky-blue wavy background matching the uploaded mockup. */
@Composable
fun PastelWaveBackground(content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(SkyCanvasTop, SkyCanvasMid, SkyCanvasBottom)
                )
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Soft silky translucent sky-blue wave behind hero
            val wave1 = Path().apply {
                moveTo(0f, size.height * 0.24f)
                cubicTo(
                    size.width * 0.25f, size.height * 0.16f,
                    size.width * 0.58f, size.height * 0.36f,
                    size.width, size.height * 0.20f
                )
                lineTo(size.width, size.height * 0.42f)
                cubicTo(
                    size.width * 0.65f, size.height * 0.49f,
                    size.width * 0.3f, size.height * 0.35f,
                    0f, size.height * 0.46f
                )
                close()
            }
            drawPath(
                path = wave1,
                brush = Brush.linearGradient(
                    colors = listOf(
                        VoxSkyGlow.copy(alpha = 0.32f),
                        Color(0xFFC4DCFF).copy(alpha = 0.22f)
                    )
                )
            )

            // Soft bottom-right ambient glow
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(VoxSkyGlow.copy(alpha = 0.28f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.26f),
                    radius = size.width * 0.55f
                ),
                center = Offset(size.width * 0.88f, size.height * 0.26f),
                radius = size.width * 0.55f
            )
        }
        content()
    }
}

/** Signature curved pearl-white bottom navigation dock with raised royal-blue "Tap to Speak" mic button. */
@Composable
fun CurvedVoiceBottomDock(
    isListening: Boolean,
    isProcessing: Boolean,
    rmsLevel: Float,
    homeSelected: Boolean,
    onHomeClick: () -> Unit,
    onMicClick: () -> Unit,
    onMoreClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "mic_halo")
    val haloScale by infinite.animateFloat(
        initialValue = 1f,
        targetValue = if (isListening) 1.24f else 1.1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (isListening) 650 else 1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "halo_scale"
    )
    val effectiveScale = if (isListening) haloScale + (rmsLevel * 0.2f) else haloScale

    Box(
        modifier = modifier
            .fillMaxWidth()
            .windowInsetsPadding(WindowInsets.navigationBars)
            .height(106.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        // Sculpted curved pearl dock background
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .align(Alignment.BottomCenter)
        ) {
            val w = size.width
            val h = size.height
            val dockPath = Path().apply {
                moveTo(0f, h * 0.35f)
                cubicTo(w * 0.14f, -h * 0.18f, w * 0.28f, h * 0.08f, w * 0.38f, h * 0.38f)
                cubicTo(w * 0.44f, h * 0.56f, w * 0.56f, h * 0.56f, w * 0.62f, h * 0.38f)
                cubicTo(w * 0.72f, h * 0.08f, w * 0.86f, -h * 0.18f, w, h * 0.35f)
                lineTo(w, h)
                lineTo(0f, h)
                close()
            }
            drawPath(
                path = dockPath,
                brush = Brush.verticalGradient(
                    colors = listOf(Color.White.copy(alpha = 0.94f), Color(0xFFEAF2FF).copy(alpha = 0.98f))
                )
            )
            drawPath(
                path = dockPath,
                color = Color.White,
                style = Stroke(width = 3f)
            )
        }

        // Left: Home button
        Surface(
            onClick = onHomeClick,
            color = Color.Transparent,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 26.dp, bottom = 8.dp)
                .testTag("dock_home_button")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Home,
                    contentDescription = "Home",
                    tint = if (homeSelected) VoxRoyalBlue else InkSlate,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = "Home",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 12.sp,
                        fontWeight = if (homeSelected) FontWeight.Bold else FontWeight.Medium
                    ),
                    color = if (homeSelected) VoxRoyalBlue else InkSlate
                )
            }
        }

        // Right: More button
        Surface(
            onClick = onMoreClick,
            color = Color.Transparent,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 26.dp, bottom = 8.dp)
                .testTag("dock_more_button")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.GridView,
                    contentDescription = "More options",
                    tint = InkSlate,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = "More",
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                    color = InkSlate
                )
            }
        }

        // Center: Raised glowing blue Mic button + "Tap to Speak"
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(82.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(78.dp)
                        .scale(effectiveScale)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    VoxBlueBright.copy(alpha = if (isListening) 0.45f else 0.28f),
                                    Color.Transparent
                                )
                            )
                        )
                )
                Surface(
                    onClick = onMicClick,
                    shape = CircleShape,
                    color = Color.Transparent,
                    border = BorderStroke(3.dp, Color.White.copy(alpha = 0.9f)),
                    modifier = Modifier
                        .size(66.dp)
                        .shadow(14.dp, CircleShape, ambientColor = VoxRoyalBlue, spotColor = VoxRoyalBlue)
                        .testTag("central_mic_button")
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.background(
                            Brush.verticalGradient(
                                colors = if (isListening) {
                                    listOf(Color(0xFF0EA5E9), VoxBlueDeep)
                                } else {
                                    listOf(VoxBlueBright, VoxBlueDeep)
                                }
                            )
                        )
                    ) {
                        when {
                            isProcessing -> CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(26.dp)
                            )
                            isListening -> Icon(
                                imageVector = Icons.Rounded.Stop,
                                contentDescription = "Stop listening",
                                tint = Color.White,
                                modifier = Modifier.size(30.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "Tap to speak",
                                tint = Color.White,
                                modifier = Modifier.size(32.dp)
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(1.dp))
            Text(
                text = if (isListening) "Listening…" else "Tap to Speak",
                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium),
                color = if (isListening) VoxRoyalBlue else InkNavy
            )
        }
    }
}

@Composable
fun PastelCircleButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.85f),
        border = BorderStroke(1.5.dp, Color.White),
        shadowElevation = 4.dp,
        modifier = modifier.size(48.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}

@Composable
fun PastelGlassCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    backgroundColor: Color = PearlCard,
    borderColor: Color = PearlCardBorder,
    content: @Composable () -> Unit
) {
    val shape = RoundedCornerShape(24.dp)
    if (onClick != null) {
        Surface(
            onClick = onClick,
            shape = shape,
            color = backgroundColor,
            border = BorderStroke(1.5.dp, borderColor),
            shadowElevation = 4.dp,
            modifier = modifier
        ) {
            content()
        }
    } else {
        Surface(
            shape = shape,
            color = backgroundColor,
            border = BorderStroke(1.5.dp, borderColor),
            shadowElevation = 4.dp,
            modifier = modifier
        ) {
            content()
        }
    }
}

@Composable
fun PastelStatusBanner(
    statusMessage: String?,
    errorMessage: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val msg = errorMessage ?: statusMessage ?: return
    val isError = errorMessage != null
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isError) RoseErrorSoft else Color.White.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, if (isError) RoseError.copy(alpha = 0.4f) else VoxBlueSoft),
        shadowElevation = 4.dp,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
        ) {
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                color = if (isError) RoseError else VoxRoyalBlue,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss",
                    tint = if (isError) RoseError else VoxRoyalBlue,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/** Clean frosted-white PIN keypad styled for the pastel blue VoxVault theme. */
@Composable
fun LightPinKeypad(
    title: String,
    subtitle: String,
    pin: String,
    onDigit: (String) -> Unit,
    onBackspace: () -> Unit,
    onSubmit: () -> Unit,
    submitLabel: String = "Unlock"
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = InkNavy)
        Spacer(modifier = Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkSlate, textAlign = TextAlign.Center)

        Spacer(modifier = Modifier.height(18.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val dots = maxOf(4, pin.length.coerceAtMost(6))
            repeat(dots) { idx ->
                val filled = idx < pin.length
                Box(
                    modifier = Modifier
                        .size(15.dp)
                        .clip(CircleShape)
                        .background(if (filled) VoxRoyalBlue else VoxBlueSoft)
                        .border(1.dp, if (filled) VoxRoyalBlue else SoftGlassBorder, CircleShape)
                )
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    row.forEach { d ->
                        LightKeyButton(d) { if (pin.length < 6) onDigit(d) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(modifier = Modifier.size(62.dp))
                LightKeyButton("0") { if (pin.length < 6) onDigit("0") }
                Surface(
                    onClick = onBackspace,
                    shape = CircleShape,
                    color = SoftGlassSurface,
                    modifier = Modifier.size(62.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Backspace,
                            contentDescription = "Backspace",
                            tint = InkSlate,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Surface(
            onClick = { if (pin.length >= 4) onSubmit() },
            shape = RoundedCornerShape(16.dp),
            color = if (pin.length >= 4) VoxRoyalBlue else SoftGlassSurface,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = submitLabel,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = if (pin.length >= 4) Color.White else InkSlate
                )
            }
        }
    }
}

@Composable
private fun LightKeyButton(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White,
        border = BorderStroke(1.dp, SoftGlassBorder),
        shadowElevation = 2.dp,
        modifier = Modifier.size(62.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.headlineMedium, color = InkNavy)
        }
    }
}

/** Interactive 3×3 Pattern Lock Pad supporting touch-drag node connection. */
@Composable
fun InteractivePatternLockPad(
    onPatternComplete: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedNodes = remember { mutableStateListOf<Int>() }
    var dragPos by remember { mutableStateOf<Offset?>(null) }

    Box(
        modifier = modifier
            .size(248.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White.copy(alpha = 0.8f))
            .border(1.5.dp, SoftGlassBorder, RoundedCornerShape(24.dp))
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { start ->
                        selectedNodes.clear()
                        dragPos = start
                        val hit = findHitNode(start, size.width.toFloat(), size.height.toFloat())
                        if (hit != null) selectedNodes.add(hit)
                    },
                    onDrag = { change, _ ->
                        dragPos = change.position
                        val hit = findHitNode(change.position, size.width.toFloat(), size.height.toFloat())
                        if (hit != null && hit !in selectedNodes) {
                            selectedNodes.add(hit)
                        }
                    },
                    onDragEnd = {
                        dragPos = null
                        if (selectedNodes.isNotEmpty()) {
                            onPatternComplete(selectedNodes.joinToString("-"))
                        }
                        selectedNodes.clear()
                    },
                    onDragCancel = {
                        dragPos = null
                        selectedNodes.clear()
                    }
                )
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centers = (0 until 9).map { idx ->
                val row = idx / 3
                val col = idx % 3
                Offset(
                    x = size.width * (0.2f + col * 0.3f),
                    y = size.height * (0.2f + row * 0.3f)
                )
            }

            // Lines between selected nodes
            for (i in 0 until selectedNodes.size - 1) {
                drawLine(
                    color = VoxRoyalBlue,
                    start = centers[selectedNodes[i]],
                    end = centers[selectedNodes[i + 1]],
                    strokeWidth = 10f,
                    cap = StrokeCap.Round
                )
            }
            val lastNode = selectedNodes.lastOrNull()
            val curDrag = dragPos
            if (lastNode != null && curDrag != null) {
                drawLine(
                    color = VoxBlueBright.copy(alpha = 0.5f),
                    start = centers[lastNode],
                    end = curDrag,
                    strokeWidth = 8f,
                    cap = StrokeCap.Round
                )
            }

            // 9 nodes
            centers.forEachIndexed { idx, center ->
                val active = idx in selectedNodes
                if (active) {
                    drawCircle(
                        color = VoxBlueSoft,
                        radius = 30f,
                        center = center
                    )
                }
                drawCircle(
                    color = if (active) VoxRoyalBlue else Color(0xFF93B4E8),
                    radius = if (active) 14f else 11f,
                    center = center
                )
            }
        }
    }
}

private fun findHitNode(point: Offset, width: Float, height: Float): Int? {
    val hitRadius = width * 0.12f
    for (idx in 0 until 9) {
        val row = idx / 3
        val col = idx % 3
        val cx = width * (0.2f + col * 0.3f)
        val cy = height * (0.2f + row * 0.3f)
        if (hypot(point.x - cx, point.y - cy) <= hitRadius) {
            return idx
        }
    }
    return null
}
