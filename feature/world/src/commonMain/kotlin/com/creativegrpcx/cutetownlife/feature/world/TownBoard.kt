package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.FairCategory
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.isLegacy
import com.creativegrpcx.cutetownlife.core.sim.legacyOpen
import com.creativegrpcx.cutetownlife.core.sim.legacyProjectsBuilt
import com.creativegrpcx.cutetownlife.core.sim.next
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.sim.startsOf
import com.creativegrpcx.cutetownlife.core.sim.townLevel
import com.creativegrpcx.cutetownlife.core.ui.FAIR_TAB
import com.creativegrpcx.cutetownlife.core.ui.GIVE_TO_FUND
import com.creativegrpcx.cutetownlife.core.ui.LEGACY_NEXT
import com.creativegrpcx.cutetownlife.core.ui.LEGACY_PLAQUE_BACK
import com.creativegrpcx.cutetownlife.core.ui.LEGACY_PLAQUE_FUND_ONLY
import com.creativegrpcx.cutetownlife.core.ui.LEGACY_PLAQUE_THANKS
import com.creativegrpcx.cutetownlife.core.ui.LEGACY_TAB
import com.creativegrpcx.cutetownlife.core.ui.PROJECT_BUILT
import com.creativegrpcx.cutetownlife.core.ui.PROJECT_NOT_STARTED
import com.creativegrpcx.cutetownlife.core.ui.TOP_LEVEL_LINE
import com.creativegrpcx.cutetownlife.core.ui.TOWN_TAB
import com.creativegrpcx.cutetownlife.core.ui.legacyFundingLine
import com.creativegrpcx.cutetownlife.core.ui.legacyIntroLine
import com.creativegrpcx.cutetownlife.core.ui.legacyOpenFromLine
import com.creativegrpcx.cutetownlife.core.ui.levelOpensLine
import com.creativegrpcx.cutetownlife.core.ui.line
import com.creativegrpcx.cutetownlife.core.ui.nextLevelLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.residentsLine
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.townBoardHeading
import com.creativegrpcx.cutetownlife.core.ui.townLevelUpNew
import com.creativegrpcx.cutetownlife.core.ui.townLevelUpTitle

// The town board and the level-up card (CTL-996, D-1504): at the Hall's chief desk, what the village needs for its next
// level, and the card the morning a level is reached.

/** The projects button on the board (opens CTL-933's sheet). */
internal const val TOWN_BOARD_PROJECTS = "Projects"

/** One row of the board: a [name] with its [status] ("Built ✓", "Not started", "₱9,200 of ₱15,000"); [fraction] a bar. */
data class TownBoardRow(val name: String, val status: String, val fraction: Float? = null, val built: Boolean = false)

/**
 * The town board: the [heading] ("Bagong Nayon · Village"), the [next] level's needs, the [residents] line with its
 * [residentsFraction], a [rows] row each for what the next level needs (the three projects at Village, the legacy
 * count at Town), the [pace] line, what the level [opens], or the [topLine] at the top level. [giveButton] and
 * [projectsButton] are the two buttons.
 */
data class TownBoardUi(
    val level: TownLevel,
    val heading: String,
    val next: String?,
    val residents: String?,
    val residentsFraction: Float,
    val rows: List<TownBoardRow>,
    val pace: String,
    val opens: String?,
    val topLine: String?,
    val giveButton: String = GIVE_TO_FUND,
    val projectsButton: String = TOWN_BOARD_PROJECTS,
    /** The tab shown; [legacy] is null at Village (no tabs). */
    val tab: TownBoardTab = TownBoardTab.Town,
    val legacy: LegacyTabUi? = null,
    /** CTL-999: the Regional fair row from Town (null below), and the entry sheet while one is open. */
    val fair: FairRowUi? = null,
    val fairEntry: FairEntrySheetUi? = null,
    /** CTL-1031: the Town tab's Upkeep section from Town (null below it or with upkeep off). */
    val upkeep: UpkeepSectionUi? = null,
)

/** The town board's tabs from Town level (CTL-997; Fair, the regional fair's row, CTL-999). */
enum class TownBoardTab(val label: String) { Town(TOWN_TAB), Legacy(LEGACY_TAB), Fair(FAIR_TAB) }

/** What the board remembers while open: the [tab] and the legacy project whose [plaque] is open. */
data class TownBoardView(
    val tab: TownBoardTab = TownBoardTab.Town,
    val plaque: TownProject? = null,
    /** CTL-999: the fair category whose entry sheet is open, and the row [fairChoice] picked on it. */
    val fairEntry: FairCategory? = null,
    val fairChoice: ContestChoice? = null,
    /** CTL-1029: the animal picked on the prize animal's picker (null: the best). */
    val fairAnimal: Int? = null,
)

/** A legacy project's row: [name], [cost] (inflated), [status], a bar [fraction] while funding, [built] (tappable). */
data class LegacyRowUi(
    val project: TownProject,
    val name: String,
    val cost: String,
    val status: String,
    val fraction: Float? = null,
    val built: Boolean = false,
)

/** A built legacy project's plaque: its [title], [thanks] line, the [donors] (yours marked) or [fundOnly]. */
data class LegacyPlaqueUi(
    val project: TownProject,
    val title: String,
    val thanks: String,
    val donors: List<DonorRow>,
    val fundOnly: String?,
    val back: String = LEGACY_PLAQUE_BACK,
)

/** The Legacy tab: the [intro], [openLine] while it isn't open yet, a [rows] row each, and an open [plaque]. */
data class LegacyTabUi(
    val intro: String,
    val openLine: String?,
    val rows: List<LegacyRowUi>,
    val plaque: LegacyPlaqueUi? = null,
)

