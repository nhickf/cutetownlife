package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import kotlinx.serialization.Serializable

/**
 * A skim of a town project (CTL-958, D-1404; [ProjectRun.skim]): [by] the Chief, [pesos] out of the Village Fund, on
 * [day] ([GameDate.day]) at [clock] (a player's, during the day; null for an AI Chief's, at night).
 */
@Serializable
data class Skim(val by: Holder, val pesos: Long, val day: Int, val clock: Clock? = null)

/**
 * A skim and what came of it (CTL-958, [GameState.scandals]): [official] took [pesos] from [project] on [day] at
 * [clock] (null: at night), seen by [witness]. Once a story is filed (or Nora runs it) it runs on [storyOn] with
 * [evidence] pieces; the hearing is held the night of [storyOn] ([heard]). A project is skimmed at most once and built
 * once, so [project] names the scandal.
 */
@Serializable
data class Scandal(
    val official: Holder,
    val project: TownProject,
    val pesos: Long,
    val day: Int,
    val clock: Clock? = null,
    val witness: String,
    val storyOn: Int? = null,
    val evidence: Int = 0,
    val heard: Boolean = false,
)

/**
 * A scandal's hearing (CTL-958, [NightSummary.hearing]): the [official], the [project], the [pesos] skimmed and the
 * [fine] paid on top of them ([strong]: the pesos came back too; a fair story claws nothing back, fine 0).
 */
@Serializable
data class HearingResult(
    val official: Holder,
    val project: TownProject,
    val pesos: Long,
    val fine: Long,
    val strong: Boolean,
)

/** Joel, the junkshop's owner, who sees the Hall's back door: the witness when the Treasurer is a player (CTL-958). */
const val JOEL = "joel"

/** Salt of the AI Chief's skim roll (CTL-958): its own stream, never the game's. */
private const val SKIM_STREAM = 0x05C1_A4D2

/** The witness to a skim (CTL-958): the Treasurer when a villager, else Joel. */
fun GameState.skimWitness(): String = (offices.treasurer as? Holder.Villager)?.id ?: JOEL

/**
 * What a skim of [project] takes now (CTL-958): [DramaTunables.skimPercent] of its cost ([projectCost]), rounded to
 * ₱10 (half up), no more than the Village Fund holds.
 */
fun GameState.skimPesos(project: TownProject): Long {
    val share = roundDiv(projectCost(project) * tunables.drama.skimPercent, 1_000) * 10
    return minOf(share, villageFund.coerceAtLeast(0))
}

/** True when an AI official may skim in this world (CTL-958): politics Drama or AI only. */
private fun DramaTunables.aiSkims(): Boolean = politics != Politics.CLEAN

/**
 * Why [player] can't skim now, or null when they can (CTL-958, [Action.SkimProject]), in order: not the Chief, at the
 * quarry, the Hall closed, no project being built, skimmed already, politics not Drama, an empty fund.
 */
fun GameState.skimRefusal(player: Player): Rejection? {
    val g = tunables.government
    val run = townProject
    return when {
        offices.chief != Holder.Player(player.id) -> Rejection.NotChief
        player.mining.atQuarry -> Rejection.NotHere(VILLAGE_HALL_PLACE)
        !g.hallOpen(player.clock) -> Rejection.HallClosed(g.hallOpens, g.hallCloses)
        run == null || !run.building || run.doneOn == null -> Rejection.NoProject
        run.skim != null -> Rejection.AlreadySkimmed
        tunables.drama.politics != Politics.DRAMA -> Rejection.PoliticsClean
        skimPesos(run.project) <= 0 -> Rejection.FundEmpty
        else -> null
    }
}

/**
 * [Action.SkimProject]: the player Chief takes [skimPesos] from the Village Fund into cash ([MoneyFlow.SKIM]); the Fund
 * book shows a [FundLine.PROJECTS] payment by the Chief without a receipt; the project finishes
 * [DramaTunables.skimDelayDays] later. A [Scandal] is kept and tonight every reporter gets its lead. No clock or stamina.
 */
