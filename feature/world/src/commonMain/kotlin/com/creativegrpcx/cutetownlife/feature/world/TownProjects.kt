package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.ProjectSize
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.TownProject
import com.creativegrpcx.cutetownlife.core.sim.donateGoodsRefusal
import com.creativegrpcx.cutetownlife.core.sim.donateRefusal
import com.creativegrpcx.cutetownlife.core.sim.isLegacy
import com.creativegrpcx.cutetownlife.core.sim.projectCost
import com.creativegrpcx.cutetownlife.core.sim.projectMissing
import com.creativegrpcx.cutetownlife.core.sim.projectProgress
import com.creativegrpcx.cutetownlife.core.sim.projectsNext
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.legacyVisitorsLine
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.title

// Town projects on screen (CTL-933): the Fund's Donate tab, the chief desk's project sheet, the bar's lines.

/** The Donate tab's stepper step and its quick amounts (−/+100, ₱500, ₱1,000, All missing). */
internal const val DONATE_STEP = 100L
internal val DONATE_QUICK = listOf(500L, 1_000L)

/** What the Donate tab's amount starts at before the player touches it (capped by cash and what is missing). */
internal const val DONATE_DEFAULT = 1_000L

/** The chief desk's second button, beside Permits (CTL-933). */
internal const val PROJECTS_BUTTON = "Projects"

/** The project sheet's number of donors under "Top donors". */
internal const val TOP_DONORS = 5

/**
 * The running project's card (CTL-933): its [name], what it [opens] ("Opens the quarry", "+20 residents"), the
 * [progress] line ("₱9,200 of ₱15,000", or "Building · done Dry 21") and the bar's [percent] (100 while building).
 */
data class ProjectCardUi(
    val project: TownProject,
    val name: String,
    val opens: String,
    val progress: String,
    val percent: Int,
    val building: Boolean,
)

/** A stone or gravel row of the Donate tab: "Give 40 kg stone · worth ₱200", Disabled with [why]. */
data class GoodsDonationRow(
    val itemId: String,
    val kg: Long,
    val label: String,
    val enabled: Boolean,
    val why: String? = null,
)

/**
 * The Fund sheet's Donate tab (CTL-933): the project [card] (null: none runs, [empty] says so), the [amount] chosen
 * ([max]: cash and what is missing), the [button] "Donate · ₱1,000" while [enabled] else [why] (the engine's refusal),
 * the [goods] rows, and the [note] on what a gift earns.
 */
data class DonateUi(
    val card: ProjectCardUi?,
    val empty: String?,
    val amount: Long,
    val max: Long,
    val missing: Long,
    val button: String,
    val enabled: Boolean,
    val why: String?,
    val goods: List<GoodsDonationRow>,
    val note: String,
)

/** A donor under "Top donors": their [name], [pesos] given, [you] when it is the player. */
data class DonorRow(val name: String, val pesos: String, val you: Boolean)

/** A project not built yet (Next up): its [name], [cost] after inflation, [residents] ("+10 residents"), [opens]. */
data class NextProjectRow(
    val project: TownProject,
    val name: String,
    val cost: String,
    val residents: String,
    val opens: String?,
)

/**
 * The chief desk's project sheet (CTL-933): the running project's [card] (or [empty]), its [donors] (the five biggest,
 * yours marked), [nextUp] the rest of the AI Chief's list not built, and [built] the finished ones.
 */
data class ProjectSheetUi(
    val card: ProjectCardUi?,
    val empty: String?,
    val donors: List<DonorRow>,
    val nextUp: List<NextProjectRow>,
    val built: List<String>,
)

internal const val NO_PROJECT_LINE = "No town project right now. The Village Chief picks the next one tonight."
internal const val DONATE_NOTE = "Gifts aren't paid back. Your name goes on the plaque: +1 reputation per ₱1,000."

/** The residents [project] brings when it is finished: its size's jump × the size factor, rounded half up. */
internal fun GameState.projectResidents(project: TownProject): Int {
    val size = tunables.government.projects[project]?.size ?: return 0
    val per = when (size) {
        ProjectSize.SMALL -> tunables.smallProjectResidents
        ProjectSize.MEDIUM -> tunables.mediumProjectResidents
        ProjectSize.BIG -> tunables.bigProjectResidents
    }
    return ((2L * per * sizeFactorThirds + 3) / 6).toInt()
}

/** "Opens the quarry" for the road, "Opens the coast" for the pier, else null. */
internal fun TownProject.opensLine(): String? = when (this) {
    TownProject.QUARRY_ROAD -> "Opens the quarry"
    TownProject.FISHING_PIER -> "Opens the coast"
    else -> null
}

/** "More visitors: +2% buyers" for a legacy project (the percent from the town tunables), else null. */
internal fun GameState.legacyOpensLine(project: TownProject): String? =
    legacyVisitorsLine(tunables.government.town.legacyDemandPercent)
        .takeIf { tunables.government.isLegacy(project) }

/** The running project's card, or null when none runs. */
internal fun GameState.projectCard(): ProjectCardUi? {
    val p = projectProgress() ?: return null
    val building = p.doneOn != null
    return ProjectCardUi(
        project = p.project,
        name = p.project.title,
        opens = p.project.opensLine() ?: legacyOpensLine(p.project) ?: "+${projectResidents(p.project)} residents",
        progress = if (building) {
            "Building · done ${GameDate(p.doneOn!!).dayLabel}"
        } else {
            "${pesos(p.funded)} of ${pesos(p.cost)}"
        },
        percent = if (building) 100 else p.percent,
        building = building,
    )
}

/**
 * The bar's line for the phone and the paper (CTL-933): "Road repair: 61% funded", "Road repair: building, 3 days
 * left" (1 day left on its last), or null when no project runs.
 */
