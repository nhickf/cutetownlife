package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * One town project's terms (CTL-932, [GovernmentTunables.projects]): it costs [costPesos] (after inflation, [projectCost]),
 * its population jump is [size] ([completeProject]) and the builders take [buildDays] nights once it is funded.
 */
@Serializable
data class ProjectSpec(
    val costPesos: Long,
    val size: ProjectSize,
    val buildDays: Int,
    /** A legacy project (CTL-995 counts them toward a City; CTL-997 adds the rows). */
    val legacy: Boolean = false,
    /** The level the project opens at (CTL-1024): a City project ([TownLevel.CITY]) only at City level. */
    val townLevel: TownLevel = TownLevel.VILLAGE,
)

/**
 * The village government's numbers ([Tunables.government], CTL-932; DECISIONS 2026-12-09). The AI Chief
 * ([aiChiefBuilds]) starts the next unbuilt project of [projectOrder] when none runs and each night moves what the
 * Village Fund holds above [fundReservePesos] into it; [projects] are each one's terms. A donor gains one reputation
 * per [donationReputationPesos] given to a project, counted on their running total for it. Offices and elections
 * (CTL-936, DECISIONS 2026-12-09): the starting holders, the chief desk's and the polls' hours, who may run, the
 * villagers' vote scores and the Sunday honoraria. The public posts (CTL-967): who may apply, the shifts' starts and pay.
 */
