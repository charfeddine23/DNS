package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.components.EditorialPrismBackdrop
import com.example.ui.components.LiquidGlassBackdropMode
import com.example.ui.components.LiquidGlassOpticsConfig
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.OpticalGridBackdrop
import com.example.ui.components.OpticsDockedControlPanel
import com.example.ui.components.SilkyAuroraBackdrop
import com.example.ui.components.liquidGlassBackdrop
import com.example.ui.components.rememberLiquidGlassBackdropState
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Redesigned Liquid Glass Studio:
 * - Minimal top bar with API capability pill & 3-way backdrop mode switcher
 * - Unobstructed spatial optical stage holding a single draggable LiquidGlassSurface lens
 * - Non-blocking docked studio console so all 10 AGSL & surface sliders update the lens live
 */
@Composable
fun LiquidGlassLabScreen(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var optics by remember { mutableStateOf(LiquidGlassOpticsConfig()) }
    var backdropMode by remember { mutableStateOf(LiquidGlassBackdropMode.GRID) }
    var showControlsDeck by remember { mutableStateOf(true) }

    val lensOffset = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var lensSize by remember { mutableStateOf(IntSize.Zero) }

    val backdropState = rememberLiquidGlassBackdropState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current

    val apiBadgeText = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ->
            stringResource(R.string.liquid_glass_badge_agsl)
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            stringResource(R.string.liquid_glass_badge_blur)
        else ->
            stringResource(R.string.liquid_glass_badge_fallback)
    }

    LaunchedEffect(backdropMode) {
        backdropState.notifyBackdropMoved()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050811))
            .testTag("liquid_glass_lab_root")
    ) {
        // 1. Minimal Studio Header Bar
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFF0A0F1B).copy(alpha = 0.96f))
                .statusBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("liquid_glass_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.liquid_glass_back_desc),
                            tint = Color.White
                        )
                    }
                } else {
                    Spacer(modifier = Modifier.width(6.dp))
                }

                Text(
                    text = stringResource(R.string.liquid_glass_studio_title),
                    color = Color.White,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )

                Spacer(modifier = Modifier.width(8.dp))

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(optics.accentColor.copy(alpha = 0.16f))
                        .border(
                            width = 1.dp,
                            color = optics.accentColor.copy(alpha = 0.48f),
                            shape = RoundedCornerShape(50)
                        )
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = apiBadgeText,
                        color = optics.accentColor,
                        fontSize = 10.5.sp,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                }
            }

            // Clean 3-way Backdrop Mode Switcher (Grid / Prism / Aurora)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White.copy(alpha = 0.06f))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LiquidGlassBackdropMode.entries.forEach { mode ->
                    val selected = backdropMode == mode
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(
                                if (selected) optics.accentColor.copy(alpha = 0.22f)
                                else Color.Transparent
                            )
                            .border(
                                width = if (selected) 1.dp else 0.dp,
                                color = if (selected) optics.accentColor.copy(alpha = 0.55f) else Color.Transparent,
                                shape = RoundedCornerShape(11.dp)
                            )
                            .clickable { backdropMode = mode }
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = stringResource(mode.labelRes),
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
        }

        // 2. Unobstructed Spatial Optical Stage
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .clipToBounds()
        ) {
            val stageWidthPx = with(density) { maxWidth.toPx() }
            val stageHeightPx = with(density) { maxHeight.toPx() }
            val safeMarginPx = with(density) { 12.dp.toPx() }
            val maxDragX = ((stageWidthPx - lensSize.width) * 0.5f - safeMarginPx).coerceAtLeast(0f)
            val maxDragY = ((stageHeightPx - lensSize.height) * 0.5f - safeMarginPx).coerceAtLeast(0f)

            // Re-clamp lens inside bounds if user opens/closes bottom dock or rotates screen
            LaunchedEffect(maxDragX, maxDragY) {
                val clamped = Offset(
                    x = lensOffset.value.x.coerceIn(-maxDragX, maxDragX),
                    y = lensOffset.value.y.coerceIn(-maxDragY, maxDragY)
                )
                if (clamped != lensOffset.value) {
                    lensOffset.snapTo(clamped)
                    backdropState.notifyBackdropMoved()
                }
            }

            // Recorded GPU backdrop layer
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdrop(backdropState)
            ) {
                when (backdropMode) {
                    LiquidGlassBackdropMode.GRID -> OpticalGridBackdrop()
                    LiquidGlassBackdropMode.PRISM -> EditorialPrismBackdrop(backdropState = backdropState)
                    LiquidGlassBackdropMode.AURORA -> SilkyAuroraBackdrop(backdropState = backdropState)
                }
            }

            // Single Floating Hero Optical Lens
            LiquidGlassSurface(
                optics = optics,
                backdropState = backdropState,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 24.dp)
                    .widthIn(max = 340.dp)
                    .fillMaxWidth()
                    .onSizeChanged { lensSize = it }
                    .offset {
                        IntOffset(
                            lensOffset.value.x.roundToInt(),
                            lensOffset.value.y.roundToInt()
                        )
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                scope.launch {
                                    lensOffset.animateTo(
                                        targetValue = Offset.Zero,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                    backdropState.notifyBackdropMoved()
                                }
                            }
                        )
                    }
                    .pointerInput(maxDragX, maxDragY) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            val next = Offset(
                                x = (lensOffset.value.x + dragAmount.x).coerceIn(-maxDragX, maxDragX),
                                y = (lensOffset.value.y + dragAmount.y).coerceIn(-maxDragY, maxDragY)
                            )
                            scope.launch { lensOffset.snapTo(next) }
                            backdropState.notifyBackdropMoved()
                        }
                    }
                    .testTag("hero_liquid_glass_card")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.liquid_glass_lens_eyebrow),
                            color = optics.accentColor,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                            fontFamily = FontFamily.Monospace
                        )

                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(Color.Black.copy(alpha = 0.28f))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(50)
                                )
                                .padding(horizontal = 9.dp, vertical = 3.dp)
                        ) {
                            val zoomFormatted = ((optics.lensMagnification * 100f).roundToInt() / 100f)
                            val falloffPct = (optics.edgeFalloff * 100).roundToInt()
                            Text(
                                text = "${zoomFormatted}x • ${falloffPct}%",
                                color = Color.White.copy(alpha = 0.92f),
                                fontSize = 10.5.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Open optical window in the middle of the lens so curved refraction is easy to read
                    Spacer(modifier = Modifier.height(24.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = stringResource(R.string.liquid_glass_lens_title),
                            color = Color.White,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.liquid_glass_lens_hint),
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 12.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        LensTelemetryPill(
                            label = "R ${(optics.agslRefraction * 100).roundToInt()}%",
                            accentColor = optics.accentColor
                        )
                        LensTelemetryPill(
                            label = "RGB ${(optics.chromaticDispersion * 100).roundToInt()}%",
                            accentColor = optics.accentColor
                        )
                    }
                }
            }

            // Contextual Recenter button (only visible when lens was dragged off center)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
            ) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = lensOffset.value.getDistance() > 8f,
                    enter = fadeIn() + scaleIn(initialScale = 0.9f),
                    exit = fadeOut() + scaleOut(targetScale = 0.9f)
                ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xFF0A0F1B).copy(alpha = 0.86f))
                        .border(
                            width = 1.dp,
                            color = optics.accentColor.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(50)
                        )
                        .clickable {
                            scope.launch {
                                lensOffset.animateTo(
                                    targetValue = Offset.Zero,
                                    animationSpec = spring(
                                        dampingRatio = Spring.DampingRatioMediumBouncy,
                                        stiffness = Spring.StiffnessMediumLow
                                    )
                                )
                                backdropState.notifyBackdropMoved()
                            }
                        }
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = null,
                        tint = optics.accentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.liquid_glass_recenter),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                }
            }
        }

        // 3. Live Docked Studio Console (non-blocking bottom controls)
        OpticsDockedControlPanel(
            optics = optics,
            isExpanded = showControlsDeck,
            onToggleExpanded = { showControlsDeck = !showControlsDeck },
            onOpticsChange = { optics = it },
            onReset = { optics = LiquidGlassOpticsConfig() }
        )
    }
}

@Composable
private fun LensTelemetryPill(
    label: String,
    accentColor: Color
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(
                width = 0.8.dp,
                color = accentColor.copy(alpha = 0.35f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.88f),
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050811)
@Composable
private fun LiquidGlassLabScreenPreview() {
    LiquidGlassLabScreen()
}
