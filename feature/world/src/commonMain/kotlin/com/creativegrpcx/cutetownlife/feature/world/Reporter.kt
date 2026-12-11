package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Lead
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.NORA
import com.creativegrpcx.cutetownlife.core.sim.Page
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Story
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.fileStoryRefusal
import com.creativegrpcx.cutetownlife.core.sim.noteEvidenceRefusal
import com.creativegrpcx.cutetownlife.core.sim.scandalStoryPay
import com.creativegrpcx.cutetownlife.core.sim.storyPay
import com.creativegrpcx.cutetownlife.core.ui.BOLD_NOTE
import com.creativegrpcx.cutetownlife.core.ui.NORA_BYLINE
import com.creativegrpcx.cutetownlife.core.ui.NORA_PITCH
import com.creativegrpcx.cutetownlife.core.ui.NewsFacts
import com.creativegrpcx.cutetownlife.core.ui.leadNotebookLine
import com.creativegrpcx.cutetownlife.core.ui.newsFacts
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.scandalEvidenceLine
import com.creativegrpcx.cutetownlife.core.ui.scandalStrong
import com.creativegrpcx.cutetownlife.core.ui.storyBody
import com.creativegrpcx.cutetownlife.core.ui.storyByline
import com.creativegrpcx.cutetownlife.core.ui.storyHeadline
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.witnessLine

/*
 * The reporter on screen (CTL-943, D-1403): Nora's talk box (Work, the pitch, Story), the story builder, Note it in a
 * witness's box and at the Fund board, the phone's Notebook and the paper's stories. The rules are core:sim's
 * (Reporter.kt there), the words core:ui's (NewsTexts.kt).
 */

/** Nora's buttons in the talk box. */
internal const val WORK_BUTTON = "Work"
internal const val STORY_BUTTON = "Story"

/** The pitch's two answers. */
internal const val TAKE_JOB_BUTTON = "Take the job"
internal const val NOT_NOW_BUTTON = "Not now"

/** The story builder's buttons. */
internal const val SEND_STORY_BUTTON = "Send to Nora"
internal const val QUIT_JOB_BUTTON = "Quit job"
internal const val FACTS_ONLY_CHIP = "Facts only"
internal const val BOLD_CHIP = "Bold headline"

/** **Note it** in a witness's box and at the Fund board. */
internal const val NOTE_IT_BUTTON = "Note it"

/** The toasts. */
internal const val JOB_TAKEN_TOAST = "You work for the Village Daily now."
internal const val JOB_QUIT_TOAST = "You left the Village Daily."
internal const val WITNESS_NOTED_TOAST = "Evidence: a witness (1 of 1 for a good-news story)."
internal const val LEDGER_NOTED_TOAST = "Evidence: the Fund book (1 of 1 for a good-news story)."

/** The story builder's Disabled reasons. */
internal const val NO_OPEN_LEADS = "No open leads"
internal const val NEEDS_EVIDENCE = "Needs a piece of evidence"
internal const val ONE_STORY_A_DAY = "One story a day"

/** The Notebook's words. */
internal const val NOTEBOOK_EMPTY = "No open leads. Talk to people and watch the village."
internal const val PUBLISHED_EMPTY = "Nothing published yet."

/** The lines the paper prints for a story's place. */
internal const val PAGE_ONE = "Page one"
internal const val INSIDE = "Inside"

/** The pitch Nora makes while the player weighs the job (the box's line). */
internal const val PITCH_LINE = NORA_PITCH

/** The pitch's two buttons, in Nora's talk box while it is open. */
data class PitchUi(val take: String = TAKE_JOB_BUTTON, val notNow: String = NOT_NOW_BUTTON)

/** One piece of evidence on a lead: its [label] ("Witness ✓" once [noted], else "Witness"). */
data class EvidenceChipUi(val evidence: Evidence, val label: String, val noted: Boolean)

/**
 * One lead as the builder and the Notebook show it: its notebook [line], the [daysLeft] ("3 days left", "Last day"),
 * the evidence [chips] (a Ledger chip only on a project's lead), whether it is [selected] in the builder.
 */
