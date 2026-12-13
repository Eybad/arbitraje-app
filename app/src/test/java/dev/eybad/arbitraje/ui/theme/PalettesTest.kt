package dev.eybad.arbitraje.ui.theme

import androidx.compose.ui.graphics.Color
import dev.eybad.arbitraje.data.prefs.AppPalette
import dev.eybad.arbitraje.data.prefs.MotionSpeed
import dev.eybad.arbitraje.domain.EstadoColorGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PalettesTest {

    @Test
    fun monochromeDarkUsesWhitePrimaryAndCharcoalPrimaryContainer() {
        val dark = Palettes.colorSchemeFor(AppPalette.MONOCHROME, darkTheme = true)
        assertEquals(Color(0xFFFFFFFF), dark.primary)
        assertEquals(Color(0xFF0A0A0A), dark.onPrimary)
        assertEquals(Color(0xFF262626), dark.primaryContainer)
        assertEquals(Color(0xFFF5F5F5), dark.onPrimaryContainer)
        assertNotEquals(dark.background, dark.surfaceContainerLow)
        assertNotEquals(dark.surfaceContainerLow, dark.surfaceContainerHigh)
    }

    @Test
    fun monochromeLightInvertsPrimaryAndPreservesErrorColor() {
        val light = Palettes.colorSchemeFor(AppPalette.MONOCHROME, darkTheme = false)
        assertEquals(Color(0xFF111111), light.primary)
        assertEquals(Color(0xFFFFFFFF), light.onPrimary)
        assertEquals(Color(0xFFBA1A1A), light.error)
    }

    @Test
    fun applyOledDarkSetsPureBlackBackgroundAndPreservesAccent() {
        val base = Palettes.colorSchemeFor(AppPalette.EMERALD, darkTheme = true)
        val oled = Palettes.applyOledDark(base)
        assertEquals(Color(0xFF000000), oled.background)
        assertEquals(Color(0xFF000000), oled.surface)
        assertEquals(base.primary, oled.primary)
        assertEquals(base.primaryContainer, oled.primaryContainer)
        assertNotEquals(oled.background, oled.surfaceContainerLow)
    }

    @Test
    fun semanticEstadoColorsStayChromatic() {
        val okDark = Palettes.estadoColors(EstadoColorGroup.OK, darkTheme = true)
        val warnLight = Palettes.estadoColors(EstadoColorGroup.WARN, darkTheme = false)
        assertNotEquals(okDark.container, okDark.content)
        assertNotEquals(warnLight.container, warnLight.content)
    }

    @Test
    fun motionSpecRespectsPreferenceAndSystemScale() {
        val fast = motionSpecFor(MotionSpeed.FAST, systemAnimatorScale = 1f)
        val standard = motionSpecFor(MotionSpeed.STANDARD, systemAnimatorScale = 1f)
        val reduced = motionSpecFor(MotionSpeed.REDUCED, systemAnimatorScale = 1f)
        val systemOff = motionSpecFor(MotionSpeed.FAST, systemAnimatorScale = 0f)

        assertTrue(fast.enabled)
        assertTrue(standard.fastMs > fast.fastMs)
        assertFalse(reduced.enabled)
        assertEquals(0, reduced.fastMs)
        assertFalse(systemOff.enabled)
        assertEquals(0, systemOff.chartMs)
    }
}