/** The Legacy tab for [viewer]; [plaque] the built project whose plaque is open. */
fun GameState.legacyTab(viewer: Player, plaque: TownProject? = null): LegacyTabUi {
    val g = tunables.government
    val card = projectCard()
    val rows = g.projectOrder.filter { g.isLegacy(it) && it in g.projects }.map { project ->
        val name = project.title
        val cost = pesos(projectCost(project))
        when {
            project in projects -> LegacyRowUi(project, name, cost, PROJECT_BUILT, 1f, built = true)

            project == townProject?.project && card != null && card.building ->
                LegacyRowUi(project, name, cost, card.progress, 1f)

            project == townProject?.project && card != null ->
                LegacyRowUi(project, name, cost, legacyFundingLine(card.progress), card.percent / PERCENT)

            else -> LegacyRowUi(project, name, cost, LEGACY_NEXT)
        }
    }
    val open = plaque?.takeIf { it in projects && g.isLegacy(it) }?.let { project ->
        val donors = legacyDonors[project].orEmpty().map { d ->
            val name = players.firstOrNull { it.id == d.playerId }?.name ?: d.playerId
            val you = d.playerId == viewer.id
            DonorRow(if (you) "$name (you)" else name, pesos(d.pesos), you)
        }
        LegacyPlaqueUi(
            project = project,
            title = project.title,
            thanks = LEGACY_PLAQUE_THANKS,
            donors = donors,
            fundOnly = LEGACY_PLAQUE_FUND_ONLY.takeIf { donors.isEmpty() },
        )
    }
    return LegacyTabUi(
        intro = legacyIntroLine(g.town.legacyDemandPercent),
        openLine = legacyOpenFromLine(g.town.legacyFromYear).takeIf { !legacyOpen() },
        rows = rows,
        plaque = open,
    )
}

/** The town board for [viewer] now; [village] is the village's name (the running game's); [view] the tab and plaque. */
fun GameState.townBoard(viewer: Player, village: String = "", view: TownBoardView = TownBoardView()): TownBoardUi {
    val town = tunables.government.town
    val next = townLevel.next
    val card = projectCard()
    val rows = when (townLevel) {
        TownLevel.VILLAGE -> town.townProjects.map { project ->
            when {
                project in projects -> TownBoardRow(project.title, PROJECT_BUILT, 1f, built = true)

                project == townProject?.project && card != null ->
                    TownBoardRow(project.title, card.progress, card.percent / PERCENT, built = false)

                else -> TownBoardRow(project.title, PROJECT_NOT_STARTED, 0f)
            }
        }

        TownLevel.TOWN -> {
            val built = legacyProjectsBuilt()
            listOf(
                TownBoardRow(
                    LEGACY_ROW,
                    "$built of ${town.cityLegacyProjects} built",
                    (built.toFloat() / town.cityLegacyProjects).coerceIn(0f, 1f),
                    built = built >= town.cityLegacyProjects,
                ),
            )
        }

        TownLevel.CITY -> emptyList()
    }
    val needed = when (townLevel) {
        TownLevel.VILLAGE -> town.townPopulation
        TownLevel.TOWN -> town.cityPopulation
        TownLevel.CITY -> 0
    }
    val needs = if (townLevel == TownLevel.TOWN) town.cityLegacyProjects else town.townProjects.size
    val tabbed = townLevel >= TownLevel.TOWN
    return TownBoardUi(
        tab = if (tabbed) view.tab else TownBoardTab.Town,
        legacy = if (tabbed) legacyTab(viewer, view.plaque) else null,
        level = townLevel,
        heading = townBoardHeading(village, townLevel),
        next = next?.let { nextLevelLine(it, needed, needs) },
        residents = residentsLine(population, needed).takeIf { next != null },
        residentsFraction = if (needed > 0) (population.toFloat() / needed).coerceIn(0f, 1f) else 1f,
        rows = rows,
        pace = growthPace.line,
        opens = next?.let { levelOpensLine(it) },
        topLine = TOP_LEVEL_LINE.takeIf { next == null },
        fair = fairRow(viewer),
        upkeep = upkeepSection(),
        fairEntry = view.fairEntry?.takeIf { townLevel >= TownLevel.TOWN }
            ?.let { fairEntrySheet(viewer, it, view.fairChoice, view.fairAnimal) },
    )
}

internal const val LEGACY_ROW = "Legacy projects"
private const val PERCENT = 100f

// The level-up card.

/** One town job that opened, on the card's "what opened" part: [name] at [place], [starts] ("11:00, 17:00"). */
data class OpenedJobUi(val name: String, val place: String, val starts: String)

/**
 * The card the morning a level is reached: the [title], the "New:" [lines] (Mayor [mayor] named), and, after **See what
 * opened**, the [jobs] with **Open the Jobs Board** ([showing] true). A City's card has no jobs part ([hasJobs] false).
 */
data class TownLevelUpUi(
    val level: TownLevel,
    val title: String,
    val lines: List<String>,
    val jobs: List<OpenedJobUi>,
    val showing: Boolean = false,
) {
    val hasJobs: Boolean get() = jobs.isNotEmpty()
}

/** The level-up card for [level] reached tonight: the title, the lines naming the Mayor, the jobs it opened. */
fun GameState.townLevelUpCard(level: TownLevel, viewer: Player): TownLevelUpUi {
    val mayor = holderName(offices.chief, viewer, you = viewer.name)
    val jobs = Job.entries.filter { it.townLevel == level }.map { job ->
        val (name, place) = job.label()
        OpenedJobUi(name, place, tunables.startsOf(job).joinToString(", "))
    }
    return TownLevelUpUi(level, townLevelUpTitle(level, population), townLevelUpNew(level, mayor), jobs)
}
