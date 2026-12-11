package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.StormStrength
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** CTL-1005: the breakdown and typhoon-eve notices' words. */
class VehicleTextsTest {
    private fun text(kind: NoticeKind, vararg args: String) =
        Notice(day = 40, from = NoticeFrom.VILLAGE_HALL, kind = kind, args = args.toList()).text()

    @Test
    fun theBreakdownNotice() {
        assertEquals(
            "Your motorcycle broke down (condition 38). Repair it before you ride.",
            text(NoticeKind.VEHICLE_BROKE, "MOTORCYCLE", "38"),
        )
        assertEquals(
            "Your vehicle broke down (condition 0). Repair it before you ride.",
            text(NoticeKind.VEHICLE_BROKE),
        )
    }

    @Test
    fun theTyphoonsEve() {
        assertEquals(
            "A typhoon lands tomorrow: vehicles out in the open take damage.",
            text(NoticeKind.VEHICLE_STORM, "TYPHOON", "false"),
        )
        assertEquals(
            "A super typhoon lands tomorrow. Your carport keeps your vehicles safe.",
            text(NoticeKind.VEHICLE_STORM, "SUPER_TYPHOON", "true"),
        )
    }

    @Test
    fun everyLineFits() {
        val lines = VehicleKind.entries.flatMap { listOf(vehicleBrokeNotice(it, 100)) } +
            StormStrength.entries.flatMap { listOf(vehicleStormNotice(it, true), vehicleStormNotice(it, false)) }
        lines.forEach { assertTrue(it.length <= VEHICLE_MAX_LINE, it) }
    }
}
