package com.example.ui.screens

import android.os.Build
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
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
 * Viewport-bounded Liquid Glass Studio:
 * - Strictly constrained inside the phone's safe viewport (no overflow on compact or RTL screens)
 * - Unobstructed spatial optical stage holding a single draggable LiquidGlassSurface lens
 * - Non-blocking docked studio console with an "Enable Glass Mode" toggle & 10 live AGSL sliders
 */
@Composable
fun LiquidGlassLabScreen(
    onBack: (() -> Unit)? = null,
    optics: LiquidGlassOpticsConfig? = null,
    onOpticsChange: ((LiquidGlassOpticsConfig) -> Unit)? = null,
    isGlassModeEnabled: Boolean = false,
    onToggleGlassMode: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var localOptics by remember { mutableStateOf(optics ?: LiquidGlassOpticsConfig()) }
    val activeOptics = optics ?: localOptics
    val updateOptics: (LiquidGlassOpticsConfig) -> Unit = { updated ->
        localOptics = updated
        onOpticsChange?.invoke(updated)
    }

    var backdropMode by remember { mutableStateOf(LiquidGlassBackdropMode.GRID) }
    var showControlsDeck by remember { mutableStateOf(false) }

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

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050811))
            .clipToBounds()
            .testTag("liquid_glass_lab_root")
    ) {
        val screenHeight = maxHeight
        val screenWidth = maxWidth
        val adaptiveControlsHeight = (screenHeight * 0.24f).coerceIn(120.dp, 200.dp)
        val topSafeInsets = WindowInsets.statusBars.union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = screenWidth)
                .clipToBounds()
        ) {
            // 1. Compact Studio Header Bar (bounded cleanly below status bar / cutout)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0A0F1B).copy(alpha = 0.96f))
                    .windowInsetsPadding(topSafeInsets)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 4.dp),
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
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(activeOptics.accentColor.copy(alpha = 0.16f))
                            .border(
                                width = 1.dp,
                                color = activeOptics.accentColor.copy(alpha = 0.48f),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 9.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = apiBadgeText,
                            color = activeOptics.accentColor,
                            fontSize = 10.sp,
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
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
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
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) activeOptics.accentColor.copy(alpha = 0.22f)
                                    else Color.Transparent
                                )
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) activeOptics.accentColor.copy(alpha = 0.55f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { backdropMode = mode }
                                .padding(horizontal = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(mode.labelRes),
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                                fontSize = 11.5.sp,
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
                val safeMarginPx = with(density) { 10.dp.toPx() }
                val maxDragX = ((stageWidthPx - lensSize.width) * 0.5f - safeMarginPx).coerceAtLeast(0f)
                val maxDragY = ((stageHeightPx - lensSize.height) * 0.5f - safeMarginPx).coerceAtLeast(0f)
                val compactStage = maxHeight < 250.dp
                val maxLensWidth = (maxWidth - 32.dp).coerceIn(180.dp, 328.dp)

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

                // Single Floating Hero Optical Lens (strictly sized inside stage bounds)
                LiquidGlassSurface(
                    optics = activeOptics,
                    backdropState = backdropState,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .widthIn(max = maxLensWidth)
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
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
                            .padding(
                                horizontal = if (compactStage) 16.dp else 20.dp,
                                vertical = if (compactStage) 12.dp else 16.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (compactStage) 6.dp else 10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.liquid_glass_lens_eyebrow),
                                color = activeOptics.accentColor,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp,
                                fontFamily = FontFamily.Monospace,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.Black.copy(alpha = 0.28f))
                                    .border(
                                        width = 1.dp,
                                        color = Color.White.copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(50)
                                    )
                                    .padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                val zoomFormatted = ((activeOptics.lensMagnification * 100f).roundToInt() / 100f)
                                val falloffPct = (activeOptics.edgeFalloff * 100).roundToInt()
                                Text(
                                    text = "${zoomFormatted}x • ${falloffPct}%",
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(if (compactStage) 8.dp else 20.dp))

                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = stringResource(R.string.liquid_glass_lens_title),
                                color = Color.White,
                                fontSize = if (compactStage) 18.sp else 21.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = stringResource(R.string.liquid_glass_lens_hint),
                                color = Color.White.copy(alpha = 0.78f),
                                fontSize = 11.5.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LensTelemetryPill(
                                label = "R ${(activeOptics.agslRefraction * 100).roundToInt()}%",
                                accentColor = activeOptics.accentColor
                            )
                            LensTelemetryPill(
                                label = "RGB ${(activeOptics.chromaticDispersion * 100).roundToInt()}%",
                                accentColor = activeOptics.accentColor
                            )
                        }
                    }
                }

                // Contextual Recenter button (only visible when lens was dragged off center)
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(10.dp)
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
                                    color = activeOptics.accentColor.copy(alpha = 0.45f),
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
                                tint = activeOptics.accentColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.liquid_glass_recenter),
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            // 3. Live Docked Studio Console (non-blocking bottom controls + Glass Mode button)
            OpticsDockedControlPanel(
                optics = activeOptics,
                isExpanded = showControlsDeck,
                onToggleExpanded = { showControlsDeck = !showControlsDeck },
                onOpticsChange = updateOptics,
                onReset = { updateOptics(LiquidGlassOpticsConfig()) },
                isGlassModeEnabled = isGlassModeEnabled,
                onToggleGlassMode = onToggleGlassMode,
                maxControlsHeight = adaptiveControlsHeight
            )
        }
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
            fontSize = 10.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF050811)
@Composable
private fun LiquidGlassLabScreenPreview() {
    LiquidGlassLabScreen(isGlassModeEnabled = false, onToggleGlassMode = {})
}
