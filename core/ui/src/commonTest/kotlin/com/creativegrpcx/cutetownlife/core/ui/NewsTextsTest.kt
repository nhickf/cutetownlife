package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Page
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NewsTextsTest {
    /** The longest player name Names allows (16 letters and spaces). */
    private val longestName = "Maria Clara Isab"

    /** The longest project title, lower case. */
    private val longestProject = TownProject.entries.maxBy { it.title.length }

    /** A four-digit harvest, far above the 60 kg record. */
    private val bigKg = 9_999L

    private fun subjects(kind: LeadKind): List<String> = when (kind) {
        LeadKind.PROJECT_STARTED, LeadKind.PROJECT_FINISHED -> TownProject.entries.map { it.name }
        LeadKind.TIP -> Villagers.ALL.map { it.id }
        else -> listOf("p1")
    }

    private fun facts(kind: LeadKind, subject: String) = newsFacts(kind, subject, { longestName }, bigKg)

    /** Every line a lead of [kind] about [subject] gives, filled. */
    private fun linesOf(kind: LeadKind, subject: String): List<String> {
        val facts = facts(kind, subject)
        val villager = subject.takeIf { kind == LeadKind.TIP }
        val witness = villager ?: "rosa"
        return listOf(
            leadNotebookLine(kind, facts, villager),
            witnessLine(kind, witness, facts),
            storyHeadline(kind, bold = false, facts = facts, villagerId = villager),
            storyHeadline(kind, bold = true, facts = facts, villagerId = villager),
        ) + storyBody(kind, facts)
    }

    private val allLines: List<String>
        get() = LeadKind.entries.flatMap { kind -> subjects(kind).flatMap { linesOf(kind, it) } } +
            listOf(
                NORA_PITCH, NORA_TAKEN, NORA_QUIT, NORA_NOT_ENOUGH, NORA_ONE_A_DAY, BOLD_NOTE,
                noraFiledLine(Page.ONE), noraFiledLine(Page.ONE, ledger = true), noraFiledLine(Page.INSIDE),
                storyByline(longestName),
            ) + LeadKind.entries.flatMap { kind ->
                subjects(kind).flatMap { subject ->
                    Page.entries.map { page ->
                        Notice(
                            1,
                            NoticeFrom.DAILY,
                            NoticeKind.STORY_RUNS,
                            listOf(kind.name, subject, page.name, "12345"),
                        )
                            .text()
                    }
                }
            }

    @Test
    fun everyKindHasEveryLine() {
        LeadKind.entries.forEach { kind ->
            subjects(kind).forEach { subject ->
                val lines = linesOf(kind, subject)
                assertEquals(6, lines.size)
                lines.forEach { assertTrue(it.isNotBlank(), "$kind $subject has a blank line") }
                val (facts, bold) = lines[2] to lines[3]
                assertTrue(facts != bold, "$kind: the bold headline differs from the facts-only one")
                assertEquals(bold.uppercase(), bold, "$kind: a bold headline is in capitals: $bold")
            }
        }
    }

    @Test
    fun everyLineFitsWithTheLongestNames() {
        allLines.forEach { assertTrue(it.length <= NEWS_MAX_LINE, "${it.length} > $NEWS_MAX_LINE: $it") }
        assertTrue(longestProject.title.length >= 14)
    }

    @Test
    fun noTemplateIsLeftUnfilled() {
        allLines.forEach { assertTrue('{' !in it && '}' !in it, "unfilled: $it") }
    }

    @Test
    fun everyVillagerHasATipInTheirVoice() {
        val generic = witnessLine(LeadKind.TIP, "nobody", NewsFacts(villager = "X"))
        Villagers.ALL.forEach { villager ->
            val facts = facts(LeadKind.TIP, villager.id)
            assertTrue(witnessLine(LeadKind.TIP, villager.id, facts) != generic, "${villager.id} has its own line")
            assertTrue(leadNotebookLine(LeadKind.TIP, facts, villager.id).endsWith(" · easy"))
        }
    }

    @Test
    fun theTicketsExamples() {
        val juan = newsFacts(LeadKind.RECORD_HARVEST, "p1", { "Juan" }, 60)
        assertEquals("Record harvest at Juan's · easy", leadNotebookLine(LeadKind.RECORD_HARVEST, juan))
        val road = newsFacts(LeadKind.PROJECT_STARTED, "QUARRY_ROAD", { "" })
        assertEquals("The road repair starts · easy", leadNotebookLine(LeadKind.PROJECT_STARTED, road))
        assertEquals("Road repair begins", storyHeadline(LeadKind.PROJECT_STARTED, false, road))
        assertEquals("ROAD REPAIR AT LAST!", storyHeadline(LeadKind.PROJECT_STARTED, true, road))
        val lita = newsFacts(LeadKind.TIP, "lita", { "" })
        assertEquals("Lita's new recipe · easy", leadNotebookLine(LeadKind.TIP, lita, "lita"))
        assertEquals("Lita told the Daily all about it.", storyBody(LeadKind.TIP, lita).first())
        assertEquals("Juan picks 60 kg in a day", storyHeadline(LeadKind.RECORD_HARVEST, false, juan))
        assertEquals("By Juan", storyByline("Juan"))
        assertEquals("Got a nose for news? I pay for every story that runs.", NORA_PITCH)
        assertEquals("One witness, and it checks out. Page one tomorrow.", noraFiledLine(Page.ONE))
        assertEquals("Good. It runs inside tomorrow.", noraFiledLine(Page.INSIDE))
        assertEquals("Not enough yet. Bring one more piece.", NORA_NOT_ENOUGH)
        assertEquals("One story a day. Come back tomorrow.", NORA_ONE_A_DAY)
    }

    @Test
    fun witnessesSpeakInTheirVoices() {
        val pilar = newsFacts(LeadKind.WEDDING, "p1", { "Juan" })
        assertTrue("dear" in witnessLine(LeadKind.WEDDING, "pilar", pilar))
        val harvest = newsFacts(LeadKind.RECORD_HARVEST, "p1", { "Juan" }, 72)
        assertEquals(
            "I saw the baskets myself, dear. 72 kg in one day!",
            witnessLine(LeadKind.RECORD_HARVEST, "pilar", harvest),
        )
    }
}
