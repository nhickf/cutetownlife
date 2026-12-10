package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.DramaTunables
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.FIND_PLACES
import com.creativegrpcx.cutetownlife.core.sim.IncidentLevel
import com.creativegrpcx.cutetownlife.core.sim.LOST_THINGS
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Politics
import com.creativegrpcx.cutetownlife.core.sim.Theft
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class DramaTextsTest {
    private val t = DramaTunables()

    /** The longest player name Names allows (16 letters and spaces). */
    private val longestName = "Maria Clara Isab"

    /** A five-figure skim: 10% of the dearest project (₱100,000) is ₱10,000, so this leaves room for inflation. */
    private val bigPesos = 99_990L

    private val longestProject = TownProject.entries.maxBy { it.title.length }

    /** Every good a thief may take (never tools or jewelry). */
    private val stealable = Catalog.all.filter {
        it.category != ItemCategory.TOOL && it.category != ItemCategory.JEWELRY
    }

    private val lastDay = 112 * 99

    private fun notice(kind: NoticeKind, vararg args: Any) =
        Notice(1, NoticeFrom.VILLAGE_HALL, kind, args.map { it.toString() }).text()

    private val allLines: List<String>
        get() = buildList {
            add(POLITICS_LABEL)
            add(INCIDENTS_LABEL)
            Politics.entries.forEach {
                add(it.title)
                add(it.line)
            }
            IncidentLevel.entries.forEach {
                add(it.title)
                add(it.line)
            }
            stealable.forEach { item ->
                add(theftMorningLine(Theft(item.id, 10, fromChest = true)))
                add(theftMorningLine(Theft(item.id, 10, fromChest = false)))
                add(notice(NoticeKind.THEFT, item.id, 10))
            }
            add(THEFT_PREVENTION)
            add(sickMorningLine(lastDay, t))
            add(seeHealerButton(bigPesos))
            add(FEELING_BETTER)
            add(notice(NoticeKind.SICK, lastDay))
            add(fireMorningLine())
            add(FIRE_PREVENTION)
            add(SCORCHED_LINE)
            add(scorchedStaminaLine(t))
            add(repairKitchenButton(bigPesos))
            add(REPAIRED_TOAST)
            add(notice(NoticeKind.FIRE))
            Villagers.ALL.forEach { v ->
                LOST_THINGS.forEach { thing ->
                    FIND_PLACES.forEach { place -> add(findLine(v.id, thing, place)) }
                    add(findTitle(thing))
                    add(notice(NoticeKind.REQUEST_EXPIRED, v.id, thing, FIND_PLACES.first()))
                }
                add(findDoneToast(v.id, bigPesos))
            }
            add(findCostLine(t))
            add(PROJECT_FUNDS_ROW)
            add(KEEP_IT_CLEAN)
            add(skimButton(bigPesos))
            add(skimToast(bigPesos))
            TownProject.entries.forEach { project ->
                addAll(skimCardLines(project, bigPesos, t))
                listOf(true, false).forEach { strong ->
                    val facts = scandalFacts(longestName, project, bigPesos)
                    add(leadNotebookLine(LeadKind.SCANDAL, facts))
                    add(witnessLine(LeadKind.SCANDAL, "joel", facts))
                    add(storyHeadline(LeadKind.SCANDAL, bold = false, facts = facts, strong = strong))
                    add(storyHeadline(LeadKind.SCANDAL, bold = true, facts = facts, strong = strong))
                    addAll(storyBody(LeadKind.SCANDAL, facts, strong))
                    addAll(hearingScene(project, bigPesos, bigPesos / 2, strong).allLines())
                }
                Villagers.ALL.forEach { v ->
                    add(notice(NoticeKind.HEARING, v.id, project.name, bigPesos, bigPesos / 2))
                    add(notice(NoticeKind.HEARING, v.id, project.name, bigPesos, 0))
                }
                add(notice(NoticeKind.HEARING, "p1", project.name, bigPesos, bigPesos / 2))
            }
            Evidence.entries.forEach { e ->
                add(e.title)
                (1..t.scandalStrongPieces).forEach { add(scandalEvidenceToast(e, it, t)) }
            }
            add(scandalEvidenceLine(t))
            add(NO_RECEIPT)
            add(USE_AS_EVIDENCE)
            add(WONT_RUN_AGAIN)
            add(NORA_BYLINE)
            add(HEARING_TONIGHT)
            add(hearingPaidToast(bigPesos, bigPesos / 2, t))
            add(hearingFairToast(t))
            add(scandalSalesToast(t))
        }

    /** Every line, its parts and its scene's lines. */
    private fun HeartScene.allLines(): List<String> =
        listOf(setting, closingBetter, closingOther) + opening.map { it.text } +
            beats.flatMap { listOf(it.line) + it.replies } + after.map { it.text }

    @Test
    fun everyLineFitsSeventyCharacters() {
        val long = allLines.filter { it.length > DRAMA_MAX_LINE }
        assertTrue(long.isEmpty(), "over $DRAMA_MAX_LINE characters: $long")
    }

    @Test
    fun noLineIsBlankOrUnfilled() {
        val bad = allLines.filter { it.isBlank() || '{' in it || '}' in it }
        assertTrue(bad.isEmpty(), "blank or unfilled: $bad")
    }

    @Test
    fun aFindLineForEveryLostThingAndPlace() {
        LOST_THINGS.forEach { thing ->
            FIND_PLACES.forEach { place ->
                val line = findLine("mika", thing, place)
                assertTrue(thing in line, line)
                assertTrue(line.startsWith("Mika lost her "), line)
            }
        }
        assertEquals("Mika lost her camera by the river.", findLine("mika", "camera", "River"))
        assertEquals("Raf lost his keys at the plaza.", findLine("raf", "keys", "Plaza"))
        assertEquals(LOST_THINGS.size, LOST_THINGS.map { findTitle(it) }.toSet().size)
        assertEquals(FIND_PLACES.size, FIND_PLACES.map { findPlacePhrase(it) }.toSet().size)
    }

    @Test
    fun theFindCardsCostAndToast() {
        assertEquals("30 min · 5 stamina", findCostLine(t))
        assertEquals("Found it! Mika paid ₱300.", findDoneToast("mika", 300))
        assertEquals(
            "Mika found her camera herself.",
            notice(NoticeKind.REQUEST_EXPIRED, "mika", "camera", "River"),
        )
    }

    @Test
    fun eachNewNoticeKindHasItsOwnText() {
        assertEquals("A thief took 4 kg tomato from your house.", notice(NoticeKind.THEFT, "tomato", 4))
        assertEquals("You caught a cold until Dry 12. The healer can cure it.", notice(NoticeKind.SICK, 12))
        assertEquals(
            "Hearing: Rosa repaid ₱1,500 and a ₱750 fine.",
            notice(NoticeKind.HEARING, "rosa", "QUARRY_ROAD", 1_500, 750),
        )
        assertEquals(
            "Hearing on the road repair fund: no money came back.",
            notice(NoticeKind.HEARING, "p1", "QUARRY_ROAD", 1_500, 0),
        )
        assertEquals(
            "Hearing: the Chief repaid ₱1,500 and a ₱750 fine.",
            notice(NoticeKind.HEARING, "p1", "QUARRY_ROAD", 1_500, 750),
        )
    }

    @Test
    fun theftAndSicknessLines() {
        assertEquals(
            "Overnight: 4 kg tomato went missing from your chest.",
            theftMorningLine(Theft("tomato", 4, fromChest = true)),
        )
        assertEquals(
            "Overnight: 4 kg tomato went missing from your bag.",
            theftMorningLine(Theft("tomato", 4, fromChest = false)),
        )
        assertEquals("You caught a cold. −20 max stamina until Dry 12.", sickMorningLine(12, t))
        assertEquals("See the healer · ₱300", seeHealerButton(300))
    }

    @Test
    fun theFireLines() {
        assertEquals("A kitchen fire in the night. Nobody was hurt.", fireMorningLine())
        assertEquals(fireMorningLine(), notice(NoticeKind.FIRE))
        assertEquals("An extinguisher from the Hardware Store stops kitchen fires.", FIRE_PREVENTION)
        assertEquals("Your kitchen is scorched: repair it at the Hardware Store.", SCORCHED_LINE)
        assertEquals("−10 max stamina until the kitchen is repaired.", scorchedStaminaLine(t))
        assertEquals("Repair · ₱500", repairKitchenButton(500))
        assertEquals("Your kitchen is good as new.", REPAIRED_TOAST)
    }

    @Test
    fun aHeadlinePerStrength() {
        val facts = scandalFacts("Rosa", TownProject.QUARRY_ROAD, 1_500)
        val strong = storyHeadline(LeadKind.SCANDAL, bold = false, facts = facts, strong = true)
        val fair = storyHeadline(LeadKind.SCANDAL, bold = false, facts = facts, strong = false)
        assertEquals("Chief Rosa skimmed ₱1,500 from the road repair fund", strong)
        assertEquals("Questions over ₱1,500 from the road repair fund", fair)
        assertNotEquals(
            storyHeadline(LeadKind.SCANDAL, bold = true, facts = facts, strong = true),
            storyHeadline(LeadKind.SCANDAL, bold = true, facts = facts, strong = false),
        )
        // The body names the evidence.
        assertTrue(storyBody(LeadKind.SCANDAL, facts, strong = true).any { "ledger" in it && "witness" in it })
        assertTrue(scandalStrong(3, t))
        assertTrue(!scandalStrong(2, t))
    }

    @Test
    fun theScandalLeadAndEvidence() {
        val facts = newsFacts(LeadKind.SCANDAL, "rosa", { it }, project = TownProject.QUARRY_ROAD, pesos = 1_500)
        assertEquals("The road repair fund · hard", leadNotebookLine(LeadKind.SCANDAL, facts))
        assertEquals("Evidence: a photo (3 of 3 for a strong story).", scandalEvidenceToast(Evidence.PHOTO, 3, t))
        assertEquals("Evidence: the ledger (1 of 2 for a fair story).", scandalEvidenceToast(Evidence.LEDGER, 1, t))
        assertEquals("2 of 3 for a fair story, 3 for a strong one.", scandalEvidenceLine(t))
    }

    @Test
    fun theSkimCardNamesItsEvidence() {
        val lines = skimCardLines(TownProject.QUARRY_ROAD, 1_500, t)
        assertEquals("Skim 10%?", lines.first())
        assertEquals("₱1,500 of the road repair goes to you.", lines[1])
        assertTrue(
            lines.last().contains("ledger") && lines.last().contains("witness") && lines.last().contains("photo"),
        )
        assertEquals("Skim ₱1,500", skimButton(1_500))
        assertEquals("₱1,500 is in your pocket.", skimToast(1_500))
    }

    @Test
    fun theHearingAndItsOutcome() {
        val strong = hearingScene(TownProject.QUARRY_ROAD, 1_500, 750, strong = true)
        assertEquals("Return the ₱1,500 and a ₱750 fine to the Fund.", strong.beats.single().line)
        assertEquals(listOf("Pay back and the fine"), strong.beats.single().replies)
        val fair = hearingScene(TownProject.QUARRY_ROAD, 1_500, 0, strong = false)
        assertEquals(listOf("Accept"), fair.beats.single().replies)
        assertEquals(
            "Returned ₱1,500 and a ₱750 fine to the Fund. Reputation −15.",
            hearingPaidToast(1_500, 750, t),
        )
        assertEquals("Villagers buy less at your stall for 7 days.", scandalSalesToast(t))
    }

    @Test
    fun theSettingsChips() {
        assertEquals(listOf("Clean", "Drama", "AI only"), Politics.entries.map { it.title })
        assertEquals(listOf("Normal", "Low", "Off"), IncidentLevel.entries.map { it.title })
        assertEquals(Politics.entries.size, Politics.entries.map { it.line }.toSet().size)
    }

    @Test
    fun longestProjectStillFits() {
        val facts = scandalFacts(longestName, longestProject, bigPesos)
        val headline = storyHeadline(LeadKind.SCANDAL, bold = false, facts = facts, strong = true)
        assertTrue(headline.length <= DRAMA_MAX_LINE, headline)
    }
}