@Serializable
data class GovernmentTunables(
    val projects: Map<TownProject, ProjectSpec> = DEFAULT_PROJECTS,
    val projectOrder: List<TownProject> = TownProject.entries.toList(),
    val fundReservePesos: Long = 3_000,
    val aiChiefBuilds: Boolean = true,
    val donationReputationPesos: Long = 1_000,
    /** Council seats on a Village (CTL-936, D-1401). */
    val councilSeats: Int = 3,
    /** A new world's Chief (CTL-936): a villager id. */
    val startingChief: String = "rosa",
    /** A new world's councilors, in seat order (CTL-936): villager ids. */
    val startingCouncil: List<String> = listOf("ben", "iris", "dante"),
    /** The chief desk's hours for filing (CTL-936): from [hallOpens] up to [hallCloses]. */
    val hallOpens: Clock = Clock.at(8, 0),
    val hallCloses: Clock = Clock.at(17, 0),
    /** Days in the village, today included, before a player may file (CTL-936). */
    val daysToRun: Int = 30,
    /** Filing closes after this day of the term's last season (CTL-936: Cool 14). */
    val filingCloseDay: Int = 14,
    /** The polls on voting day (CTL-936): from [pollsOpen] up to [pollsClose]. */
    val pollsOpen: Clock = Clock.at(6, 0),
    val pollsClose: Clock = Clock.at(18, 0),
    /** A villager's vote adds a roll 0..[voteNoise] to each candidate's score (CTL-936). */
    val voteNoise: Int = 10,
    /** A player's score gains this when its promise was built during the term (CTL-936). */
    val promiseBonus: Int = 10,
    /** An AI Chief's score (CTL-936). */
    val aiChiefScore: Int = 40,
    /** An AI councilor's score (CTL-936). */
    val aiCouncilScore: Int = 20,
    /** A player Chief's honorarium each Sunday night, out of the fund (CTL-936). */
    val chiefHonorariumPesos: Long = 700,
    /** A player councilor's honorarium each Sunday night, out of the fund (CTL-936). */
    val councilorHonorariumPesos: Long = 400,
    /** A rate moves in steps of this many percent (CTL-938, D-1402). */
    val rateStepPercent: Int = 10,
    /** The lowest a rate goes, in percent of its default (CTL-938). */
    val rateMinPercent: Int = 80,
    /** The highest a rate goes, in percent of its default (CTL-938). */
    val rateMaxPercent: Int = 120,
    /** An AI councilor votes yes on a project while the last night's prosperity is at least this (CTL-938). */
    val aiYesProsperity: Int = 40,
    /** An AI councilor votes yes on a raise while the Village Fund holds less than this, on a cut while it holds at least (CTL-938). */
    val aiRaiseBelowFund: Long = 5_000,
    /** A player Chief's reputation falls this much for each step a passed rate is raised, and rises as much for a cut (CTL-938). */
    val rateReputationPerStep: Int = 1,
    /** The most the council may set the fiesta budget to, a festival (CTL-947, D-1402). */
    val fiestaBudgetMaxPesos: Long = 5_000,
    /** The fiesta budget moves in steps of this many pesos (CTL-947). */
    val fiestaBudgetStepPesos: Long = 500,
    /** A festival's demand gains this many percent points per [fiestaBudgetStepPesos] the Fund actually paid (CTL-947). */
    val fiestaDemandPercentPer500: Int = 1,
    /** A new world's Treasurer (CTL-947): a villager id, the cooperative's clerk. */
    val startingTreasurer: String = "carmen",
    /** A player needs at least this reputation to be named Treasurer (CTL-947). */
    val treasurerMinReputation: Int = 5,
    /** A player Treasurer's salary each Sunday night, out of the fund after the councilors' honoraria (CTL-947). */
    val treasurerSalaryPesos: Long = 300,
    /** Distinct players who must ask before a recall of the player Chief opens (CTL-947). */
    val recallAskers: Int = 3,
    /** A recall's votes stay open this many days after it opens; it closes that night (CTL-947). */
    val recallDays: Int = 7,
    /** A player needs at least this reputation to apply for a public post (CTL-967, D-1401). */
    val postMinReputation: Int = 5,
    /** A post shift's pay before the wage index, out of the Village Fund (CTL-967). */
    val postShiftPesos: Long = 300,
    /** Every this many post shifts a player gains 1 reputation (CTL-967). */
    val postReputationShifts: Int = 5,
    /** The posts' shift start times (CTL-967): the Watch patrol at 18:00, the health desk at 08:00 or 13:00. */
    val postShiftStarts: Map<Job, List<Clock>> = mapOf(
        Job.WATCH_PATROL to listOf(Clock.at(18, 0)),
        Job.HEALTH_DESK to listOf(Clock.at(8, 0), Clock.at(13, 0)),
    ),
    /** The growing town's numbers (CTL-994 on): ranks, and later levels, growth pace, legacy and the fair. */
    val town: TownTunables = TownTunables(),
) {
    companion object {
        /**
         * The late game's legacy projects (CTL-997, D-1504), cheapest first: open from Town and year 2 ([legacyOpen]),
         * each built one adds [TownTunables.legacyDemandPercent] to every day's demand.
         */
        val LEGACY_PROJECTS: Map<TownProject, ProjectSpec> = mapOf(
            TownProject.CENTRAL_PARK to ProjectSpec(200_000, ProjectSize.BIG, 14, legacy = true),
            TownProject.OWN_FESTIVAL to ProjectSpec(250_000, ProjectSize.BIG, 14, legacy = true),
            TownProject.FOUNDERS_STATUE to ProjectSpec(300_000, ProjectSize.BIG, 14, legacy = true),
            TownProject.SPORTS_COURT to ProjectSpec(400_000, ProjectSize.BIG, 14, legacy = true),
            TownProject.BEACH_RESORT to ProjectSpec(1_000_000, ProjectSize.BIG, 14, legacy = true),
        )

        /**
         * The City's projects (CTL-1024, D-1504: growing pains), open only at City level ([projectOpen]): the new
         * terminal (traffic), the waste facility (pollution) and affordable housing (rising costs).
         */
        val CITY_PROJECTS: Map<TownProject, ProjectSpec> = mapOf(
            TownProject.NEW_TERMINAL to ProjectSpec(150_000, ProjectSize.BIG, 14, townLevel = TownLevel.CITY),
            TownProject.WASTE_FACILITY to ProjectSpec(120_000, ProjectSize.BIG, 14, townLevel = TownLevel.CITY),
            TownProject.AFFORDABLE_HOUSING to ProjectSpec(200_000, ProjectSize.BIG, 14, townLevel = TownLevel.CITY),
        )

        /** The Village level's list (Town projects, decided; PO 2026-12-09: the road priced small, its jump medium). */
        val DEFAULT_PROJECTS: Map<TownProject, ProjectSpec> = mapOf(
            TownProject.QUARRY_ROAD to ProjectSpec(15_000, ProjectSize.MEDIUM, 7),
            TownProject.WAITING_SHED to ProjectSpec(15_000, ProjectSize.SMALL, 5),
            TownProject.FISHING_PIER to ProjectSpec(40_000, ProjectSize.MEDIUM, 10),
            TownProject.BASKETBALL_COURT to ProjectSpec(15_000, ProjectSize.SMALL, 5),
            TownProject.COVERED_MARKET to ProjectSpec(40_000, ProjectSize.MEDIUM, 10),
            TownProject.HEALTH_CENTER to ProjectSpec(100_000, ProjectSize.BIG, 14),
            TownProject.PUBLIC_SCHOOL to ProjectSpec(100_000, ProjectSize.BIG, 14),
        ) + LEGACY_PROJECTS + CITY_PROJECTS
    }
}