internal fun GameState.skimProject(actor: String): Outcome {
    val player = player(actor)
    skimRefusal(player)?.let { return reject(it) }
    val run = townProject!!
    val pesos = skimPesos(run.project)
    return Outcome(
        skimmed(run, Holder.Player(actor), pesos, player.clock)
            .updatePlayer(actor) { it.earn(pesos).flow(MoneyFlow.SKIM, pesos) },
    )
}

/** [pesos] out of the fund by [by] from [run]: the receipt-less entry, the delay and the [Scandal]. */
private fun GameState.skimmed(run: ProjectRun, by: Holder, pesos: Long, clock: Clock?): GameState {
    val skim = Skim(by, pesos, date.day, clock)
    val scandal = Scandal(by, run.project, pesos, date.day, clock, skimWitness())
    return fundMoved(FundLine.PROJECTS, pesos, by.id, run.project, receipt = false).copy(
        townProject = run.copy(skim = skim, doneOn = run.doneOn!! + tunables.drama.skimDelayDays),
        scandals = scandals + scandal,
    )
}

/** The seed of the AI Chief's skim roll on [project] (CTL-958): the world seed and the project only. */
internal fun GameState.aiSkimSeed(project: TownProject): Int = mix(mix(worldSeed, SKIM_STREAM), project.ordinal)

/**
 * The AI Chief's skim (CTL-958), the night the running project's cost is met: with an AI villager Chief and politics
 * not Clean, at [DramaTunables.aiSkimChancePercent] from [aiSkimSeed], [skimPesos] leave the fund to nobody
 * ([MoneyFlow.SKIM] in no player's flows) and the project finishes [DramaTunables.skimDelayDays] later.
 */
internal fun GameState.aiSkimmed(): GameState {
    val run = townProject ?: return this
    val chief = offices.chief as? Holder.Villager ?: return this
    if (!tunables.drama.aiSkims() || run.skim != null || run.doneOn == null) return this
    val roll = SeededRandom(aiSkimSeed(run.project)).nextInt(0, 100)
    if (roll >= tunables.drama.aiSkimChancePercent) return this
    val pesos = skimPesos(run.project)
    if (pesos <= 0) return this
    return skimmed(run, chief, pesos, clock = null)
}

/**
 * [photoId] as proof of [lead]'s skim (CTL-958), or why not ([Rejection.NotProof]): a SCANDAL lead, a photo in
 * [player]'s album on the Village Hall's room map or in the "Village Hall" place, taken after the skim (a later day, or
 * the same day at or after a daytime skim's clock).
 */
fun GameState.photoProofRefusal(player: Player, lead: Lead, photoId: String?): Rejection? {
    val photo = photoId?.let { player.photo(it) } ?: return Rejection.NotProof(photoId)
    val scandal = scandals.firstOrNull { it.project == lead.project }
    if (lead.kind != LeadKind.SCANDAL || scandal == null) return Rejection.NotProof(photoId)
    val atHall = photo.map == VILLAGE_HALL_PLACE || photo.place == VILLAGE_HALL_NAME
    val after =
        photo.day > scandal.day || (photo.day == scandal.day && scandal.clock != null && photo.clock >= scandal.clock)
    return if (atHall && after) null else Rejection.NotProof(photoId)
}

/** The village map's `places` name of the Village Hall: a photo there counts as proof (CTL-958). */
const val VILLAGE_HALL_NAME = "Village Hall"

/**
 * A scandal's story was filed (CTL-958): the scandal on [project] runs on [runsOn] with [evidence] pieces, and every
 * reporter's open lead on it is done (one story a scandal).
 */
internal fun GameState.scandalFiled(project: TownProject, runsOn: Int, evidence: Int): GameState = copy(
    scandals = scandals.map {
        if (it.project == project && it.storyOn == null) it.copy(storyOn = runsOn, evidence = evidence) else it
    },
    players = players.map { player ->
        val reporter = player.reporter ?: return@map player
        val leads = reporter.leads.map {
            if (it.kind == LeadKind.SCANDAL && it.project == project) it.copy(done = true) else it
        }
        player.copy(reporter = reporter.copy(leads = leads))
    },
)

