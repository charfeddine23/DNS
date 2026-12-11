package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class LiquidGlassBackdropMode(val labelRes: Int) {
    GRID(R.string.liquid_glass_mode_grid),
    PRISM(R.string.liquid_glass_mode_prism),
    AURORA(R.string.liquid_glass_mode_aurora)
}

private enum class OpticsControlTab(val labelRes: Int) {
    REFRACTION(R.string.liquid_glass_tab_refraction),
    SURFACE(R.string.liquid_glass_tab_surface)
}

private data class PrismSpecimen(
    val title: String,
    val subtitle: String,
    val badge: String,
    val gradient: List<Color>
)

private val StudioSpecimens = listOf(
    PrismSpecimen(
        title = "Chromatic Dispersion Band",
        subtitle = "Sharp RGB edge transitions test uDispersion separation",
        badge = "RGB 8%",
        gradient = listOf(Color(0xFF06B6D4), Color(0xFF6366F1), Color(0xFFEC4899))
    ),
    PrismSpecimen(
        title = "Emerald Precision Scale",
        subtitle = "High-contrast typography reveals center uLensZoom clarity",
        badge = "1.04x",
        gradient = listOf(Color(0xFF10B981), Color(0xFF0EA5E9), Color(0xFF0F172A))
    ),
    PrismSpecimen(
        title = "Solar Amber Horizon",
        subtitle = "Warm highlights catch the directional top-leading rim",
        badge = "SPECULAR",
        gradient = listOf(Color(0xFFF59E0B), Color(0xFFEF4444), Color(0xFF3B0764))
    ),
    PrismSpecimen(
        title = "Ultraviolet Depth Field",
        subtitle = "Exponential uRefractionCurve keeps inner text crisp",
        badge = "POW 2.2",
        gradient = listOf(Color(0xFF38BDF8), Color(0xFF4F46E5), Color(0xFFD946EF))
    )
)

/**
 * Precision optical grid backdrop featuring crisp coordinate lines, concentric lens rings,
 * and a sharp chromatic spectrum bar so AGSL refraction, magnification, and dispersion are
 * immediately legible without visual clutter.
 */
@Composable
fun OpticalGridBackdrop(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050811))
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stepPx = 28.dp.toPx()
            val minorColor = Color(0xFF1E293B).copy(alpha = 0.52f)
            val majorColor = Color(0xFF38BDF8).copy(alpha = 0.16f)

            var x = 0f
            var col = 0
            while (x <= size.width) {
                drawLine(
                    color = if (col % 4 == 0) majorColor else minorColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = if (col % 4 == 0) 1.2.dp.toPx() else 0.7.dp.toPx()
                )
                x += stepPx
                col++
            }

            var y = 0f
            var row = 0
            while (y <= size.height) {
                drawLine(
                    color = if (row % 4 == 0) majorColor else minorColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = if (row % 4 == 0) 1.2.dp.toPx() else 0.7.dp.toPx()
                )
                y += stepPx
                row++
            }

            val cx = size.width * 0.5f
            val cy = size.height * 0.46f

            // Ambient radial light anchors behind the grid
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF00D4FF).copy(alpha = 0.34f), Color.Transparent),
                    center = Offset(size.width * 0.25f, size.height * 0.30f),
                    radius = size.minDimension * 0.58f
                ),
                center = Offset(size.width * 0.25f, size.height * 0.30f),
                radius = size.minDimension * 0.58f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFF43F5E).copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(size.width * 0.78f, size.height * 0.64f),
                    radius = size.minDimension * 0.55f
                ),
                center = Offset(size.width * 0.78f, size.height * 0.64f),
                radius = size.minDimension * 0.55f
            )

            // Crisp diagonal chromatic prism beam (shows edge bending & RGB split clearly)
            drawLine(
                brush = Brush.linearGradient(
                    colors = listOf(
                        Color(0xFF00F5A0),
                        Color(0xFF00D4FF),
                        Color(0xFF8B5CF6),
                        Color(0xFFF43F5E),
                        Color(0xFFF59E0B)
                    ),
                    start = Offset(0f, size.height * 0.78f),
                    end = Offset(size.width, size.height * 0.20f)
                ),
                start = Offset(0f, size.height * 0.78f),
                end = Offset(size.width, size.height * 0.20f),
                strokeWidth = 10.dp.toPx()
            )

            // Optical calibration target rings around center
            val ringRadii = listOf(0.18f, 0.31f, 0.44f)
            ringRadii.forEach { factor ->
                drawCircle(
                    color = Color.White.copy(alpha = 0.14f),
                    radius = size.minDimension * factor,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // Precision corner frame accents
            val barWidth = size.width * 0.68f
            drawRoundRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF06B6D4),
                        Color(0xFFEC4899),
                        Color(0xFFF59E0B)
                    )
                ),
                topLeft = Offset((size.width - barWidth) * 0.5f, size.height * 0.16f),
                size = Size(barWidth, 6.dp.toPx()),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }
    }
}

