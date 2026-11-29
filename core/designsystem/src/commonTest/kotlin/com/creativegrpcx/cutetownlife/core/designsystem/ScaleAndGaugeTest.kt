package com.creativegrpcx.cutetownlife.core.designsystem

import androidx.compose.ui.unit.dp
import kotlin.test.Test
import kotlin.test.assertEquals

class ScaleAndGaugeTest {
    @Test
    fun desktopScaleIsWindowHeightOver270AtLeastTwo() {
        assertEquals(2, PixelScale.desktop(400.dp).dpPerArtPx)
        assertEquals(2, PixelScale.desktop(809.dp).dpPerArtPx)
        assertEquals(3, PixelScale.desktop(810.dp).dpPerArtPx)
        assertEquals(4, PixelScale.desktop(1080.dp).dpPerArtPx)
        assertEquals(2, PixelScale.Phone.dpPerArtPx)
        assertEquals(48.dp, PixelScale.Phone.dp(24))
    }

    @Test
    fun gaugeLevelsFrom75And40And15Percent() {
        assertEquals(GaugeLevel.High, GaugeLevel.of(0.75f))
        assertEquals(GaugeLevel.Mid, GaugeLevel.of(0.74f))
        assertEquals(GaugeLevel.Mid, GaugeLevel.of(0.40f))
        assertEquals(GaugeLevel.Low, GaugeLevel.of(0.39f))
        assertEquals(GaugeLevel.Low, GaugeLevel.of(0.15f))
        assertEquals(GaugeLevel.Critical, GaugeLevel.of(0.14f))
    }

    @Test
    fun valueWidthIsFloorOfInnerWidthTimesFraction() {
        assertEquals(78, progressValueWidth(80, 1f))
        assertEquals(39, progressValueWidth(80, 0.5f))
        assertEquals(0, progressValueWidth(80, 0.01f))
        assertEquals(0, progressValueWidth(80, -1f))
        assertEquals(46, progressValueWidth(48, 2f))
    }
}
