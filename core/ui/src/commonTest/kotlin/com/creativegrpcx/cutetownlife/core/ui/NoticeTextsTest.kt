package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NoticeTextsTest {
    private fun text(kind: NoticeKind, vararg args: String, from: NoticeFrom = NoticeFrom.VILLAGE_HALL) =
        Notice(day = 40, from = from, kind = kind, args = args.toList()).text()

    @Test
    fun threadsAreNamed() {
        assertEquals("Village Hall", NoticeFrom.VILLAGE_HALL.title)
        assertEquals("Notices from the Cooperative", NoticeFrom.COOPERATIVE.subtitle)
        assertEquals("V", NoticeFrom.VILLAGE_HALL.initial)
        assertEquals("C", NoticeFrom.COOPERATIVE.initial)
    }

    @Test
    fun theftAndSicknessLines() {
        val theft = text(NoticeKind.THEFT, "tomato", "4")
        assertEquals("A thief took 4 kg ${itemName("tomato").lowercase()} from your house.", theft)
        val sick = text(NoticeKind.SICK, "42")
        assertEquals("You caught a cold until ${GameDate(42).dayLabel}. The healer can cure it.", sick)
        assertTrue(theft.length <= 70 && sick.length <= 70)
    }

    @Test
    fun stormWarning() {
        assertEquals(
            "Storm warning · level 2. Lands on Rainy 11. Crops could lose 40%.",
            text(NoticeKind.STORM_WARNING, "TYPHOON", "39", "40"),
        )
        assertEquals(
            "Storm warning · level 1. Lands on Rainy 11. Harvest before then.",
            text(NoticeKind.STORM_WARNING, "STORM", "39", "0"),
        )
    }

    @Test
    fun festivalTomorrow() {
        assertEquals(
            "Harvest Fair is tomorrow: Best crop at the plaza, 12:00.",
            text(NoticeKind.FESTIVAL_TOMORROW, "Harvest Fair"),
        )
        assertEquals(
            "Planting Festival is tomorrow: Rice-planting race at the plaza, 12:00.",
            text(NoticeKind.FESTIVAL_TOMORROW, "Planting Festival"),
        )
        assertEquals(
            "Rainy Day Bazaar is tomorrow: Best catch at the cooperative, 12:00.",
            text(NoticeKind.FESTIVAL_TOMORROW, "Rainy Day Bazaar"),
        )
        assertEquals("Moon Fair is tomorrow.", text(NoticeKind.FESTIVAL_TOMORROW, "Moon Fair"))
    }

    @Test
    fun birthdayTomorrow() {
        assertEquals("Mel's birthday is tomorrow.", text(NoticeKind.BIRTHDAY_TOMORROW, "mel"))
    }

    @Test
    fun weddingNotices() {
        // CTL-902's plain lines (CTL-903 writes the final words).
        assertEquals(
            "Your wedding with Ivy is tomorrow at 10:00, at the Village Hall.",
            text(NoticeKind.WEDDING_TOMORROW, "ivy", "VILLAGE_HALL"),
        )
        assertEquals(
            "Your wedding with Ivy is tomorrow at 10:00, at the plaza.",
            text(NoticeKind.WEDDING_TOMORROW, "ivy", "PLAZA"),
        )
        assertEquals(
            "Your wedding with Ivy was missed. It moved to ${GameDate(9).dayLabel}, 10:00.",
            text(NoticeKind.WEDDING_MOVED, "ivy", "9"),
        )
    }

    @Test
    fun requestExpired() {
        assertEquals("Mel found her tomato elsewhere.", text(NoticeKind.REQUEST_EXPIRED, "mel", "tomato"))
        assertEquals("Ramon found his egg elsewhere.", text(NoticeKind.REQUEST_EXPIRED, "ramon", "egg"))
        // A fix request (CTL-891): no item, the spot third.
        assertEquals(
            "Rudy found someone else to fix the market roof.",
            text(NoticeKind.REQUEST_EXPIRED, "rudy", "", "market-roof"),
        )
    }

    @Test
    fun landTaxDue() {
        assertTrue(text(NoticeKind.LAND_TAX_DUE, "1250").startsWith("Land tax of ₱1,250 is due tomorrow night"))
    }

    @Test
    fun contractDelivered() {
        assertEquals(
            "Contract: delivered 6 kg tomato · ₱120",
            text(NoticeKind.CONTRACT_DELIVERED, "tomato", "6", "120", "seller"),
        )
        assertEquals(
            "Contract: received 6 kg tomato · ₱120",
            text(NoticeKind.CONTRACT_DELIVERED, "tomato", "6", "120", "buyer"),
        )
    }

    @Test
    fun contractShort() {
        assertEquals(
            "Contract: short 2 kg tomato · penalty ₱40",
            text(NoticeKind.CONTRACT_SHORT, "tomato", "4", "2", "40", "seller"),
        )
        assertEquals(
            "Contract: short 2 kg tomato · penalty to you ₱40",
            text(NoticeKind.CONTRACT_SHORT, "tomato", "4", "2", "40", "buyer"),
        )
    }

    @Test
    fun orderEnded() {
        assertEquals(
            "Your sell order ended: 5 kg tomato back in your bag.",
            text(NoticeKind.ORDER_ENDED, "SELL", "tomato", "5", "0"),
        )
        assertEquals(
            "Your buy order ended: 3 kg tomato unfilled, ₱90 back.",
            text(NoticeKind.ORDER_ENDED, "BUY", "tomato", "3", "90"),
        )
    }

    @Test
    fun loanMissed() {
        assertEquals(
            "Missed loan payment: ₱300 due, ₱120 unpaid became debt. Credit score 9 / 10.",
            text(NoticeKind.LOAN_MISSED, "300", "120", "9", from = NoticeFrom.COOPERATIVE),
        )
    }

    @Test
    fun insurancePaid() {
        assertEquals(
            "Insurance paid ₱450 for the storm.",
            text(NoticeKind.INSURANCE_PAID, "450", from = NoticeFrom.COOPERATIVE),
        )
    }

    @Test
    fun townProjects() {
        assertEquals(
            "The Village Chief started a new project: the road repair.",
            text(NoticeKind.PROJECT_STARTED, "QUARRY_ROAD"),
        )
        assertEquals(
            "The fishing pier is funded. The builders finish on Dry 21.",
            text(NoticeKind.PROJECT_FUNDED, "FISHING_PIER", "21"),
        )
        assertEquals("The health center is finished.", text(NoticeKind.PROJECT_FINISHED, "HEALTH_CENTER"))
        assertEquals("Road repair", TownProject.QUARRY_ROAD.title)
    }

    @Test
    fun electionResults() {
        assertEquals(
            "You won a council seat. Chief: Rosa (58%).",
            text(NoticeKind.ELECTION_RESULTS, "rosa", "58", "COUNCILOR", "41", "p1", "ben", "iris"),
        )
        assertEquals(
            "You were elected Chief (55%).",
            text(NoticeKind.ELECTION_RESULTS, "p1", "55", "CHIEF", "55", "ben", "iris", "dante"),
        )
        assertEquals(
            "The votes are counted. Chief: Rosa (100%).",
            text(NoticeKind.ELECTION_RESULTS, "rosa", "100", "", "0", "ben", "iris", "dante"),
        )
        assertEquals(
            "The votes are counted. Chief: a neighbour (52%).",
            text(NoticeKind.ELECTION_RESULTS, "p2", "52", "", "48", "ben", "iris", "dante"),
        )
    }

    @Test
    fun storyRuns() {
        assertEquals(
            "Your story on the road repair ran on page one: ₱630.",
            text(NoticeKind.STORY_RUNS, "PROJECT_STARTED", "QUARRY_ROAD", "ONE", "630"),
        )
        assertEquals(
            "Your story on Lita's tip ran inside: ₱250.",
            text(NoticeKind.STORY_RUNS, "TIP", "lita", "INSIDE", "250"),
        )
        assertEquals("Village Daily", NoticeFrom.DAILY.title)
        assertEquals("D", NoticeFrom.DAILY.initial)
    }

    @Test
    fun councilResult() {
        assertEquals(
            "The council approved stall rent 110% (2–1).",
            text(NoticeKind.COUNCIL_RESULT, "rate", "STALL_RENT", "110", "2", "1", "0", "passed", "p1"),
        )
        assertEquals(
            "The council turned down the waiting shed (1–2).",
            text(NoticeKind.COUNCIL_RESULT, "project", "WAITING_SHED", "", "1", "2", "0", "rejected", "rosa"),
        )
        assertTrue(
            text(NoticeKind.COUNCIL_RESULT, "rate", "SALES_TAX", "90", "3", "0", "0", "passed", "p1").length <= 70,
        )
    }
}
