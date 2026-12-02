package com.example.ui.screens

import android.os.Build
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.LiquidGlassOpticsConfig
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LocalLiquidGlassBackdrop
import com.example.ui.components.liquidGlassBackdrop
import com.example.ui.components.rememberLiquidGlassBackdropState
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class VibrantBackdropCard(
    val title: String,
    val subtitle: String,
    val metric: String,
    val colors: List<Color>,
    val tag: String
)

private val DemoBackdropCards = listOf(
    VibrantBackdropCard(
        title = "Chromatic Spectrum",
        subtitle = "Scroll beneath the floating glass to test RGB edge dispersion",
        metric = "90 FPS",
        colors = listOf(Color(0xFF00D4FF), Color(0xFF7B2CBF), Color(0xFFFF006E)),
        tag = "REFRACTION"
    ),
    VibrantBackdropCard(
        title = "Emerald Cyber Mesh",
        subtitle = "High-contrast typography magnifies smoothly under uLensZoom",
        metric = "1.04x",
        colors = listOf(Color(0xFF00F5A0), Color(0xFF00D9F5), Color(0xFF0F172A)),
        tag = "OPTICS"
    ),
    VibrantBackdropCard(
        title = "Solar Amber Horizon",
        subtitle = "Sharp warm highlights catch the directional top-leading rim",
        metric = "28% EDGE",
        colors = listOf(Color(0xFFFF9E00), Color(0xFFFF0054), Color(0xFF390099)),
        tag = "SPECULAR"
    ),
    VibrantBackdropCard(
        title = "Ultraviolet Depth Field",
        subtitle = "Exponential uRefractionCurve preserves center text legibility",
        metric = "POW 2.2",
        colors = listOf(Color(0xFF4CC9F0), Color(0xFF4361EE), Color(0xFFF72585)),
        tag = "AGSL SDF"
    ),
    VibrantBackdropCard(
        title = "Neon Telemetry Grid",
        subtitle = "Hardware RenderNode chain runs blur + shader off the UI thread",
        metric = "API 33+",
        colors = listOf(Color(0xFF2EC4B6), Color(0xFFE71D36), Color(0xFF011627)),
        tag = "SHADER"
    ),
    VibrantBackdropCard(
        title = "Prism Aurora Ribbon",
        subtitle = "Drag the floating glass card over borders to inspect perimeter bending",
        metric = "8% RGB",
        colors = listOf(Color(0xFFB5179E), Color(0xFF7209B7), Color(0xFF4CC9F0)),
        tag = "DISPERSION"
    )
)

