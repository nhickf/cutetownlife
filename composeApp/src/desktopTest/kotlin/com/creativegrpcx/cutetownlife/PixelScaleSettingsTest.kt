package com.creativegrpcx.cutetownlife

import androidx.compose.ui.unit.dp
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import kotlin.test.Test
import kotlin.test.assertEquals

/** CTL-815 (D-207): the theme's scale from the device settings. */
class PixelScaleSettingsTest {
    @Test
    fun phonesTakeTheNextWholeScaleForLargeText() {
        assertEquals(PixelScale(2), DeviceSettings().pixelScale(windowHeight = null))
        assertEquals(PixelScale(3), DeviceSettings(largeText = true).pixelScale(windowHeight = null))
    }

    @Test
    fun theDesktopWindowFollowsItsUiScale() {
        assertEquals(PixelScale(4), DeviceSettings().pixelScale(1080.dp), "Auto: floor(1080 / 270)")
        assertEquals(PixelScale(2), DeviceSettings().pixelScale(720.dp), "Auto: floor(720 / 270)")
        assertEquals(PixelScale(3), DeviceSettings(uiScale = UiScale.X3).pixelScale(1080.dp))
        assertEquals(PixelScale(2), DeviceSettings(uiScale = UiScale.X4).pixelScale(720.dp), "never above the fit")
        assertEquals(PixelScale(2), DeviceSettings(largeText = true).pixelScale(720.dp), "Large is the phones'")
    }
}