data class LeadUi(
    val id: String,
    val kind: LeadKind,
    val line: String,
    val daysLeft: String,
    val chips: List<EvidenceChipUi>,
    val selected: Boolean = false,
    /** A scandal lead's line under the chips: "2 of 3 for a fair story, 3 for a strong one." (CTL-961). */
    val note: String? = null,
)

/** The builder's choices: the lead and the headline (VM memory; null lead: the first one with evidence). */
data class StoryVisit(val selected: String? = null, val bold: Boolean = false)

/**
 * The story builder (CTL-943): [leads] (the open ones), the [selected] lead's id, [bold], the [boldNote] under the
 * chips, the pay preview [pay] ("Pays ₱720") and [where] it would run ("Page one tomorrow"), then **Send to Nora**
 * ([send]) Disabled with [blocked] (the reason), and **Quit job**. [empty] says so when no lead is open.
 */
data class StoryBuilderUi(
    val title: String,
    val credibility: String,
    val leads: List<LeadUi>,
    val empty: String?,
    val selected: String?,
    val bold: Boolean,
    val boldNote: String,
    val pay: String?,
    val where: String?,
    val send: String,
    val blocked: String?,
    val quit: String,
    val page: Page?,
)

/** A talk box's **Note it** button; null when nothing can be noted there. */
internal fun GameState.noteItButton(player: Player, villagerId: String): String? =
    NOTE_IT_BUTTON.takeIf { witnessLead(player, villagerId) != null }

/** The first open lead [villagerId] is the witness of with no witness noted yet, for a reporter; else null. */
internal fun GameState.witnessLead(player: Player, villagerId: String): Lead? = player.reporter?.leads?.firstOrNull {
    openLead(it) && noteEvidenceRefusal(player, it.id, Evidence.WITNESS, villagerId) == null
}

/** The first open project lead without the Fund book noted, for a reporter; else null. */
internal fun GameState.ledgerLead(player: Player, project: TownProject? = null): Lead? {
    val fits = player.reporter?.leads?.filter {
        openLead(it) && noteEvidenceRefusal(player, it.id, Evidence.LEDGER, null) == null
    } ?: return null
    // CTL-961: a scandal lead on the entry's own project first.
    return fits.firstOrNull { project != null && it.kind == LeadKind.SCANDAL && it.project == project }
        ?: fits.firstOrNull()
}

/** True while [lead] can still be worked on: not filed and not expired. */
internal fun GameState.openLead(lead: Lead): Boolean = !lead.done && lead.expires >= date.day

private fun GameState.playerName(id: String): String = players.firstOrNull { it.id == id }?.name ?: id

private fun GameState.factsOf(kind: LeadKind, subject: String, project: TownProject? = null, pesos: Long = 0) =
    newsFacts(kind, subject, ::playerName, tunables.news.recordHarvestKg, project, pesos, townLevel)

private fun GameState.factsOf(lead: Lead) = factsOf(lead.kind, lead.subject, lead.project, lead.pesos)

/** A story's facts (CTL-961): a scandal's from [GameState.scandals] by the story's project. */
private fun GameState.factsOf(story: Story): NewsFacts {
    val scandal = story.project?.let { project -> scandals.firstOrNull { it.project == project } }
    return factsOf(story.leadKind, story.subject, story.project, scandal?.pesos ?: 0)
}

/** True when a scandal [story] has enough evidence to be strong (the hearing claws the money back). */
private fun GameState.strongStory(story: Story): Boolean =
    story.leadKind == LeadKind.SCANDAL && scandalStrong(story.evidence, tunables.drama)

private fun GameState.bylineOf(story: Story): String =
    if (story.by == NORA) NORA_BYLINE else storyByline(playerName(story.by))

/** The notebook line of [lead]: "Record harvest at Juan's · easy". */
internal fun GameState.leadLine(lead: Lead): String = leadNotebookLine(lead.kind, factsOf(lead), lead.subject)

