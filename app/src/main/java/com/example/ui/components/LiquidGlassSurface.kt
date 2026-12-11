package com.example.ui.components

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import org.intellij.lang.annotations.Language

/**
 * Real-time optical parameters controlling both Compose vector rim/depth layers
 * and the Android 13+ (API 33) AGSL RuntimeShader uniforms.
 */
@Immutable
data class LiquidGlassOpticsConfig(
    val cornerRadiusDp: Float = 28f,
    val blurIntensityDp: Float = 22f,
    val agslRefraction: Float = 0.48f,      // 0.00f .. 1.00f -> uRefraction
    val edgeFalloff: Float = 0.28f,         // 0.10f .. 0.60f -> uEdgeFalloff (10% .. 60%)
    val lensMagnification: Float = 1.04f,   // 0.90f .. 1.15f -> uLensZoom (0.90x .. 1.15x)
    val refractionCurve: Float = 2.2f,      // 1.00f .. 4.00f -> uRefractionCurve (1.0 .. 4.0)
    val chromaticDispersion: Float = 0.08f, // 0.00f .. 0.30f -> uDispersion (0% .. 30%)
    val specularRim: Float = 0.82f,         // 0.00f .. 1.00f
    val tintScrim: Float = 0.24f,           // 0.05f .. 0.65f
    val accentGlow: Float = 0.45f,          // 0.00f .. 1.00f
    val accentColor: Color = Color(0xFF4CC9F0)
)

/**
 * AGSL RuntimeShader implementing rounded-rectangle SDF edge proximity refraction,
 * center lens magnification, exponential perimeter falloff, and RGB chromatic dispersion.
 */
@Language("AGSL")
internal const val LIQUID_GLASS_REFRACTION_AGSL = """
uniform shader backdrop;
uniform float2 uResolution;
uniform float uCornerRadius;
uniform float uRefraction;
uniform float uEdgeFalloff;
uniform float uLensZoom;
uniform float uRefractionCurve;
uniform float uDispersion;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 res = max(uResolution, float2(1.0));
    float2 halfSize = res * 0.5;
    float minHalf = max(min(halfSize.x, halfSize.y), 1.0);
    float r = clamp(uCornerRadius, 0.0, minHalf);

    // Coordinate relative to surface center
    float2 p = fragCoord - halfSize;

    // Smooth rounded-rectangle SDF & inward edge proximity mask
    float sdf = sdRoundedBox(p, halfSize, r);
    float distFromEdge = max(-sdf, 0.0);
    float edgeBandPx = max(minHalf * clamp(uEdgeFalloff, 0.05, 0.95), 2.0);
    float rawProx = clamp(1.0 - (distFromEdge / edgeBandPx), 0.0, 1.0);
    float edgeFactor = smoothstep(0.0, 1.0, rawProx);

    // Exponential curve keeps center crisp/legible while concentrating bending on beveled rim
    float curveExp = clamp(uRefractionCurve, 1.0, 4.0);
    float curvedEdge = edgeFactor > 0.0001 ? pow(edgeFactor, curveExp) : 0.0;

    // Outward SDF gradient normal across flat sides and rounded corners
    float eps = 1.0;
    float2 grad = float2(
        sdRoundedBox(p + float2(eps, 0.0), halfSize, r) - sdRoundedBox(p - float2(eps, 0.0), halfSize, r),
        sdRoundedBox(p + float2(0.0, eps), halfSize, r) - sdRoundedBox(p - float2(0.0, eps), halfSize, r)
    );
    float gradLen = length(grad);
    float2 edgeNormal = gradLen > 0.0001 ? (grad / gradLen) : float2(0.0, 0.0);

    // Center-anchored lens magnification (zoom > 1.0 magnifies background inside glass)
    float safeZoom = clamp(uLensZoom, 0.5, 2.0);
    float2 zoomedCoord = halfSize + (p / safeZoom);

    // Convex perimeter refraction pulling samples inward along the edge normal
    float maxBendPx = minHalf * 0.42 * clamp(uRefraction, 0.0, 1.5);
    float2 refractedCoord = zoomedCoord - edgeNormal * (curvedEdge * maxBendPx);

    // Safe pixel bounds prevent sampling outside the recorded backdrop RenderNode
    float2 safeMin = float2(0.5);
    float2 safeMax = res - float2(0.5);

    // Chromatic dispersion: separate RGB channels along the refracted edge normal
    float dispersionPx = curvedEdge * clamp(uDispersion, 0.0, 0.5) * (minHalf * 0.16);
    float2 coordR = clamp(refractedCoord + edgeNormal * dispersionPx, safeMin, safeMax);
    float2 coordG = clamp(refractedCoord, safeMin, safeMax);
    float2 coordB = clamp(refractedCoord - edgeNormal * dispersionPx, safeMin, safeMax);

    half rCh = backdrop.eval(coordR).r;
    half gCh = backdrop.eval(coordG).g;
    half bCh = backdrop.eval(coordB).b;
    half aCh = backdrop.eval(coordG).a;

    // Subtle internal caustic lift along curved perimeter (premultiplied-alpha safe)
    half caustic = half(curvedEdge * 0.055 * clamp(uRefraction, 0.0, 1.5)) * aCh;
    half3 rgb = clamp(half3(rCh, gCh, bCh) + caustic, half3(0.0), half3(aCh));
    return half4(rgb, aCh);
}
"""

