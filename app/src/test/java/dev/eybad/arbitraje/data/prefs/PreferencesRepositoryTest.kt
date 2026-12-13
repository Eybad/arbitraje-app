package dev.eybad.arbitraje.data.prefs

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class PreferencesRepositoryTest {

    private val context: Context
        get() = ApplicationProvider.getApplicationContext()

    @Test
    fun defaultsAndAppearancePreferencesPersistAcrossInstances() {
        val repo = PreferencesRepository(context)
        repo.resetDefaults()

        val initial = repo.preferences.value
        assertEquals(AppPalette.EMERALD, initial.palette)
        assertFalse(initial.oledDarkBackground)
        assertEquals(CardStyle.TONAL, initial.cardStyle)
        assertEquals(MotionSpeed.FAST, initial.motionSpeed)
        assertTrue(initial.hapticsEnabled)
        assertTrue(initial.showChartAverageLine)

        repo.setPalette(AppPalette.MONOCHROME)
        repo.setOledDarkBackground(true)
        repo.setCardStyle(CardStyle.OUTLINED)
        repo.setMotionSpeed(MotionSpeed.REDUCED)
        repo.setHapticsEnabled(false)
        repo.setShowChartAverageLine(false)

        val reloaded = PreferencesRepository(context).preferences.value
        assertEquals(AppPalette.MONOCHROME, reloaded.palette)
        assertTrue(reloaded.oledDarkBackground)
        assertEquals(CardStyle.OUTLINED, reloaded.cardStyle)
        assertEquals(MotionSpeed.REDUCED, reloaded.motionSpeed)
        assertFalse(reloaded.hapticsEnabled)
        assertFalse(reloaded.showChartAverageLine)
    }

    @Test
    fun legacyAmberPaletteMigratesToMonochrome() {
        val rawPrefs = context.getSharedPreferences(PreferencesRepository.PREFS_NAME, Context.MODE_PRIVATE)
        rawPrefs.edit().clear().putString("palette", "AMBER").commit()

        val loaded = PreferencesRepository(context).preferences.value
        assertEquals(AppPalette.MONOCHROME, loaded.palette)
    }
}
