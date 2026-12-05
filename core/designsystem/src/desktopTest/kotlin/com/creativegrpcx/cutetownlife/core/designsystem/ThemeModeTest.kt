package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** CTL-818: the High-contrast HUD setting wins over the time of day. */
@OptIn(ExperimentalTestApi::class)
class ThemeModeTest {
    @Test
    fun highContrastWinsOverDusk() {
        assertEquals(ThemeMode.HighContrast, ThemeMode.of(timeOfDay = ThemeMode.Dusk, highContrast = true))
        assertEquals(ThemeMode.HighContrast, ThemeMode.of(timeOfDay = ThemeMode.Light, highContrast = true))
    }

    @Test
    fun withTheSettingOffTheTimeOfDayDecides() {
        assertEquals(ThemeMode.Dusk, ThemeMode.of(timeOfDay = ThemeMode.Dusk, highContrast = false))
        assertEquals(ThemeMode.Light, ThemeMode.of(timeOfDay = ThemeMode.Light, highContrast = false))
    }

    @Test
    fun theThemeProvidesTheHighContrastColoursAtDusk() = runComposeUiTest {
        var colors: CtlColors? = null
        var mode: ThemeMode? = null
        setContent {
            CuteTownTheme(mode = ThemeMode.of(ThemeMode.Dusk, highContrast = true)) {
                colors = CuteTown.colors
                mode = CuteTown.mode
            }
        }
        waitForIdle()
        assertEquals(HighContrastColors, colors)
        assertEquals(ThemeMode.HighContrast, mode)
    }
}