/** What a witness says when noted on [lead]. */
internal fun GameState.witnessSays(lead: Lead, villagerId: String): String =
    witnessLine(lead.kind, villagerId, factsOf(lead))

/** "3 days left", "1 day left" or "Last day". */
internal fun GameState.daysLeft(lead: Lead): String = when (val days = lead.expires - date.day) {
    0 -> "Last day"
    1 -> "1 day left"
    else -> "$days days left"
}

private fun GameState.leadUi(lead: Lead, selected: Boolean = false): LeadUi {
    val kinds = buildList {
        add(Evidence.WITNESS)
        if (lead.kind == LeadKind.PROJECT_STARTED || lead.kind == LeadKind.PROJECT_FINISHED) add(Evidence.LEDGER)
        if (lead.kind == LeadKind.SCANDAL) {
            add(0, Evidence.LEDGER)
            add(Evidence.PHOTO)
        }
    }
    return LeadUi(
        id = lead.id,
        kind = lead.kind,
        line = leadLine(lead),
        daysLeft = daysLeft(lead),
        chips = kinds.map {
            val noted = it in lead.evidence
            val name = it.title
            EvidenceChipUi(it, if (noted) "$name ✓" else name, noted)
        },
        selected = selected,
        note = scandalEvidenceLine(tunables.drama).takeIf { lead.kind == LeadKind.SCANDAL },
    )
}

/** The page a story filed now would run on: page one when no other story runs tomorrow. */
internal fun GameState.pageForNewStory(): Page = if (stories.any { it.day == date.day + 1 }) Page.INSIDE else Page.ONE

/** The reason the builder's Send is Disabled, from the engine's refusal. */
internal fun Rejection.reporterReason(): String? = when (this) {
    is Rejection.NotEnoughEvidence -> NEEDS_EVIDENCE
    Rejection.StoryToday -> ONE_STORY_A_DAY
    is Rejection.NoSuchLead -> NO_OPEN_LEADS
    is Rejection.NotAReporter -> "You aren't a reporter."
    is Rejection.NotHere -> "Nora isn't here."
    is Rejection.AlreadyReporter -> "You work for the Village Daily."
    else -> null
}

/** The story builder for [player] with [visit]'s choices, or null when [player] has no reporter job. */
internal fun GameState.storyBuilder(player: Player, visit: StoryVisit): StoryBuilderUi? {
    val reporter = player.reporter ?: return null
    val open = reporter.leads.filter { openLead(it) }
    val chosen = open.firstOrNull { it.id == visit.selected }
        ?: open.firstOrNull { it.evidence.isNotEmpty() }
        ?: open.firstOrNull()
    val page = pageForNewStory()
    val blocked = when {
        chosen == null -> NO_OPEN_LEADS
        else -> fileStoryRefusal(player, chosen.id, NORA)?.let { it.reporterReason() ?: it.message() }
    }
    return StoryBuilderUi(
        title = "A story for Nora",
        credibility = credibilityLine(reporter.credibility),
        leads = open.map { leadUi(it, selected = it.id == chosen?.id) },
        empty = NO_OPEN_LEADS.takeIf { open.isEmpty() },
        selected = chosen?.id,
        bold = visit.bold,
        boldNote = BOLD_NOTE,
        pay = chosen?.let {
            val pay = if (it.kind == LeadKind.SCANDAL) {
                scandalStoryPay(reporter.credibility, visit.bold)
            } else {
                storyPay(page, reporter.credibility, visit.bold)
            }
            "Pays ${pesos(pay)}"
        },
        where = chosen?.let {
            if (page == Page.ONE || it.kind == LeadKind.SCANDAL) "Runs on page one tomorrow" else "Runs inside tomorrow"
        },
        send = SEND_STORY_BUTTON,
        blocked = blocked,
        quit = QUIT_JOB_BUTTON,
        page = page,
    )
}

/** "Credibility 6 / 10". */
internal fun GameState.credibilityLine(credibility: Int): String =
    "Credibility $credibility / ${tunables.news.maxCredibility}"

// The phone's Notebook.