/**
 * Shared backdrop recording state captured once per draw frame behind floating [LiquidGlassSurface]
 * layers so scrolling lists, maps, or vibrant artwork can be blurred & refracted at 60-90 FPS.
 */
@Stable
class LiquidGlassBackdropState internal constructor(
    val graphicsLayer: GraphicsLayer
) {
    var rootOffset by mutableStateOf(Offset.Zero)
        internal set

    var invalidateCounter by mutableLongStateOf(0L)
        internal set

    /**
     * Call from a scroll observer or animation tick (not inside drawWithContent) when the
     * underlying backdrop shifts without resizing, ensuring RenderEffect layers stay synced.
     */
    fun notifyBackdropMoved() {
        invalidateCounter++
    }
}

val LocalLiquidGlassBackdrop = compositionLocalOf<LiquidGlassBackdropState?> { null }

@Composable
fun rememberLiquidGlassBackdropState(): LiquidGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { LiquidGlassBackdropState(layer) }
}

/**
 * Captures the decorated background composable tree into [state]'s offscreen GPU [GraphicsLayer]
 * while also drawing it normally on screen. Place this on the background layer ONLY (never wrap
 * the floating [LiquidGlassSurface] inside it to avoid feedback loops).
 */
fun Modifier.liquidGlassBackdrop(state: LiquidGlassBackdropState): Modifier = this
    .onGloballyPositioned { coords ->
        val pos = coords.positionInRoot()
        if (state.rootOffset != pos) {
            state.rootOffset = pos
        }
    }
    .drawWithContent {
        state.graphicsLayer.record {
            this@drawWithContent.drawContent()
        }
        drawLayer(state.graphicsLayer)
    }