/**
 * The town project being funded or built (CTL-932, [GameState.townProject]): [funded] pesos so far (they never go
 * down), [donors] player id -> pesos given (money and goods' value), started on the night of [startedOn]. Once funded,
 * the builders work from the morning of [buildingFrom] and finish on the night of [doneOn]
 * ([buildingFrom] + buildDays − 1); both null while funding.
 */
@Serializable
data class ProjectRun(
    val project: TownProject,
    val funded: Long = 0,
    val donors: Map<String, Long> = emptyMap(),
    val startedOn: Int,
    val buildingFrom: Int? = null,
    val doneOn: Int? = null,
    /** The skim taken from it (CTL-958, once a project), or null. */
    val skim: Skim? = null,
) {
    /** True once the cost is met and the builders are on it (or start tomorrow). */
    val building: Boolean get() = buildingFrom != null
}

/** One donor's total to the running project, for the screens ([ProjectProgress.donors]). */
@Serializable
data class ProjectDonor(val playerId: String, val pesos: Long)

/**
 * The running project as the screens show it (CTL-932, [projectProgress]): [funded] of [cost] ([percent], rounded
 * down), [buildingDaysLeft] the nights of building left counting tonight (null while funding), [doneOn] the night it
 * is finished, and the [donors] by amount, the biggest first (ties by player id).
 */
data class ProjectProgress(
    val project: TownProject,
    val funded: Long,
    val cost: Long,
    val percent: Int,
    val buildingDaysLeft: Int?,
    val doneOn: Int?,
    val donors: List<ProjectDonor>,
)

/** [project]'s cost today: its [ProjectSpec.costPesos] after inflation ([inflated]). */
fun GameState.projectCost(project: TownProject): Long =
    inflated(tunables.government.projects.getValue(project).costPesos)

/** The pesos the running project still needs (0 without one, or once it is funded). */
fun GameState.projectMissing(): Long {
    val run = townProject ?: return 0
    if (run.building) return 0
    return (projectCost(run.project) - run.funded).coerceAtLeast(0)
}

/**
 * The projects of [GovernmentTunables.projectOrder] not built yet and not running, in the AI Chief's order; legacy ones
 * only while [legacyOpen] (CTL-997).
 */
fun GameState.projectsNext(): List<TownProject> =
    tunables.government.projectOrder.filter { it !in projects && it != townProject?.project && projectOpen(it) }

/** True from Town level and the year [TownTunables.legacyFromYear] on (CTL-997): the legacy projects may be picked. */
fun GameState.legacyOpen(): Boolean =
    townLevel >= TownLevel.TOWN && date.year >= tunables.government.town.legacyFromYear

/** True when [project] is a legacy project (CTL-997, [ProjectSpec.legacy]). */
fun GovernmentTunables.isLegacy(project: TownProject): Boolean = projects[project]?.legacy == true

/**
 * True when [project] may be picked now: any village project, a legacy one only while [legacyOpen] (CTL-997), a City one
 * only at its level (CTL-1024, [ProjectSpec.townLevel]).
 */
fun GameState.projectOpen(project: TownProject): Boolean = (!tunables.government.isLegacy(project) || legacyOpen()) &&
    townLevel >= (tunables.government.projects[project]?.townLevel ?: TownLevel.VILLAGE)

/**
 * The day's demand from the legacy projects built (CTL-997): 100 + [TownTunables.legacyDemandPercent] a project, or null
 * with none (so worlds without one are unchanged); [demandMultiplierPercent] multiplies it in, inside the cap.
 */
fun GameState.legacyDemandPercent(): Int? {
    val built = legacyProjectsBuilt()
    return if (built <= 0) null else 100 + built * tunables.government.town.legacyDemandPercent
}

/** The running project for the screens, or null when none runs. */
fun GameState.projectProgress(): ProjectProgress? {
    val run = townProject ?: return null
    val cost = projectCost(run.project)
    val funded = if (run.building) maxOf(run.funded, cost) else run.funded
    return ProjectProgress(
        project = run.project,
        funded = funded,
        cost = cost,
        percent = if (cost <= 0) 100 else (funded * 100 / cost).coerceAtMost(100).toInt(),
        buildingDaysLeft = run.doneOn?.let { (it - date.day + 1).coerceAtLeast(0) },
        doneOn = run.doneOn,
        donors = run.donors.map { ProjectDonor(it.key, it.value) }
            .sortedWith(compareByDescending<ProjectDonor> { it.pesos }.thenBy { it.playerId }),
    )
}