/** The Notebook's two tabs. */
enum class NotebookTab(val label: String) {
    Open("Open"),
    Published("Published"),
}

/** A story or a filed lead on the Published tab: the [headline] and the [detail] ("Page one · ₱720", "Inside"). */
data class PublishedUi(val headline: String, val detail: String)

/**
 * The phone's Notebook (CTL-943): [credibility], the [tab] chosen, the open [leads] and what is [published]; [empty]
 * is the tab's line when it has nothing.
 */
data class PhoneNotebook(
    val tab: NotebookTab,
    val credibility: String,
    val leads: List<LeadUi>,
    val published: List<PublishedUi>,
    val empty: String?,
)

/** The Notebook for [player] on [tab], or null when [player] has no reporter job. */
internal fun GameState.phoneNotebook(player: Player, tab: NotebookTab): PhoneNotebook? {
    val reporter = player.reporter ?: return null
    val open = reporter.leads.filter { openLead(it) }
    val mine = stories.filter { it.by == player.id }.sortedByDescending { it.day }
    val storiesPublished = mine.map { story ->
        val headline = storyHeadline(
            story.leadKind,
            story.bold,
            factsOf(story),
            story.subject,
            strongStory(story),
        )
        PublishedUi(headline, storyDetail(story))
    }
    // A filed lead whose story left the paper's seven days still has its line.
    val filedOnly = reporter.leads.filter { lead ->
        lead.done && mine.none { it.leadKind == lead.kind && it.subject == lead.subject }
    }.map { PublishedUi(leadLine(it), "Filed") }
    val published = storiesPublished + filedOnly
    return PhoneNotebook(
        tab = tab,
        credibility = credibilityLine(reporter.credibility),
        leads = open.map { leadUi(it) },
        published = published,
        empty = when (tab) {
            NotebookTab.Open -> NOTEBOOK_EMPTY.takeIf { open.isEmpty() }
            NotebookTab.Published -> PUBLISHED_EMPTY.takeIf { published.isEmpty() }
        },
    )
}

private fun Story.pageName(): String = if (page == Page.ONE) PAGE_ONE else INSIDE

private fun GameState.storyDetail(story: Story): String = when {
    story.pesos > 0 -> "${story.pageName()} · ${pesos(story.pesos)}"
    story.day > date.day -> "${story.pageName()} · runs tomorrow"
    else -> story.pageName()
}

// The Village Daily's stories.

/** A story in the paper: [section] ("Page one", "Inside"), the [headline], the [byline] and two [body] lines. */
data class PaperStoryUi(
    val section: String,
    val headline: String,
    val byline: String,
    val body: List<String>,
    val bold: Boolean,
)

/** The stories that run today, page one first. */
internal fun GameState.paperStories(): List<PaperStoryUi> = stories.filter { it.day == date.day }
    .sortedBy { it.page.ordinal }
    .map { story ->
        val facts = factsOf(story)
        val strong = strongStory(story)
        PaperStoryUi(
            section = story.pageName(),
            headline = storyHeadline(story.leadKind, story.bold, facts, story.subject, strong),
            byline = bylineOf(story),
            body = storyBody(story.leadKind, facts, strong),
            bold = story.bold,
        )
    }

/** The morning card's first line while one of [player]'s stories runs today. */
internal const val STORY_PAGE_ONE_LINE = "Your story is on page one."
internal const val STORY_INSIDE_LINE = "Your story runs inside today."

internal fun GameState.storyLine(player: Player): String? {
    val mine = stories.filter { it.day == date.day && it.by == player.id }
    return when {
        mine.any { it.page == Page.ONE } -> STORY_PAGE_ONE_LINE
        mine.isNotEmpty() -> STORY_INSIDE_LINE
        else -> null
    }
}

/** The morning card with [GameState.storyLine] first, when one of [player]'s stories runs today. */
internal fun MorningCard.withStory(state: GameState, player: Player): MorningCard {
    val line = state.storyLine(player) ?: return this
    return copy(today = (listOf(line) + today).take(MORNING_LINES))
}