/**
 * Nora's own stories (CTL-958, in [NightStep.NEWS]): a skim no reporter filed by its lead's last day
 * ([DramaTunables.scandalLeadDays] after it) runs the next morning on page one, by Nora, with
 * [DramaTunables.scandalFairPieces] pieces (fair). Nobody is paid for it.
 */
internal fun GameState.norasScandalStories(): GameState {
    val d = tunables.drama
    val tomorrow = date.day + 1
    return scandals.filter { it.storyOn == null && it.day + d.scandalLeadDays <= date.day }
        .fold(this) { state, scandal ->
            val story = Story(
                day = tomorrow,
                leadKind = LeadKind.SCANDAL,
                subject = scandal.official.id,
                by = NORA,
                page = Page.ONE,
                evidence = d.scandalFairPieces,
                project = scandal.project,
            )
            state.copy(stories = state.stories + story).scandalFiled(scandal.project, tomorrow, d.scandalFairPieces)
        }
}

/** [player]'s stall buyers in percent on [day] (CTL-958): [DramaTunables.scandalDemandPercent] after a hearing. */
fun Player.scandalBuyerPercent(t: Tunables, day: Int): Int =
    if (scandalUntil != null && day <= scandalUntil) t.drama.scandalDemandPercent else 100

/** True when [holder], an AI villager, was caught [DramaTunables.aiCaughtLimit] times: no more running or sitting. */
fun GameState.caughtOut(holder: Holder): Boolean =
    holder is Holder.Villager && (offices.caught[holder.id] ?: 0) >= tunables.drama.aiCaughtLimit

/**
 * Tonight's hearings (CTL-958, in [NightStep.COUNCIL]): each scandal whose story ran today. Strong
 * ([DramaTunables.scandalStrongPieces] pieces): the official pays back the pesos plus [DramaTunables.finePercent] into
 * the fund ([FundLine.FINES]); a player from cash, the rest as debt ([MoneyFlow.FINE]); an AI official's comes from
 * nowhere. Fair: nothing back. Either way a player official loses [DramaTunables.scandalReputation] (not below 0), sells
 * to fewer buyers until [Player.scandalUntil] and, while Chief, faces a recall that opens tonight (unless one is open);
 * an AI official is caught once more ([Offices.caught]).
 */
internal fun GameState.hearingsHeld(): Pair<GameState, List<HearingResult>> {
    val d = tunables.drama
    val g = tunables.government
    val today = date.day
    val results = mutableListOf<HearingResult>()
    var state = this
    scandals.filter { it.storyOn == today && !it.heard }.forEach { scandal ->
        val strong = scandal.evidence >= d.scandalStrongPieces
        val fine = if (strong) roundDiv(scandal.pesos * d.finePercent, 100) else 0L
        val owed = if (strong) scandal.pesos + fine else 0L
        val official = scandal.official
        state = state.fundMoved(FundLine.FINES, owed, official.id, scandal.project)
        when (official) {
            is Holder.Player -> if (state.players.any { it.id == official.id }) {
                state = state.updatePlayer(official.id) {
                    val paid = if (owed > 0) it.charge(owed, unpaidRent = false).flow(MoneyFlow.FINE, -owed) else it
                    paid.copy(
                        reputation = (it.reputation - d.scandalReputation).coerceAtLeast(0),
                        scandalUntil = today + d.scandalSalesDays,
                    )
                }
                if (state.offices.chief == official && state.recall == null) {
                    val open = Recall(chief = official.id, opened = today, closesOn = today + g.recallDays)
                    state = state.copy(recall = open, recallAskers = emptyList())
                }
            }

            is Holder.Villager -> {
                val caught = state.offices.caught
                state = state.copy(
                    offices = state.offices.copy(caught = caught + (official.id to (caught[official.id] ?: 0) + 1)),
                )
            }
        }
        state = state.copy(scandals = state.scandals.map { if (it == scandal) it.copy(heard = true) else it })
        results += HearingResult(official, scandal.project, scandal.pesos, fine, strong)
    }
    return state to results
}