/** Why [player] can't donate [pesos] now, or null when they can (CTL-932, [Action.Donate]). */
fun GameState.donateRefusal(player: Player, pesos: Long): Rejection? {
    val missing = projectMissing()
    return when {
        townProject == null -> Rejection.NoProject

        missing <= 0 -> Rejection.ProjectFullyFunded

        pesos <= 0 -> Rejection.InvalidQuantity(pesos)

        player.cash < minOf(pesos, missing) ->
            Rejection.NotEnoughCash(needed = minOf(pesos, missing), available = player.cash)

        else -> null
    }
}

/**
 * Why [player] can't give [kg] of [itemId] now, or null when they can (CTL-932, [Action.DonateGoods]): stone and
 * gravel only ([MiningTunables.fundPricePerKg]).
 */
fun GameState.donateGoodsRefusal(player: Player, itemId: String, kg: Long): Rejection? {
    val held = player.inventory.count(itemId)
    return when {
        itemId !in tunables.mining.fundPricePerKg -> Rejection.NotDonatable(itemId)
        townProject == null -> Rejection.NoProject
        projectMissing() <= 0 -> Rejection.ProjectFullyFunded
        kg <= 0 -> Rejection.InvalidQuantity(kg)
        held < minOf(kg, donatedKg(itemId, kg)) -> Rejection.NotEnoughGoods(itemId, held)
        else -> null
    }
}

/** The kg of [kg] offered that the project takes: no more than covers what it still needs (rounded up). */
private fun GameState.donatedKg(itemId: String, kg: Long): Long {
    val perKg = tunables.mining.fundPricePerKg.getValue(itemId)
    val missing = projectMissing()
    return minOf(kg, (missing + perKg - 1) / perKg)
}

/**
 * [Action.Donate]: [pesos] (at most what the project still needs) from cash into the running project
 * ([MoneyFlow.DONATION]); the donor's total grows and so does their reputation, one per
 * [GovernmentTunables.donationReputationPesos] of that total. No clock or stamina.
 */
internal fun GameState.donate(actor: String, pesos: Long): Outcome {
    donateRefusal(player(actor), pesos)?.let { return reject(it) }
    val given = minOf(pesos, projectMissing())
    return Outcome(
        withDonation(actor, given).updatePlayer(actor) {
            it.copy(cash = it.cash - given).flow(MoneyFlow.DONATION, -given)
        },
    )
}

/**
 * [Action.DonateGoods]: [kg] of stone or gravel (no more than covers what the project still needs, rounded up) leave
 * the bag, oldest first; their value at [MiningTunables.fundPricePerKg] (at most what is missing) joins the project
 * and the donor's total like money. Goods aren't money: no [MoneyFlow]. No clock or stamina.
 */
internal fun GameState.donateGoods(actor: String, itemId: String, kg: Long): Outcome {
    donateGoodsRefusal(player(actor), itemId, kg)?.let { return reject(it) }
    val taken = donatedKg(itemId, kg)
    val value = minOf(taken * tunables.mining.fundPricePerKg.getValue(itemId), projectMissing())
    return Outcome(
        withDonation(actor, value).updatePlayer(actor) { it.copy(inventory = it.inventory.take(itemId, taken).first) },
    )
}

/** [pesos] into the running project from [actor]: its total and the reputation it earns. */
private fun GameState.withDonation(actor: String, pesos: Long): GameState {
    val run = townProject!!
    val before = run.donors[actor] ?: 0L
    val after = before + pesos
    val step = tunables.government.donationReputationPesos.coerceAtLeast(1)
    val points = (after / step - before / step).toInt()
    return copy(townProject = run.copy(funded = run.funded + pesos, donors = run.donors + (actor to after)))
        .donationBooked(actor, pesos, run.project)
        .updatePlayer(actor) { it.copy(reputation = it.reputation + points) }
}

/** What tonight's [NightStep.TOWN_PROJECT] did, for the notices and the summary. */
internal data class ProjectNight(
    val state: GameState,
    val started: TownProject? = null,
    val funded: ProjectRun? = null,
    val finished: TownProject? = null,
    /** The project the AI Chief put to the council tonight, voted tomorrow night (CTL-938), or null. */
    val proposed: TownProject? = null,
)