internal fun GameState.projectBarLine(): String? {
    val p = projectProgress() ?: return null
    val left = p.buildingDaysLeft
    return when {
        left == null -> "${p.project.title}: ${p.percent}% funded"
        left == 1 -> "${p.project.title}: building, done tonight"
        else -> "${p.project.title}: building, $left days left"
    }
}

/** A refusal of [Action.Donate] / [Action.DonateGoods] as a Disabled reason (the engine's order). */
internal fun Rejection.donateWhy(): String = when (this) {
    Rejection.NoProject -> "No project"
    Rejection.ProjectFullyFunded -> "Fully funded"
    is Rejection.NotEnoughCash -> "Not enough cash"
    is Rejection.NotEnoughGoods -> "Not enough"
    is Rejection.InvalidQuantity -> "Choose an amount"
    is Rejection.NotDonatable -> "Not taken"
    else -> message()
}

/** The largest gift [player] can make now: their cash, at most what the project still needs. */
internal fun GameState.donateMax(player: Player): Long = minOf(player.cash, projectMissing()).coerceAtLeast(0)

/** The Donate tab for [player] with [chosen] pesos (null: [DONATE_DEFAULT]); the amount is kept within 0..max. */
fun GameState.donateUi(player: Player, chosen: Long?): DonateUi {
    val card = projectCard()
    val missing = projectMissing()
    val max = donateMax(player)
    val amount = (chosen ?: DONATE_DEFAULT).coerceIn(0, max)
    // An empty wallet still asks for the default, so the reason says cash is short rather than "Choose an amount".
    val asked = if (max == 0L && missing > 0) minOf(chosen ?: DONATE_DEFAULT, missing).coerceAtLeast(1) else amount
    val refusal = donateRefusal(player, asked)
    val goods = tunables.mining.fundPricePerKg.mapNotNull { (itemId, perKg) ->
        val held = player.inventory.count(itemId)
        if (held <= 0) return@mapNotNull null
        val kg = if (missing > 0) minOf(held, (missing + perKg - 1) / perKg) else held
        val worth = minOf(kg * perKg, missing.takeIf { it > 0 } ?: (kg * perKg))
        val why = donateGoodsRefusal(player, itemId, kg)?.donateWhy()
        GoodsDonationRow(
            itemId = itemId,
            kg = kg,
            label = "Give ${amountOf(itemId, kg)} · worth ${pesos(worth)}",
            enabled = why == null,
            why = why,
        )
    }
    return DonateUi(
        card = card,
        empty = NO_PROJECT_LINE.takeIf { card == null },
        amount = amount,
        max = max,
        missing = missing,
        button = if (refusal == null) "Donate · ${pesos(amount)}" else "Donate",
        enabled = refusal == null,
        why = refusal?.donateWhy(),
        goods = goods,
        note = DONATE_NOTE,
    )
}

/** The chief desk's project sheet for [player]. */
fun GameState.projectSheet(player: Player): ProjectSheetUi {
    val card = projectCard()
    val donors = projectProgress()?.donors.orEmpty().take(TOP_DONORS).map { d ->
        val name = players.firstOrNull { it.id == d.playerId }?.name ?: d.playerId
        DonorRow(
            name = if (d.playerId ==
                player.id
            ) {
                "$name (you)"
            } else {
                name
            },
            pesos = pesos(d.pesos),
            you = d.playerId == player.id,
        )
    }
    return ProjectSheetUi(
        card = card,
        empty = NO_PROJECT_LINE.takeIf { card == null },
        donors = donors,
        nextUp = projectsNext().filter { it in tunables.government.projects }.map {
            NextProjectRow(
                project = it,
                name = it.title,
                cost = pesos(projectCost(it)),
                residents = "+${projectResidents(it)} residents",
                opens = it.opensLine() ?: legacyOpensLine(it),
            )
        },
        built = tunables.government.projectOrder.filter { it in projects }.map { it.title } +
            projects.filter { it !in tunables.government.projectOrder }.map { it.title },
    )
}

/** The thank-you toast: "Thank you! ₱1,000 to the road repair." and "+1 reputation" when it earned one. */
internal fun donationToast(project: TownProject, given: String, reputation: Int): String {
    val thanks = "Thank you! $given to the ${project.title.lowercase()}."
    return if (reputation > 0) "$thanks +$reputation reputation" else thanks
}

/**
 * The morning after a project is finished (CTL-933): the first line says so: the road "The jeep runs to the quarry
 * now.", the pier "Fishing at the coast is open.", the rest "The village grew: +N residents.".
 */
internal fun GameState.projectFinishedLine(project: TownProject): String {
    val what = when (project) {
        TownProject.QUARRY_ROAD -> "The jeep runs to the quarry now."
        TownProject.FISHING_PIER -> "Fishing at the coast is open."
        else -> legacyOpensLine(project)?.let { "$it." } ?: "The village grew: +${projectResidents(project)} residents."
    }
    return "The ${project.title.lowercase()} is finished. $what"
}

/** The morning card with [finished]'s line first (CTL-933), when a project was finished last night. */
internal fun MorningCard.withProjectFinished(state: GameState, finished: TownProject?): MorningCard {
    if (finished == null) return this
    return copy(today = (listOf(state.projectFinishedLine(finished)) + today).take(MORNING_LINES))
}

/** The Village Daily's project news (CTL-933): "The road repair is finished." the morning after, then the bar's line. */
internal fun GameState.projectNews(): List<String> = listOfNotNull(
    lastNight?.projectFinished?.let { "The ${it.title.lowercase()} is finished." },
    projectBarLine(),
)