/**
 * Clean, breathable scrollable editorial specimen cards for testing AGSL edge refraction
 * and chromatic dispersion over moving color boundaries.
 */
@Composable
fun EditorialPrismBackdrop(
    backdropState: LiquidGlassBackdropState,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()

    LaunchedEffect(listState, backdropState) {
        snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect {
            backdropState.notifyBackdropMoved()
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF050811)),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(horizontal = 18.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            itemsIndexed(StudioSpecimens) { index, specimen ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(142.dp)
                        .clip(RoundedCornerShape(22.dp))
                        .background(
                            brush = Brush.linearGradient(
                                colors = specimen.gradient,
                                start = Offset.Zero,
                                end = Offset(900f, 420f)
                            )
                        )
                        .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(22.dp))
                        .padding(18.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val path = Path().apply {
                            moveTo(0f, size.height * 0.72f)
                            var x = 0f
                            while (x <= size.width) {
                                val y = size.height * 0.66f +
                                    sin((x / size.width) * 3.5f * PI + index).toFloat() * 18f
                                lineTo(x, y)
                                x += 24f
                            }
                        }
                        drawPath(
                            path = path,
                            color = Color.White.copy(alpha = 0.28f),
                            style = Stroke(width = 3.dp.toPx())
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
                                    text = specimen.badge,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "0${index + 1}",
                                color = Color.White.copy(alpha = 0.7f),
                                fontSize = 13.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Column {
                            Text(
                                text = specimen.title,
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = specimen.subtitle,
                                color = Color.White.copy(alpha = 0.85f),
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Calm, smooth dark aurora mesh synced cleanly with [LiquidGlassBackdropState].
 */
@Composable
fun SilkyAuroraBackdrop(
    backdropState: LiquidGlassBackdropState,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "studio_aurora")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "studio_aurora_phase"
    )

    LaunchedEffect(backdropState) {
        snapshotFlow { phase }.collect {
            backdropState.notifyBackdropMoved()
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(Color(0xFF050811))

        val orb1 = Offset(
            x = size.width * (0.28f + 0.16f * cos(phase)),
            y = size.height * (0.28f + 0.08f * sin(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF00D4FF).copy(alpha = 0.56f), Color.Transparent),
                center = orb1,
                radius = size.minDimension * 0.68f
            ),
            center = orb1,
            radius = size.minDimension * 0.68f
        )

        val orb2 = Offset(
            x = size.width * (0.74f - 0.14f * sin(phase)),
            y = size.height * (0.64f + 0.09f * cos(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFF43F5E).copy(alpha = 0.50f), Color.Transparent),
                center = orb2,
                radius = size.minDimension * 0.62f
            ),
            center = orb2,
            radius = size.minDimension * 0.62f
        )

        val orb3 = Offset(
            x = size.width * (0.48f + 0.12f * sin(phase * 0.8f)),
            y = size.height * (0.82f - 0.06f * cos(phase))
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF10B981).copy(alpha = 0.42f), Color.Transparent),
                center = orb3,
                radius = size.minDimension * 0.56f
            ),
            center = orb3,
            radius = size.minDimension * 0.56f
        )
    }
}

/**
 * Live docked bottom studio console. Expands cleanly without covering the glass lens above it,
 * allowing real-time inspection while dragging any AGSL uniform or surface slider.
 */