/**
 * The town project's night (CTL-932) on the night of [GameState.date]: a project built tonight opens
 * ([build], [completeProject]) and the next one waits for tomorrow night; else, with none running and
 * [GovernmentTunables.aiChiefBuilds], the next unbuilt one of [GovernmentTunables.projectOrder] starts. A project
 * being funded takes what the Village Fund holds above [GovernmentTunables.fundReservePesos], up to its cost; once its
 * cost is met the builders start tomorrow.
 */
internal fun GameState.projectOvernight(): ProjectNight {
    val g = tunables.government
    val today = date.day
    val running = townProject
    if (running?.doneOn != null && today >= running.doneOn) {
        val spec = g.projects.getValue(running.project)
        val donors = if (spec.legacy) {
            legacyDonors + (
                running.project to running.donors.map { ProjectDonor(it.key, it.value) }
                    .sortedWith(compareByDescending<ProjectDonor> { it.pesos }.thenBy { it.playerId })
                )
        } else {
            legacyDonors
        }
        val built = build(running.project).completeProject(spec.size).copy(townProject = null, legacyDonors = donors)
        // The AI Chief puts the next one to a council with a player on it the night this one finishes (CTL-938).
        val asked = built.aiChiefProposal()
        val project = (asked?.proposal?.change as? Change.NextProject)?.project
        return ProjectNight(asked ?: built, finished = running.project, proposed = project)
    }
    var state = this
    var started: TownProject? = null
    if (running == null) {
        // A project the council chose starts whatever the AI Chief does; the AI order needs [aiChiefBuilds].
        val next = if (chosenProject != null) {
            nextToStart()
        } else if (g.aiChiefBuilds) {
            nextToStart()
        } else {
            null
        }
        next ?: return ProjectNight(this)
        // With a player on the council the AI Chief proposes it and the council votes tomorrow night (CTL-938).
        if (chosenProject == null && aiChiefMustAsk()) {
            if (proposal != null) return ProjectNight(this)
            val proposed = aiChiefProposal() ?: return ProjectNight(this)
            return ProjectNight(proposed, proposed = next)
        }
        started = next
        state = state.copy(
            townProject = ProjectRun(project = next, startedOn = today),
            chosenProject = null,
            skippedOnce = emptySet(),
        )
    }
    val run = state.townProject!!
    if (run.building) return ProjectNight(state, started = started)
    val cost = state.projectCost(run.project)
    val moved = minOf(state.villageFund - g.fundReservePesos, cost - run.funded).coerceAtLeast(0)
    var funding = run.copy(funded = run.funded + moved)
    val metTonight = funding.funded >= cost
    if (metTonight) {
        val from = today + 1
        funding = funding.copy(buildingFrom = from, doneOn = from + g.projects.getValue(run.project).buildDays - 1)
    }
    var next = state.fundMoved(FundLine.PROJECTS, moved, FundBook.VILLAGE, run.project).copy(townProject = funding)
    // The night its cost is met an AI Chief may skim it (CTL-958): the project then finishes later.
    if (metTonight) next = next.aiSkimmed()
    return ProjectNight(next, started = started, funded = if (metTonight) next.townProject else null)
}

/** True when the Chief is an AI villager, a player holds a council seat and the AI Chief builds (CTL-938): it asks first. */
private fun GameState.aiChiefMustAsk(): Boolean =
    tunables.government.aiChiefBuilds && offices.chief is Holder.Villager && offices.council.any { it is Holder.Player }

/**
 * The AI Chief's proposal (CTL-938): the next project to start put to the council, voted tomorrow night, or null when it
 * need not ask (it starts directly), a proposal is open already, a council chose one, or no project is left. A list where
 * every unbuilt project was turned down once starts over.
 */
private fun GameState.aiChiefProposal(): GameState? {
    if (!aiChiefMustAsk() || proposal != null || chosenProject != null) return null
    val next = nextToStart() ?: return null
    val open = Proposal(nextProposalId, Change.NextProject(next), by = offices.chief.id, day = date.day + 1)
    val fresh = if (skippedOnce.containsAll(
            tunables.government.projectOrder.filter {
                it !in projects && projectOpen(it)
            },
        )
    ) {
        emptySet()
    } else {
        skippedOnce
    }
    return copy(proposal = open, nextProposalId = nextProposalId + 1, skippedOnce = fresh)
}
