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
            "Typhoon tomorrow: no carport, so your vehicles may be damaged.",
            text(NoticeKind.VEHICLE_STORM, "TYPHOON", "false"),
        )
        assertEquals(
            "Super typhoon tomorrow: park your vehicles at home under the carport.",
            text(NoticeKind.VEHICLE_STORM, "SUPER_TYPHOON", "true"),
        )
        assertEquals(
            "Typhoon tomorrow: park the tricycle at home under the carport.",
            vehicleStormNotice(StormStrength.TYPHOON, true, VehicleKind.TRICYCLE),
        )
        assertEquals(
            "Typhoon tomorrow: no carport, so the tricycle may be damaged.",
            vehicleStormNotice(StormStrength.TYPHOON, false, VehicleKind.TRICYCLE),
        )
    }

    @Test
    fun everyLineFits() {
        val kinds = VehicleKind.entries + null
        val lines = VehicleKind.entries.flatMap { listOf(vehicleBrokeNotice(it, 100)) } +
            StormStrength.entries.flatMap { s ->
                kinds.flatMap { k -> listOf(vehicleStormNotice(s, true, k), vehicleStormNotice(s, false, k)) }
            }
        lines.forEach { assertTrue(it.length <= VEHICLE_MAX_LINE, it) }
    }

    @Test
    fun theLicenseTestWords() {
        assertEquals("₱300: 5 quick questions about the road. Pass with 4.", licenseIntro(300, 5, 4))
        assertEquals("Take the test · ₱300", takeTestButton(300))
        assertEquals("Question 2 of 5", questionCounter(2, 5))
        assertEquals("4 of 5: you passed. Drive safe!", licenseResultLine(4, 5, true))
        assertEquals("2 of 5: try again tomorrow.", licenseResultLine(2, 5, false))
        assertEquals("Your motorcycle broke down. Condition was 38%.", brokeDownMorningLine(VehicleKind.MOTORCYCLE, 38))
        assertEquals("Tricycle −20% condition", vehicleDamageLine(VehicleKind.TRICYCLE, 20))
    }

    @Test
    fun everyQuizQuestionHasWords() {
        com.creativegrpcx.cutetownlife.core.sim.LicenseQuiz.QUESTIONS.forEach { q ->
            val words = licenseQuestion(q.id)
            assertTrue(words != null, q.id)
            assertEquals(q.answers, words.answers.size, q.id)
            (listOf(words.question) + words.answers).forEach { assertTrue(it.length <= VEHICLE_MAX_LINE, it) }
        }
        assertEquals("3", licenseQuestion("passengers")?.answers?.first())
        assertEquals(null, licenseQuestion("nope"))
        listOf(
            licenseIntro(120_000, 5, 4),
            takeTestButton(120_000),
            questionCounter(10, 10),
            licenseResultLine(5, 5, true),
            licenseResultLine(0, 5, false),
            brokeDownMorningLine(VehicleKind.TRICYCLE, 100),
            BROKE_DOWN_CHOICE,
            vehicleDamageLine(VehicleKind.MOTORCYCLE, 35),
        ).forEach { assertTrue(it.length <= VEHICLE_MAX_LINE, it) }
    }

    @Test
    fun theShopAndBagWords() {
        // CTL-1006.
        assertEquals("60 kg · 20 min across the village · no fuel", vehicleShopLine(60, 20, 0))
        assertEquals("40 kg · 7 min · ₱20 fuel a day ridden", vehicleShopLine(40, 7, 20))
        assertEquals("Lease · ₱300 a day", leaseButton(300))
        assertEquals("Driver's license · since Rainy 4", licenseLine("Rainy 4"))
        assertEquals("Call a mechanic · ₱370", mechanicButton(370))
        assertEquals("On the tricycle: 8 min across the village.", firstRideLine(VehicleKind.TRICYCLE, 8))
        assertEquals("On the motorcycle", ridingChip(VehicleKind.MOTORCYCLE))
        assertEquals("Motorcycle · 15 min · ₱20 fuel", tripVehicleLine(VehicleKind.MOTORCYCLE, 15, 20, worn = false))
        assertEquals("Bicycle · 60 min · free · worn", tripVehicleLine(VehicleKind.BICYCLE, 60, 0, worn = true))
    }

    @Test
    fun everyShopAndBagLineFits() {
        val big = 120_000L
        val lines = VehicleKind.entries.flatMap { kind ->
            listOf(
                endLeaseMessage(kind, big),
                leasedToast(kind, big),
                leaseEndedToast(kind),
                mechanicDoneToast(kind, big),
                ridingChip(kind),
                firstRideLine(kind, 20),
                tripVehicleLine(kind, 60, big, worn = true),
            )
        } + listOf(
            vehicleShopLine(
                150,
                20,
                big,
            ),
            vehicleShopLine(150, 20, 0), LICENSE_NEEDED, FUEL_INDEX_LINE, leaseButton(big),
            END_LEASE, leasingLine(big), leaseOfferLine(150, big), END_LEASE_TITLE, KEEP_LEASE, NO_VEHICLE_LINE,
            BROKEN_DOWN, vehicleFuelLine(big), vehicleCargoLine(150, 20), parkedLine(true), parkedLine(false),
            leasedFromLine(big), licenseLine("Typhoon 28, year 9"), NO_LICENSE_LINE, repairVehicleButton(big),
            mechanicButton(big),
        )
        lines.forEach { assertTrue(it.length <= VEHICLE_MAX_LINE, it) }
    }
}
