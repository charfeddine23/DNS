package com.example

import com.example.ui.components.LIQUID_GLASS_REFRACTION_AGSL
import com.example.ui.components.LiquidGlassOpticsConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiquidGlassLabTest {

    @Test
    fun `default optics config matches required real-time optical refraction defaults`() {
        val defaults = LiquidGlassOpticsConfig()
        assertEquals(28f, defaults.cornerRadiusDp, 0.001f)
        assertEquals(22f, defaults.blurIntensityDp, 0.001f)
        assertEquals(0.48f, defaults.agslRefraction, 0.001f)
        assertEquals(0.28f, defaults.edgeFalloff, 0.001f)
        assertEquals(1.04f, defaults.lensMagnification, 0.001f)
        assertEquals(2.2f, defaults.refractionCurve, 0.001f)
        assertEquals(0.08f, defaults.chromaticDispersion, 0.001f)
        assertEquals(0.82f, defaults.specularRim, 0.001f)
        assertEquals(0.24f, defaults.tintScrim, 0.001f)
        assertEquals(0.45f, defaults.accentGlow, 0.001f)
    }

    @Test
    fun `AGSL shader declares and uses all optical refraction and chromatic dispersion uniforms`() {
        val requiredUniforms = listOf(
            "uniform shader backdrop;",
            "uniform float2 uResolution;",
            "uniform float uCornerRadius;",
            "uniform float uRefraction;",
            "uniform float uEdgeFalloff;",
            "uniform float uLensZoom;",
            "uniform float uRefractionCurve;",
            "uniform float uDispersion;"
        )
        requiredUniforms.forEach { uniformDecl ->
            assertTrue(
                "Missing uniform declaration: $uniformDecl",
                LIQUID_GLASS_REFRACTION_AGSL.contains(uniformDecl)
            )
        }
        assertTrue(LIQUID_GLASS_REFRACTION_AGSL.contains("sdRoundedBox"))
        assertTrue(LIQUID_GLASS_REFRACTION_AGSL.contains("pow(edgeFactor"))
        assertTrue(LIQUID_GLASS_REFRACTION_AGSL.contains("backdrop.eval(coordR).r"))
        assertTrue(LIQUID_GLASS_REFRACTION_AGSL.contains("backdrop.eval(coordG).g"))
        assertTrue(LIQUID_GLASS_REFRACTION_AGSL.contains("backdrop.eval(coordB).b"))
    }
}
