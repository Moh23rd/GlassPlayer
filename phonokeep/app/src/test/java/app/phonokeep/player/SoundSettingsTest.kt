package app.phonokeep.player

import app.phonokeep.player.playback.EQ_LEVEL_STEP_MB
import app.phonokeep.player.playback.EQ_PRESET_CUSTOM
import app.phonokeep.player.playback.eqPresetChipIndex
import app.phonokeep.player.playback.eqPresetForChip
import app.phonokeep.player.playback.eqSteppedLevel
import app.phonokeep.player.playback.steppedPreampDb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Sound sheet helpers: equaliser preset chip mapping, the 1 dB band steps,
 * the 0.5 dB pre-amp steps, and source checks that the sheet drives the real
 * equaliser, ReplayGain and loudness engines.
 */
class SoundSettingsTest {

    @Test
    fun customPresetIsChipZero() {
        assertEquals(0, eqPresetChipIndex(EQ_PRESET_CUSTOM))
        assertEquals(0, eqPresetChipIndex(-5))
        assertEquals(EQ_PRESET_CUSTOM, eqPresetForChip(0))
        assertEquals(EQ_PRESET_CUSTOM, eqPresetForChip(-1))
    }

    @Test
    fun devicePresetsSitAfterTheCustomChip() {
        assertEquals(1, eqPresetChipIndex(0))
        assertEquals(3, eqPresetChipIndex(2))
        assertEquals(0, eqPresetForChip(1))
        assertEquals(2, eqPresetForChip(3))
    }

    @Test
    fun presetChipAndPresetRoundTrip() {
        listOf(EQ_PRESET_CUSTOM, 0, 1, 4, 9).forEach { preset ->
            assertEquals(preset, eqPresetForChip(eqPresetChipIndex(preset)))
        }
    }

    @Test
    fun bandStepMovesOneDbAndClampsToTheDeviceRange() {
        assertEquals(100.toShort(), eqSteppedLevel(0, 1, -1500, 1500))
        assertEquals((-100).toShort(), eqSteppedLevel(0, -1, -1500, 1500))
        assertEquals(1500.toShort(), eqSteppedLevel(1500, 1, -1500, 1500))
        assertEquals((-1500).toShort(), eqSteppedLevel(-1500, -1, -1500, 1500))
        assertEquals(200.toShort(), eqSteppedLevel(0, 2, -300, 300))
        // A level that is not on a 1 dB stop snaps to the nearest step.
        assertEquals(300.toShort(), eqSteppedLevel(150, 1, -600, 600))
        // The device range wins over the step.
        assertEquals(150.toShort(), eqSteppedLevel(100, 1, -150, 150))
        assertEquals(EQ_LEVEL_STEP_MB, 100)
    }

    @Test
    fun preampStepMovesHalfADbAndClampsToTheLimits() {
        assertEquals(0.5, steppedPreampDb(0.0, 1), 0.0)
        assertEquals(-1.5, steppedPreampDb(0.0, -3), 0.0)
        assertEquals(12.0, steppedPreampDb(11.5, 1), 0.0)
        assertEquals(12.0, steppedPreampDb(12.0, 1), 0.0)
        assertEquals(-12.0, steppedPreampDb(-12.0, -1), 0.0)
        // An unsanitised value is snapped to a 0.5 dB stop first.
        assertEquals(1.0, steppedPreampDb(0.3, 1), 0.0)
    }

    @Test
    fun soundSheetDrivesTheEqualizerReplayGainAndLoudnessEngines() {
        val sheet = sourceFile("ui/SoundSheet.kt").readText()
        assertTrue(sheet.contains("fun SoundSheet(controller: CodaController)"))
        // Equaliser
        assertTrue(sheet.contains("EqualizerSession.state.collectAsState()"))
        assertTrue(sheet.contains("player.setEqualizerEnabled("))
        assertTrue(sheet.contains("player.selectEqualizerPreset("))
        assertTrue(sheet.contains("player.setEqualizerBand("))
        assertTrue(sheet.contains("player.resetEqualizer()"))
        // ReplayGain
        assertTrue(sheet.contains("AppSettings.setReplayGainMode("))
        assertTrue(sheet.contains("AppSettings.setReplayGainPreampDb("))
        assertTrue(sheet.contains("AppSettings.setReplayGainPreventClipping("))
        // Loudness analysis
        assertTrue(sheet.contains("LoudnessAnalysis.state.collectAsState()"))
        assertTrue(sheet.contains("AppSettings.setAnalyzeWhileCharging("))
        assertTrue(sheet.contains("LoudnessAnalysis.setChargingWatch(context, value)"))
        assertTrue(sheet.contains("LoudnessAnalysis.startNow(context)"))
        assertTrue(sheet.contains("LoudnessAnalysis.cancel()"))
        // Still offline, and no Material components.
        assertFalse(sheet.contains("androidx.compose.material"))
        assertFalse(sheet.contains("http"))
    }

    @Test
    fun settingsRowAndSheetAreWiredForSound() {
        val settings = sourceFile("ui/SettingsScreen.kt").readText()
        assertTrue(
            settings.contains("SettingsRow(\"Sound\", detail = \"Equaliser, ReplayGain, loudness\", onClick = { controller.sheet = CodaSheetState.Sound })"),
        )
        val app = sourceFile("ui/CodaApp.kt").readText()
        assertTrue(app.contains("data object Sound : CodaSheetState"))
        assertTrue(app.contains("CodaSheetState.Sound -> SoundSheet(controller)"))
        assertTrue(app.contains("LoudnessAnalysis.notifyLibraryLoaded()"))
        val activity = sourceFile("MainActivity.kt").readText()
        assertTrue(activity.contains("LoudnessAnalysis.setChargingWatch(applicationContext, AppSettings.analyzeWhileCharging(applicationContext))"))
    }

    private fun sourceFile(relative: String): File {
        val direct = File("src/main/java/app/phonokeep/player/$relative")
        return if (direct.isFile) direct else File("app/src/main/java/app/phonokeep/player/$relative")
    }
}