/**
 * Multi-layered Apple-inspired Liquid Glass surface for Jetpack Compose Dark Mode.
 *
 * Layer stack:
 * 1. Optional subtle exterior accent aura.
 * 2. Real GPU backdrop capture + Blur + Android 13+ AGSL RuntimeShader refraction & dispersion
 *    (cleanly degrades to GPU blur on Android 12, and multi-stop optical scrim on Android 7-11).
 * 3. Dark Mode tinted depth scrim & upper internal sheen.
 * 4. Inner bevel / refraction wall highlight.
 * 5. Directional specular rim border (strong top/leading light catch, smooth trailing falloff).
 * 6. Unblurred, razor-sharp foreground [content].
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    optics: LiquidGlassOpticsConfig = LiquidGlassOpticsConfig(),
    backdropState: LiquidGlassBackdropState? = LocalLiquidGlassBackdrop.current,
    enableLiveBackdrop: Boolean = true,
    isDarkSurface: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val cornerDp = optics.cornerRadiusDp.dp
    val shape = remember(optics.cornerRadiusDp) { RoundedCornerShape(cornerDp) }

    val blurPx = with(density) { optics.blurIntensityDp.dp.toPx() }.coerceAtLeast(0f)
    val cornerRadiusPx = with(density) { cornerDp.toPx() }.coerceAtLeast(0f)

    // Root coordinates stored in state read only during draw phase (0 recompositions while dragging/scrolling)
    var surfaceRootOffset by remember { mutableStateOf(Offset.Zero) }
    var surfaceSize by remember { mutableStateOf(IntSize.Zero) }

    val shaderHolder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        remember { LiquidGlassRuntimeShaderHolder() }
    } else {
        null
    }

    val cachedRenderEffect = if (
        enableLiveBackdrop &&
        backdropState != null &&
        surfaceSize.width > 0 &&
        surfaceSize.height > 0 &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    ) {
        remember(
            surfaceSize.width,
            surfaceSize.height,
            blurPx,
            cornerRadiusPx,
            optics.agslRefraction,
            optics.edgeFalloff,
            optics.lensMagnification,
            optics.refractionCurve,
            optics.chromaticDispersion
        ) {
            buildPlatformGlassRenderEffect(
                shaderHolder = shaderHolder,
                widthPx = surfaceSize.width.toFloat(),
                heightPx = surfaceSize.height.toFloat(),
                blurPx = blurPx,
                cornerRadiusPx = cornerRadiusPx,
                optics = optics
            )?.asComposeRenderEffect()
        }
    } else {
        null
    }

    Box(
        modifier = modifier
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                if (surfaceRootOffset != pos) surfaceRootOffset = pos
                if (surfaceSize != coords.size) surfaceSize = coords.size
            }
            // Layer 1: Subtle ambient accent glow behind glass edge (drawn outside clip bounds)
            .drawWithCache {
                val glowAlpha = (optics.accentGlow * 0.24f).coerceIn(0f, 0.32f)
                val cr = cornerDp.toPx()
                val glowColor = optics.accentColor.copy(alpha = glowAlpha)
                val glowStroke = Stroke(width = 8.dp.toPx())
                onDrawBehind {
                    if (optics.accentGlow > 0.02f) {
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    glowColor,
                                    optics.accentColor.copy(alpha = glowAlpha * 0.35f),
                                    Color.Transparent
                                ),
                                center = Offset(size.width * 0.35f, size.height * 0.25f),
                                radius = size.maxDimension * 0.95f
                            ),
                            cornerRadius = CornerRadius(cr, cr),
                            style = glowStroke
                        )
                    }
                }
            }
            .clip(shape)
    ) {
        // Layer 2: Dedicated Backdrop Sampling + Blur + AGSL RuntimeShader Layer
        if (enableLiveBackdrop && backdropState != null && cachedRenderEffect != null) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        clip = true
                        this.shape = shape
                        renderEffect = cachedRenderEffect
                    }
                    .drawBehind {
                        // Read scroll/motion counter + root offsets purely in draw phase
                        @Suppress("UNUSED_EXPRESSION")
                        backdropState.invalidateCounter
                        val dx = backdropState.rootOffset.x - surfaceRootOffset.x
                        val dy = backdropState.rootOffset.y - surfaceRootOffset.y
                        translate(left = dx, top = dy) {
                            drawLayer(backdropState.graphicsLayer)
                        }
                    }
            )
        } else {
            // Graceful fallback for API 24-30 or lightweight list items without live backdrop
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .drawWithCache {
                        val baseTop = if (isDarkSurface) {
                            Color(0xFF1A2234).copy(alpha = (0.58f + optics.tintScrim * 0.5f).coerceAtMost(0.92f))
                        } else {
                            Color.White.copy(alpha = (0.72f + optics.tintScrim * 0.35f).coerceAtMost(0.94f))
                        }
                        val baseBottom = if (isDarkSurface) {
                            Color(0xFF0B0F1A).copy(alpha = (0.68f + optics.tintScrim * 0.45f).coerceAtMost(0.95f))
                        } else {
                            Color(0xFFEAF2FA).copy(alpha = (0.78f + optics.tintScrim * 0.3f).coerceAtMost(0.96f))
                        }
                        val fallbackBrush = Brush.verticalGradient(
                            colors = listOf(baseTop, baseBottom)
                        )
                        val accentWash = Brush.radialGradient(
                            colors = listOf(
                                optics.accentColor.copy(alpha = optics.accentGlow * 0.18f),
                                Color.Transparent
                            ),
                            center = Offset(size.width * 0.18f, size.height * 0.12f),
                            radius = size.maxDimension * 0.85f
                        )
                        onDrawBehind {
                            drawRect(brush = fallbackBrush)
                            if (optics.accentGlow > 0.01f) {
                                drawRect(brush = accentWash)
                            }
                        }
                    }
            )
        }

        // Layer 3, 4 & 5: Dark Mode Glass Scrim, Inner Refraction Depth Wall, and Directional Specular Rim
        Canvas(modifier = Modifier.matchParentSize()) {
            val cr = cornerDp.toPx().coerceAtMost(size.minDimension * 0.5f)
            val scrim = optics.tintScrim.coerceIn(0.05f, 0.65f)
            val spec = optics.specularRim.coerceIn(0f, 1f)
            val glow = optics.accentGlow.coerceIn(0f, 1f)

            // Layer 3: Optical scrim preserving backdrop contrast in Dark or Light mode
            drawRect(
                brush = if (isDarkSurface) {
                    Brush.verticalGradient(
                        0.0f to Color(0xFF1D273B).copy(alpha = (scrim * 0.78f).coerceAtMost(0.68f)),
                        0.45f to Color(0xFF0D1320).copy(alpha = (scrim * 0.88f).coerceAtMost(0.72f)),
                        1.0f to Color(0xFF070B14).copy(alpha = (scrim * 1.04f).coerceAtMost(0.78f))
                    )
                } else {
                    Brush.verticalGradient(
                        0.0f to Color.White.copy(alpha = (0.55f + scrim * 0.45f).coerceAtMost(0.84f)),
                        0.50f to Color(0xFFF3F8FE).copy(alpha = (0.60f + scrim * 0.40f).coerceAtMost(0.88f)),
                        1.0f to Color(0xFFE7EFFA).copy(alpha = (0.66f + scrim * 0.35f).coerceAtMost(0.90f))
                    )
                }
            )

            // Crisp top-leading specular dome sheen
            if (spec > 0.01f) {
                drawRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.12f * spec),
                            optics.accentColor.copy(alpha = 0.05f * glow),
                            Color.Transparent
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width * 0.6f, size.height * 0.5f)
                    )
                )
            }

            // Layer 4: Fine inner refraction bevel (1.25dp inset)
            val innerInset = 1.25.dp.toPx()
            val innerCr = (cr - innerInset).coerceAtLeast(0f)
            if (size.width > innerInset * 4f && size.height > innerInset * 4f) {
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.24f * spec),
                            optics.accentColor.copy(alpha = 0.22f * glow),
                            Color.White.copy(alpha = 0.04f * spec)
                        ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height)
                    ),
                    topLeft = Offset(innerInset, innerInset),
                    size = Size(size.width - innerInset * 2f, size.height - innerInset * 2f),
                    cornerRadius = CornerRadius(innerCr, innerCr),
                    style = Stroke(width = 0.9.dp.toPx())
                )
            }

            // Layer 5: Directional Specular Rim Border (bright top-leading highlight, smooth trailing falloff)
            val borderStrokePx = 1.25.dp.toPx()
            val halfStroke = borderStrokePx * 0.5f
            drawRoundRect(
                brush = Brush.linearGradient(
                    0.00f to Color.White.copy(alpha = 0.82f * spec),
                    0.22f to Color(0xFFDCEEFF).copy(alpha = (0.38f * spec + 0.16f * glow).coerceAtMost(0.90f)),
                    0.58f to optics.accentColor.copy(alpha = 0.20f * glow + 0.06f * spec),
                    1.00f to Color.White.copy(alpha = 0.18f * spec)
                ),
                topLeft = Offset(halfStroke, halfStroke),
                size = Size(
                    (size.width - borderStrokePx).coerceAtLeast(1f),
                    (size.height - borderStrokePx).coerceAtLeast(1f)
                ),
                cornerRadius = CornerRadius((cr - halfStroke).coerceAtLeast(0f)),
                style = Stroke(width = borderStrokePx)
            )
        }

        // Layer 6: Foreground content stays crisp and unblurred
        content()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private class LiquidGlassRuntimeShaderHolder {
    val shader: RuntimeShader = RuntimeShader(LIQUID_GLASS_REFRACTION_AGSL)
}

@RequiresApi(Build.VERSION_CODES.S)
private fun buildPlatformGlassRenderEffect(
    shaderHolder: LiquidGlassRuntimeShaderHolder?,
    widthPx: Float,
    heightPx: Float,
    blurPx: Float,
    cornerRadiusPx: Float,
    optics: LiquidGlassOpticsConfig
): RenderEffect? {
    val blurEffect: RenderEffect? = if (blurPx > 0.5f) {
        RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.MIRROR)
    } else {
        null
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && shaderHolder != null) {
        val shader = shaderHolder.shader
        shader.setFloatUniform("uResolution", widthPx, heightPx)
        shader.setFloatUniform("uCornerRadius", cornerRadiusPx)
        shader.setFloatUniform("uRefraction", optics.agslRefraction)
        shader.setFloatUniform("uEdgeFalloff", optics.edgeFalloff)
        shader.setFloatUniform("uLensZoom", optics.lensMagnification)
        shader.setFloatUniform("uRefractionCurve", optics.refractionCurve)
        shader.setFloatUniform("uDispersion", optics.chromaticDispersion)

        val shaderEffect = RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
        return if (blurEffect != null) {
            // Applies blurEffect first (inner), then feeds blurred pixels into shaderEffect (outer)
            RenderEffect.createChainEffect(shaderEffect, blurEffect)
        } else {
            shaderEffect
        }
    }

    // Android 12 (API 31-32): real GPU backdrop blur without AGSL RuntimeShader
    return blurEffect
}