/**
 * "Liquid Glass Lab" interactive demo showcasing [LiquidGlassSurface] over a vibrant,
 * scrolling dark-mode backdrop with real-time "Optics & Shader Controls".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LiquidGlassLabScreen(
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val backdropState = rememberLiquidGlassBackdropState()
    val listState = rememberLazyListState()
    var optics by remember { mutableStateOf(LiquidGlassOpticsConfig()) }
    var showControlsSheet by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableStateOf(Offset.Zero) }

    // Keep floating glass backdrop synced whenever the colorful list scrolls
    LaunchedEffect(listState, backdropState) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect {
            backdropState.notifyBackdropMoved()
        }
    }

    CompositionLocalProvider(LocalLiquidGlassBackdrop provides backdropState) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF05070E))
                .testTag("liquid_glass_lab_root")
        ) {
            // LAYER A: Recorded Colorful & Textured Scrolling Backdrop
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .liquidGlassBackdrop(backdropState)
            ) {
                AnimatedDarkAuroraBackdrop()

                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(
                        top = 110.dp,
                        bottom = 140.dp,
                        start = 16.dp,
                        end = 16.dp
                    ),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    itemsIndexed(DemoBackdropCards) { idx, card ->
                        ColorfulScrollingCard(card = card, index = idx)
                    }
                }
            }

            // LAYER B: Floating Top Liquid Glass Header
            LiquidGlassSurface(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                optics = optics.copy(
                    cornerRadiusDp = optics.cornerRadiusDp.coerceAtMost(24f),
                    lensMagnification = 1.01f
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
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
                                    contentDescription = "Back",
                                    tint = Color.White
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(optics.accentColor.copy(alpha = 0.22f))
                                .border(1.dp, optics.accentColor.copy(alpha = 0.55f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = optics.accentColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = "Liquid Glass Lab",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    "API 33+ AGSL Refraction • Active"
                                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    "API 31+ RenderEffect Blur"
                                } else {
                                    "Optical Fallback Mode"
                                },
                                color = optics.accentColor,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(Color.White.copy(alpha = 0.12f))
                            .clickable { showControlsSheet = true }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("open_optics_header_btn")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = "Optics Controls",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Optics",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // LAYER C: Draggable Hero Liquid Glass Card (float over scrolling colors to inspect refraction)
            LiquidGlassSurface(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset {
                        IntOffset(dragOffset.x.roundToInt(), dragOffset.y.roundToInt())
                    }
                    .padding(horizontal = 24.dp)
                    .fillMaxWidth()
                    .widthIn(max = 420.dp)
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            dragOffset = Offset(
                                x = (dragOffset.x + dragAmount.x).coerceIn(-220f, 220f),
                                y = (dragOffset.y + dragAmount.y).coerceIn(-500f, 500f)
                            )
                            backdropState.notifyBackdropMoved()
                        }
                    }
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onDoubleTap = {
                                dragOffset = Offset.Zero
                                backdropState.notifyBackdropMoved()
                            }
                        )
                    }
                    .testTag("hero_liquid_glass_card"),
                optics = optics
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.DragIndicator,
                                contentDescription = "Drag Glass Card",
                                tint = Color.White.copy(alpha = 0.72f),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "OPTICAL LENS OVERLAY",
                                color = optics.accentColor,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                letterSpacing = 1.1.sp
                            )
                        }
                        Text(
                            text = "${(optics.lensMagnification * 100).roundToInt() / 100f}x • ${(optics.edgeFalloff * 100).roundToInt()}%",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Text(
                        text = "Apple-Inspired Liquid Glass",
                        color = Color.White,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Text(
                        text = "Drag this card or scroll behind it. Perimeter light bends exponentially while center text remains crisp.",
                        color = Color.White.copy(alpha = 0.78f),
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OpticBadge(
                            label = "Curve ${((optics.refractionCurve * 10f).roundToInt() / 10f)}",
                            accent = optics.accentColor,
                            modifier = Modifier.weight(1f)
                        )
                        OpticBadge(
                            label = "Dispersion ${(optics.chromaticDispersion * 100).roundToInt()}%",
                            accent = Color(0xFFF72585),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // LAYER D: Floating Bottom Pill Bar with Presets & Optics Sheet Launcher
            LiquidGlassSurface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
                    .fillMaxWidth()
                    .widthIn(max = 600.dp),
                optics = optics.copy(
                    cornerRadiusDp = 32f,
                    lensMagnification = 1.02f
                )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        PresetPill(
                            label = "Default",
                            onClick = { optics = LiquidGlassOpticsConfig() }
                        )
                        PresetPill(
                            label = "Thick Lens",
                            onClick = {
                                optics = optics.copy(
                                    agslRefraction = 0.72f,
                                    edgeFalloff = 0.42f,
                                    lensMagnification = 1.12f,
                                    refractionCurve = 1.7f,
                                    chromaticDispersion = 0.14f
                                )
                            }
                        )
                        PresetPill(
                            label = "Prism",
                            onClick = {
                                optics = optics.copy(
                                    agslRefraction = 0.65f,
                                    edgeFalloff = 0.34f,
                                    refractionCurve = 2.8f,
                                    chromaticDispersion = 0.26f,
                                    accentColor = Color(0xFFF72585)
                                )
                            }
                        )
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(optics.accentColor.copy(alpha = 0.26f))
                            .border(1.dp, optics.accentColor.copy(alpha = 0.65f), RoundedCornerShape(20.dp))
                            .clickable { showControlsSheet = true }
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                            .testTag("open_optics_sheet_btn")
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Tune,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Shader",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }

    if (showControlsSheet) {
        OpticsAndShaderControlsSheet(
            optics = optics,
            onOpticsChange = { optics = it },
            onReset = { optics = LiquidGlassOpticsConfig() },
            onDismiss = { showControlsSheet = false }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OpticsAndShaderControlsSheet(
    optics: LiquidGlassOpticsConfig,
    onOpticsChange: (LiquidGlassOpticsConfig) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E1320),
        contentColor = Color.White,
        contentWindowInsets = { WindowInsets(0) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
                .testTag("optics_shader_controls_sheet")
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Optics & Shader Controls",
                        color = Color.White,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = "Live AGSL RuntimeShader uniforms & rim lighting",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 12.sp
                    )
                }

                TextButton(
                    onClick = onReset,
                    modifier = Modifier.testTag("reset_optics_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Reset Optics",
                        tint = optics.accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Reset",
                        color = optics.accentColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = Color.White.copy(alpha = 0.12f))
            Spacer(modifier = Modifier.height(14.dp))

            // Core Blur & Shape
            OpticSliderRow(
                title = "Corner Radius",
                valueLabel = "${optics.cornerRadiusDp.roundToInt()} dp",
                value = optics.cornerRadiusDp,
                valueRange = 8f..40f,
                accentColor = optics.accentColor,
                testTag = "slider_corner_radius",
                onValueChange = { onOpticsChange(optics.copy(cornerRadiusDp = it)) }
            )
            OpticSliderRow(
                title = "Blur Intensity",
                valueLabel = "${optics.blurIntensityDp.roundToInt()} dp",
                value = optics.blurIntensityDp,
                valueRange = 0f..40f,
                accentColor = optics.accentColor,
                testTag = "slider_blur_intensity",
                onValueChange = { onOpticsChange(optics.copy(blurIntensityDp = it)) }
            )
            OpticSliderRow(
                title = "AGSL Refraction",
                valueLabel = "${(optics.agslRefraction * 100).roundToInt()}%",
                value = optics.agslRefraction,
                valueRange = 0f..1f,
                accentColor = optics.accentColor,
                testTag = "slider_agsl_refraction",
                onValueChange = { onOpticsChange(optics.copy(agslRefraction = it)) }
            )

            // 4 Real-Time Optical Refraction Controls wired to AGSL uniforms
            OpticSliderRow(
                title = "Edge Falloff",
                valueLabel = "${(optics.edgeFalloff * 100).roundToInt()}%",
                value = optics.edgeFalloff,
                valueRange = 0.10f..0.60f,
                accentColor = optics.accentColor,
                testTag = "slider_edge_falloff",
                onValueChange = { onOpticsChange(optics.copy(edgeFalloff = it)) }
            )
            OpticSliderRow(
                title = "Lens Magnification",
                valueLabel = "${((optics.lensMagnification * 100f).roundToInt() / 100f)}x",
                value = optics.lensMagnification,
                valueRange = 0.90f..1.15f,
                accentColor = optics.accentColor,
                testTag = "slider_lens_magnification",
                onValueChange = { onOpticsChange(optics.copy(lensMagnification = it)) }
            )
            OpticSliderRow(
                title = "Refraction Curve",
                valueLabel = "${((optics.refractionCurve * 10f).roundToInt() / 10f)}",
                value = optics.refractionCurve,
                valueRange = 1.0f..4.0f,
                accentColor = optics.accentColor,
                testTag = "slider_refraction_curve",
                onValueChange = { onOpticsChange(optics.copy(refractionCurve = it)) }
            )
            OpticSliderRow(
                title = "Chromatic Dispersion",
                valueLabel = "${(optics.chromaticDispersion * 100).roundToInt()}%",
                value = optics.chromaticDispersion,
                valueRange = 0.00f..0.30f,
                accentColor = optics.accentColor,
                testTag = "slider_chromatic_dispersion",
                onValueChange = { onOpticsChange(optics.copy(chromaticDispersion = it)) }
            )

            HorizontalDivider(
                color = Color.White.copy(alpha = 0.10f),
                modifier = Modifier.padding(vertical = 8.dp)
            )

            // Surface Rim, Scrim & Glow
            OpticSliderRow(
                title = "Specular Rim",
                valueLabel = "${(optics.specularRim * 100).roundToInt()}%",
                value = optics.specularRim,
                valueRange = 0f..1f,
                accentColor = optics.accentColor,
                testTag = "slider_specular_rim",
                onValueChange = { onOpticsChange(optics.copy(specularRim = it)) }
            )
            OpticSliderRow(
                title = "Tint Scrim",
                valueLabel = "${(optics.tintScrim * 100).roundToInt()}%",
                value = optics.tintScrim,
                valueRange = 0.05f..0.65f,
                accentColor = optics.accentColor,
                testTag = "slider_tint_scrim",
                onValueChange = { onOpticsChange(optics.copy(tintScrim = it)) }
            )
            OpticSliderRow(
                title = "Accent Glow",
                valueLabel = "${(optics.accentGlow * 100).roundToInt()}%",
                value = optics.accentGlow,
                valueRange = 0f..1f,
                accentColor = optics.accentColor,
                testTag = "slider_accent_glow",
                onValueChange = { onOpticsChange(optics.copy(accentGlow = it)) }
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Accent Tint",
                    color = Color.White.copy(alpha = 0.78f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                listOf(
                    Color(0xFF4CC9F0),
                    Color(0xFF9D4EDD),
                    Color(0xFF00F5A0),
                    Color(0xFFF72585),
                    Color(0xFFFFB703)
                ).forEach { swatch ->
                    val selected = optics.accentColor == swatch
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(swatch)
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.35f),
                                shape = CircleShape
                            )
                            .clickable { onOpticsChange(optics.copy(accentColor = swatch)) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun OpticSliderRow(
    title: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = valueLabel,
                color = accentColor,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun OpticBadge(
    label: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(accent.copy(alpha = 0.16f))
            .border(0.9.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PresetPill(
    label: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(Color.White.copy(alpha = 0.10f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.90f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun ColorfulScrollingCard(
    card: VibrantBackdropCard,
    index: Int
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(172.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(
                brush = Brush.linearGradient(
                    colors = card.colors,
                    start = Offset.Zero,
                    end = Offset(900f, 500f)
                )
            )
            .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(24.dp))
            .padding(20.dp)
    ) {
        // High-contrast geometric waveform / bands to make lens magnification & dispersion obvious
        Canvas(modifier = Modifier.fillMaxSize()) {
            val wavePath = Path().apply {
                moveTo(0f, size.height * 0.72f)
                var x = 0f
                while (x <= size.width) {
                    val y = size.height * 0.65f + sin((x / size.width) * 4f * PI + index).toFloat() * 26f
                    lineTo(x, y)
                    x += 24f
                }
            }
            drawPath(
                path = wavePath,
                color = Color.White.copy(alpha = 0.35f),
                style = Stroke(width = 4.dp.toPx())
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.18f),
                radius = 52.dp.toPx(),
                center = Offset(size.width * 0.88f, size.height * 0.25f)
            )
        }

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.35f))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = card.tag,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                }
                Text(
                    text = card.metric,
                    color = Color.White,
                    fontSize = 18.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Black
                )
            }

            Column {
                Text(
                    text = card.title,
                    color = Color.White,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = card.subtitle,
                    color = Color.White.copy(alpha = 0.88f),
                    fontSize = 12.5.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun AnimatedDarkAuroraBackdrop() {
    val transition = rememberInfiniteTransition(label = "liquid_glass_aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "aurora_phase"
    )

    Canvas(modifier = Modifier.fillMaxSize()) {
        drawRect(Color(0xFF05070E))

        val c1 = Offset(
            x = size.width * (0.25f + 0.18f * cos(phase)),
            y = size.height * (0.22f + 0.08f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF00D4FF).copy(alpha = 0.55f), Color.Transparent),
                center = c1,
                radius = size.width * 0.72f
            ),
            center = c1,
            radius = size.width * 0.72f
        )

        val c2 = Offset(
            x = size.width * (0.78f - 0.16f * sin(phase)),
            y = size.height * (0.58f + 0.10f * cos(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF72585).copy(alpha = 0.50f), Color.Transparent),
                center = c2,
                radius = size.width * 0.68f
            ),
            center = c2,
            radius = size.width * 0.68f
        )

        val c3 = Offset(
            x = size.width * (0.45f + 0.12f * sin(phase * 0.7f)),
            y = size.height * (0.85f - 0.06f * cos(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF00F5A0).copy(alpha = 0.40f), Color.Transparent),
                center = c3,
                radius = size.width * 0.65f
            ),
            center = c3,
            radius = size.width * 0.65f
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF05070E)
@Composable
private fun LiquidGlassLabPreview() {
    MaterialTheme {
        LiquidGlassLabScreen()
    }
}
