package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Job
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.legacyProjectsBuilt
import com.creativegrpcx.cutetownlife.core.sim.next
import com.creativegrpcx.cutetownlife.core.sim.startsOf
import com.creativegrpcx.cutetownlife.core.sim.townLevel
import com.creativegrpcx.cutetownlife.core.ui.GIVE_TO_FUND
import com.creativegrpcx.cutetownlife.core.ui.PROJECT_BUILT
import com.creativegrpcx.cutetownlife.core.ui.PROJECT_NOT_STARTED
import com.creativegrpcx.cutetownlife.core.ui.TOP_LEVEL_LINE
import com.creativegrpcx.cutetownlife.core.ui.levelOpensLine
import com.creativegrpcx.cutetownlife.core.ui.line
import com.creativegrpcx.cutetownlife.core.ui.nextLevelLine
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
)

/** The town board for [viewer] now; [village] is the village's name (the running game's). */
@Suppress("UNUSED_PARAMETER")
fun GameState.townBoard(viewer: Player, village: String = ""): TownBoardUi {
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
    return TownBoardUi(
        level = townLevel,
        heading = townBoardHeading(village, townLevel),
        next = next?.let { nextLevelLine(it, needed, needs) },
        residents = residentsLine(population, needed).takeIf { next != null },
        residentsFraction = if (needed > 0) (population.toFloat() / needed).coerceIn(0f, 1f) else 1f,
        rows = rows,
        pace = growthPace.line,
        opens = next?.let { levelOpensLine(it) },
        topLine = TOP_LEVEL_LINE.takeIf { next == null },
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