@Composable
fun OpticsDockedControlPanel(
    optics: LiquidGlassOpticsConfig,
    isExpanded: Boolean,
    onToggleExpanded: () -> Unit,
    onOpticsChange: (LiquidGlassOpticsConfig) -> Unit,
    onReset: () -> Unit,
    isGlassModeEnabled: Boolean = false,
    onToggleGlassMode: ((Boolean) -> Unit)? = null,
    maxControlsHeight: Dp = 180.dp,
    modifier: Modifier = Modifier
) {
    var activeTab by remember { mutableStateOf(OpticsControlTab.REFRACTION) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
            .clipToBounds()
            .background(Color(0xFF0A0F1B).copy(alpha = 0.95f))
            .border(
                width = 1.dp,
                color = Color.White.copy(alpha = 0.10f),
                shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
            )
            .navigationBarsPadding()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioNoBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
    ) {
        // Always-visible compact action bar: Enable Glass Mode + Reset + Optics Drawer Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (onToggleGlassMode != null) {
                val activeGlassTint = Color(0xFF10B981)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isGlassModeEnabled) activeGlassTint.copy(alpha = 0.22f)
                            else optics.accentColor.copy(alpha = 0.16f)
                        )
                        .border(
                            width = 1.dp,
                            color = if (isGlassModeEnabled) activeGlassTint.copy(alpha = 0.72f)
                            else optics.accentColor.copy(alpha = 0.50f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onToggleGlassMode(!isGlassModeEnabled) }
                        .padding(horizontal = 12.dp)
                        .testTag("toggle_glass_mode_btn"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = if (isGlassModeEnabled) Icons.Default.CheckCircle else Icons.Default.AutoAwesome,
                        contentDescription = null,
                        tint = if (isGlassModeEnabled) activeGlassTint else optics.accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (isGlassModeEnabled) R.string.liquid_glass_enabled_btn
                            else R.string.liquid_glass_enable_btn
                        ),
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Spacer(modifier = Modifier.weight(1f))
            }

            IconButton(
                onClick = onReset,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("reset_optics_btn")
            ) {
                Icon(
                    imageVector = Icons.Default.RestartAlt,
                    contentDescription = stringResource(R.string.liquid_glass_reset),
                    tint = optics.accentColor
                )
            }

            Row(
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        if (isExpanded) optics.accentColor.copy(alpha = 0.22f)
                        else Color.White.copy(alpha = 0.10f)
                    )
                    .border(
                        width = 1.dp,
                        color = if (isExpanded) optics.accentColor.copy(alpha = 0.70f)
                        else Color.White.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(16.dp)
                    )
                    .clickable(onClick = onToggleExpanded)
                    .padding(horizontal = 12.dp)
                    .testTag("open_optics_sheet_btn"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Tune,
                    contentDescription = null,
                    tint = Color.White,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.liquid_glass_controls_toggle),
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.width(3.dp))
                Icon(
                    imageVector = if (isExpanded) Icons.Default.KeyboardArrowDown else Icons.Default.KeyboardArrowUp,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.8f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(expandFrom = Alignment.Bottom) + fadeIn(),
            exit = shrinkVertically(shrinkTowards = Alignment.Bottom) + fadeOut()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("optics_shader_controls_sheet")
            ) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

                // Compact horizontal optical presets strip inside drawer
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StudioPresetPill(
                        label = stringResource(R.string.liquid_glass_preset_crystal),
                        accent = optics.accentColor,
                        onClick = { onOpticsChange(LiquidGlassOpticsConfig()) }
                    )
                    StudioPresetPill(
                        label = stringResource(R.string.liquid_glass_preset_thick),
                        accent = optics.accentColor,
                        onClick = {
                            onOpticsChange(
                                optics.copy(
                                    agslRefraction = 0.72f,
                                    edgeFalloff = 0.42f,
                                    lensMagnification = 1.12f,
                                    refractionCurve = 1.7f,
                                    chromaticDispersion = 0.14f
                                )
                            )
                        }
                    )
                    StudioPresetPill(
                        label = stringResource(R.string.liquid_glass_preset_prism),
                        accent = optics.accentColor,
                        onClick = {
                            onOpticsChange(
                                optics.copy(
                                    agslRefraction = 0.66f,
                                    edgeFalloff = 0.34f,
                                    refractionCurve = 2.6f,
                                    chromaticDispersion = 0.28f,
                                    tintScrim = 0.16f,
                                    accentColor = Color(0xFFF72585)
                                )
                            )
                        }
                    )
                    StudioPresetPill(
                        label = stringResource(R.string.liquid_glass_preset_frost),
                        accent = optics.accentColor,
                        onClick = {
                            onOpticsChange(
                                optics.copy(
                                    blurIntensityDp = 34f,
                                    tintScrim = 0.36f,
                                    agslRefraction = 0.32f,
                                    chromaticDispersion = 0.04f,
                                    specularRim = 0.90f
                                )
                            )
                        }
                    )
                }

                // Clean 2-tab switcher: Optics & AGSL vs Surface & Tint
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OpticsControlTab.entries.forEach { tab ->
                        val selected = activeTab == tab
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) optics.accentColor.copy(alpha = 0.22f)
                                    else Color.Transparent
                                )
                                .border(
                                    width = if (selected) 1.dp else 0.dp,
                                    color = if (selected) optics.accentColor.copy(alpha = 0.55f) else Color.Transparent,
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { activeTab = tab }
                                .padding(horizontal = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(tab.labelRes),
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.65f),
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = maxControlsHeight)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    if (activeTab == OpticsControlTab.REFRACTION) {
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_refraction),
                            valueLabel = "${(optics.agslRefraction * 100).roundToInt()}%",
                            value = optics.agslRefraction,
                            valueRange = 0f..1f,
                            accentColor = optics.accentColor,
                            testTag = "slider_agsl_refraction",
                            onValueChange = { onOpticsChange(optics.copy(agslRefraction = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_falloff),
                            valueLabel = "${(optics.edgeFalloff * 100).roundToInt()}%",
                            value = optics.edgeFalloff,
                            valueRange = 0.10f..0.60f,
                            accentColor = optics.accentColor,
                            testTag = "slider_edge_falloff",
                            onValueChange = { onOpticsChange(optics.copy(edgeFalloff = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_zoom),
                            valueLabel = "${((optics.lensMagnification * 100f).roundToInt() / 100f)}x",
                            value = optics.lensMagnification,
                            valueRange = 0.90f..1.15f,
                            accentColor = optics.accentColor,
                            testTag = "slider_lens_magnification",
                            onValueChange = { onOpticsChange(optics.copy(lensMagnification = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_curve),
                            valueLabel = "${((optics.refractionCurve * 10f).roundToInt() / 10f)}",
                            value = optics.refractionCurve,
                            valueRange = 1.0f..4.0f,
                            accentColor = optics.accentColor,
                            testTag = "slider_refraction_curve",
                            onValueChange = { onOpticsChange(optics.copy(refractionCurve = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_dispersion),
                            valueLabel = "${(optics.chromaticDispersion * 100).roundToInt()}%",
                            value = optics.chromaticDispersion,
                            valueRange = 0.00f..0.30f,
                            accentColor = optics.accentColor,
                            testTag = "slider_chromatic_dispersion",
                            onValueChange = { onOpticsChange(optics.copy(chromaticDispersion = it)) }
                        )
                    } else {
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_radius),
                            valueLabel = "${optics.cornerRadiusDp.roundToInt()} dp",
                            value = optics.cornerRadiusDp,
                            valueRange = 8f..40f,
                            accentColor = optics.accentColor,
                            testTag = "slider_corner_radius",
                            onValueChange = { onOpticsChange(optics.copy(cornerRadiusDp = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_blur),
                            valueLabel = "${optics.blurIntensityDp.roundToInt()} dp",
                            value = optics.blurIntensityDp,
                            valueRange = 0f..40f,
                            accentColor = optics.accentColor,
                            testTag = "slider_blur_intensity",
                            onValueChange = { onOpticsChange(optics.copy(blurIntensityDp = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_rim),
                            valueLabel = "${(optics.specularRim * 100).roundToInt()}%",
                            value = optics.specularRim,
                            valueRange = 0f..1f,
                            accentColor = optics.accentColor,
                            testTag = "slider_specular_rim",
                            onValueChange = { onOpticsChange(optics.copy(specularRim = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_scrim),
                            valueLabel = "${(optics.tintScrim * 100).roundToInt()}%",
                            value = optics.tintScrim,
                            valueRange = 0.05f..0.65f,
                            accentColor = optics.accentColor,
                            testTag = "slider_tint_scrim",
                            onValueChange = { onOpticsChange(optics.copy(tintScrim = it)) }
                        )
                        StudioSliderRow(
                            title = stringResource(R.string.liquid_glass_slider_glow),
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
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.liquid_glass_accent_tint),
                                color = Color.White.copy(alpha = 0.80f),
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
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .clickable { onOpticsChange(optics.copy(accentColor = swatch)) },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(swatch)
                                            .border(
                                                width = if (selected) 2.5.dp else 1.dp,
                                                color = if (selected) Color.White else Color.White.copy(alpha = 0.35f),
                                                shape = CircleShape
                                            )
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
            }
        }
    }
}

@Composable
private fun StudioPresetPill(
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, accent.copy(alpha = 0.25f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun StudioSliderRow(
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
                fontSize = 12.5.sp,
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
