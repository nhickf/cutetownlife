package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlinx.serialization.Serializable

/**
 * The reporter's numbers (CTL-941, D-1403): credibility, leads, tips and the paper's pay. One nested group, as the
 * constructor of [Tunables] has few slots left. Pesos are the default price; the pay is inflated like every price
 * ([GameState.storyBasePay]).
 */
@Serializable
data class NewsTunables(
    /** The credibility a new reporter starts with. */
    val startCredibility: Int = 5,
    /** The highest credibility. */
    val maxCredibility: Int = 10,
    /** A player who harvests at least this many kg in a day makes a RECORD_HARVEST lead. */
    val recordHarvestKg: Long = 60,
    /** A reporter's chance (percent) of a TIP lead each night. */
    val tipChancePercent: Int = 15,
    /** The most open leads a reporter holds; the oldest open one is dropped past it. */
    val maxLeads: Int = 5,
    /** A lead can be filed on this many days after the event. */
    val leadDays: Int = 7,
    /** The base pay of a story on page one. */
    val pageOnePesos: Long = 600,
    /** The base pay of a story inside. */
    val insidePesos: Long = 250,
    /** Each point of credibility adds this many percent to the pay. */
    val credibilityBonusPercent: Int = 5,
    /** The credibility bonus never passes this many percent. */
    val maxBonusPercent: Int = 50,
    /** A bold headline pays this percent of the pay. */
    val boldPercent: Int = 120,
    /** The credibility change of a weak bold story (a bold one with a single piece of evidence). */
    val boldWeakCredibility: Int = -2,
    /** The Public Service XP a story that runs earns. */
    val storyXp: Long = 15,
)

/** What a [Lead] is about (CTL-941). */
@Serializable
enum class LeadKind {
    /** A town project started tonight. Subject: the [TownProject] name. Witness: Rosa. */
    PROJECT_STARTED,

    /** A town project was finished tonight. Subject: the [TownProject] name. Witness: Rosa. */
    PROJECT_FINISHED,

    /** A player won tonight's judged festival contest. Subject: the winner's player id. Witness: the organiser. */
    CONTEST_WINNER,

    /** A player harvested at least [NewsTunables.recordHarvestKg] kg today. Subject: their player id. Witness: Pilar. */
    RECORD_HARVEST,

    /** A player married today. Subject: their player id. Witness: Pilar, who officiates. */
    WEDDING,

    /** A villager's tip about their own doing. Subject and witness: the villager's id. */
    TIP,

    /**
     * A skim of a town project (CTL-958). Subject: the official's holder id (a villager or player id); [Lead.project]
     * and [Lead.pesos] name it. Witness: [skimWitness]. Evidence: LEDGER, WITNESS and PHOTO.
     */
    SCANDAL,
}

/** A piece of evidence on a [Lead] (CTL-941). */
@Serializable
enum class Evidence {
    /** The lead's witness said so (talk to them). */
    WITNESS,

    /** The Fund book shows it (project and scandal leads only). */
    LEDGER,

    /** A photo at the Village Hall taken after the skim (CTL-958, scandal leads only; [photoProofRefusal]). */
    PHOTO,
}

/**
 * A story to chase (CTL-941). [id] is unique for its reporter ("lead-N"); [subject] and [witness] per [LeadKind]; [day]
 * the event's day ([GameDate.day]); [expires] the last day it can be filed or noted on; [evidence] what is noted so far;
 * [done] once a story was filed on it.
 */
@Serializable
data class Lead(
    val id: String,
    val kind: LeadKind,
    val subject: String,
    val witness: String,
    val day: Int,
    val expires: Int,
    val evidence: Set<Evidence> = emptySet(),
    val done: Boolean = false,
    /** A SCANDAL lead's project (CTL-958), null for the rest. */
    val project: TownProject? = null,
    /** A SCANDAL lead's pesos skimmed (CTL-958), 0 for the rest. */
    val pesos: Long = 0,
)

/**
 * A player's reporter job ([Player.reporter], CTL-941): [credibility] 0..[NewsTunables.maxCredibility], the [leads]
 * (open and filed, until they expire), the day a story was filed ([storyToday]; one a day) and the number the next
 * lead gets ([nextLead]).
 */
@Serializable
data class Reporter(
    val credibility: Int,
    val leads: List<Lead> = emptyList(),
    val storyToday: Int? = null,
    val nextLead: Int = 1,
)

/** Where a [Story] runs. */
@Serializable
enum class Page { ONE, INSIDE }

/**
 * A story in the paper ([GameState.stories], CTL-941): it runs on [day], from [leadKind] about [subject], filed by
 * player [by], on [page], [bold] or facts only, with [evidence] pieces. [pesos] is what it paid (0 until the night
 * it was filed pays it).
 */
@Serializable
data class Story(
    val day: Int,
    val leadKind: LeadKind,
    val subject: String,
    val by: String,
    val page: Page,
    val bold: Boolean = false,
    val evidence: Int = 0,
    val pesos: Long = 0,
    /** A SCANDAL story's project (CTL-958), null for the rest. */
    val project: TownProject? = null,
)

/** The villager who officiates and sees every harvest and wedding: the engine has no villager positions (CTL-941). */
private const val PILAR = "pilar"

/** Rosa, the Chief, who stands for the town's projects. */
private const val ROSA = "rosa"

/** The reporter's editor. */
const val NORA = "nora"

/** Salt for the tips' own random stream (CTL-941). */
private const val NEWS_STREAM = 0x0E57_5EED

/** Stories are kept this many days (CTL-941). */
private const val STORIES_KEPT_DAYS = 7

/** The tip roll's seed (CTL-941): the world seed, the day and the player only, never the game's shared stream. */
internal fun GameState.newsSeed(day: Int, playerId: String): Int =
    mix(mix(mix(worldSeed, NEWS_STREAM), day), playerId.hashCode())

private fun Reporter.openLead(id: String, today: Int): Lead? =
    leads.firstOrNull { it.id == id && !it.done && it.expires >= today }

/** Why [player] can't take the job from [villager] now, or null (CTL-941, [Action.TakeReporterJob]). */
fun GameState.takeReporterRefusal(player: Player, villager: String): Rejection? = when {
    !player.human -> Rejection.HumansOnly
    villager != NORA || presentVillager(villager) == null -> Rejection.NotHere(villager)
    player.reporter != null -> Rejection.AlreadyReporter
    else -> null
}

/** [Action.TakeReporterJob]: the player becomes a reporter at [NewsTunables.startCredibility]. No clock or stamina. */
internal fun GameState.takeReporterJob(actor: String, villager: String): Outcome {
    takeReporterRefusal(player(actor), villager)?.let { return reject(it) }
    return Outcome(updatePlayer(actor) { it.copy(reporter = Reporter(tunables.news.startCredibility)) })
}

/** [Action.QuitReporterJob]: the job, its leads and credibility go. The stories already filed still run and pay. */
internal fun GameState.quitReporterJob(actor: String): Outcome {
    if (player(actor).reporter == null) return reject(Rejection.NotAReporter)
    return Outcome(updatePlayer(actor) { it.copy(reporter = null) })
}

/**
 * Why [player] can't note [evidence] on [leadId] now, or null (CTL-941, [Action.NoteEvidence]), in order: not a
 * reporter, no open lead (unknown, done or expired), WITNESS from anyone but the lead's witness, LEDGER on a lead that
 * isn't a project's or a scandal's, PHOTO that isn't proof ([photoProofRefusal], CTL-958), the piece is noted already.
 */
fun GameState.noteEvidenceRefusal(
    player: Player,
    leadId: String,
    evidence: Evidence,
    villager: String?,
    photoId: String? = null,
): Rejection? {
    val reporter = player.reporter ?: return Rejection.NotAReporter
    val lead = reporter.openLead(leadId, date.day) ?: return Rejection.NoSuchLead(leadId)
    return when {
        evidence == Evidence.WITNESS && villager != lead.witness -> Rejection.WrongWitness(leadId, lead.witness)

        evidence == Evidence.LEDGER && lead.kind != LeadKind.PROJECT_STARTED &&
            lead.kind != LeadKind.PROJECT_FINISHED && lead.kind != LeadKind.SCANDAL -> Rejection.NotALedgerLead(leadId)

        evidence == Evidence.PHOTO -> photoProofRefusal(player, lead, photoId)
            ?: if (evidence in lead.evidence) Rejection.AlreadyNoted(leadId, evidence) else null

        evidence in lead.evidence -> Rejection.AlreadyNoted(leadId, evidence)

        else -> null
    }
}

/** [Action.NoteEvidence]: one more piece on the lead. No clock or stamina; the screen checks where the player is. */
internal fun GameState.noteEvidence(
    actor: String,
    leadId: String,
    evidence: Evidence,
    villager: String?,
    photoId: String? = null,
): Outcome {
    noteEvidenceRefusal(player(actor), leadId, evidence, villager, photoId)?.let { return reject(it) }
    return Outcome(
        updatePlayer(actor) { player ->
            val reporter = player.reporter!!
            player.copy(
                reporter = reporter.copy(
                    leads = reporter.leads.map {
                        if (it.id ==
                            leadId
                        ) {
                            it.copy(evidence = it.evidence + evidence)
                        } else {
                            it
                        }
                    },
                ),
            )
        },
    )
}

/**
 * Why [player] can't file a story on [leadId] now, or null (CTL-941, [Action.FileStory]), in order: not a reporter,
 * Nora isn't there, no open lead, too little evidence (good news needs one piece, a scandal
 * [DramaTunables.scandalFairPieces], CTL-958; nothing is charged), a story filed today.
 */
fun GameState.fileStoryRefusal(player: Player, leadId: String, villager: String): Rejection? {
    val reporter = player.reporter ?: return Rejection.NotAReporter
    if (villager != NORA || presentVillager(villager) == null) return Rejection.NotHere(villager)
    val lead = reporter.openLead(leadId, date.day) ?: return Rejection.NoSuchLead(leadId)
    val needed = if (lead.kind == LeadKind.SCANDAL) tunables.drama.scandalFairPieces else 1
    return when {
        lead.evidence.size < needed -> Rejection.NotEnoughEvidence(needed, lead.evidence.size)
        reporter.storyToday == date.day -> Rejection.StoryToday
        else -> null
    }
}

/**
 * [Action.FileStory]: the lead is done and a [Story] joins [GameState.stories] for tomorrow's paper, on page one when
 * no other story runs tomorrow, else inside; a scandal always on page one (CTL-958: [scandalFiled] marks it, every
 * reporter's lead on it is done and its hearing is tomorrow night). The pay comes in tonight's CASH_FLOWS
 * ([storiesPaid]). No clock or stamina.
 */
internal fun GameState.fileStory(actor: String, leadId: String, bold: Boolean, villager: String): Outcome {
    fileStoryRefusal(player(actor), leadId, villager)?.let { return reject(it) }
    val tomorrow = date.day + 1
    val lead = player(actor).reporter!!.leads.first { it.id == leadId }
    val scandal = lead.kind == LeadKind.SCANDAL
    val page = if (scandal || stories.none { it.day == tomorrow }) Page.ONE else Page.INSIDE
    val story = Story(tomorrow, lead.kind, lead.subject, actor, page, bold, lead.evidence.size, project = lead.project)
    val filed = updatePlayer(actor) { player ->
        val reporter = player.reporter!!
        player.copy(
            reporter = reporter.copy(
                leads = reporter.leads.map { if (it.id == leadId) it.copy(done = true) else it },
                storyToday = date.day,
            ),
        )
    }
    val withStory = filed.copy(stories = (stories + story).filter { it.day > tomorrow - STORIES_KEPT_DAYS })
    return Outcome(if (scandal) withStory.scandalFiled(lead.project!!, tomorrow, lead.evidence.size) else withStory)
}

/** The page's base pay after inflation (CTL-941): [NewsTunables.pageOnePesos] or [NewsTunables.insidePesos]. */
fun GameState.storyBasePay(page: Page): Long =
    inflated(if (page == Page.ONE) tunables.news.pageOnePesos else tunables.news.insidePesos)

/**
 * What a story pays at [credibility] (CTL-941): [storyBasePay] x min(100 + [NewsTunables.credibilityBonusPercent] x
 * credibility, 100 + [NewsTunables.maxBonusPercent]) / 100, a bold one x [NewsTunables.boldPercent] / 100; one rounding,
 * half up, at the end.
 */
fun GameState.storyPay(page: Page, credibility: Int, bold: Boolean): Long {
    val n = tunables.news
    val bonus = minOf(100 + n.credibilityBonusPercent * credibility, 100 + n.maxBonusPercent)
    val boldPercent = if (bold) n.boldPercent else 100
    return (storyBasePay(page) * bonus * boldPercent + 5_000) / 10_000
}

/**
 * What a scandal story pays at [credibility] (CTL-958): [DramaTunables.scandalPayPercent] of the page-one pay
 * ([storyPay] on [Page.ONE]), rounded half up.
 */
fun GameState.scandalStoryPay(credibility: Int, bold: Boolean): Long =
    roundDiv(storyPay(Page.ONE, credibility, bold) * tunables.drama.scandalPayPercent, 100)

/**
 * The night's pay ([NightStep.CASH_FLOWS], CTL-941): each story that runs tomorrow and hasn't been paid pays its filer
 * [storyPay] at the credibility they have now ([MoneyFlow.STORY_PAY], a faucet; debt first) and
 * [NewsTunables.storyXp] Public Service XP; then the credibility moves: +1, or [NewsTunables.boldWeakCredibility] for a
 * bold story with only one piece of evidence, kept in 0..[NewsTunables.maxCredibility]. Returns the stories as paid
 * (their [Story.pesos] set). A filer who quit meanwhile is paid at credibility 0 and has none to move.
 */
internal fun GameState.storiesPaid(): Pair<GameState, List<Story>> {
    val tomorrow = date.day + 1
    val n = tunables.news
    var state = this
    val paid = mutableListOf<Story>()
    stories.filter { it.day == tomorrow && it.pesos == 0L }.forEach { story ->
        val filer = state.players.firstOrNull { it.id == story.by } ?: return@forEach
        val credibility = filer.reporter?.credibility ?: 0
        val pesos = if (story.leadKind == LeadKind.SCANDAL) {
            state.scandalStoryPay(credibility, story.bold)
        } else {
            state.storyPay(story.page, credibility, story.bold)
        }
        val weak = story.bold && story.evidence <= 1
        val move = if (weak) n.boldWeakCredibility else 1
        state = state.updatePlayer(story.by) { player ->
            val reporter = player.reporter?.let {
                it.copy(credibility = (it.credibility + move).coerceIn(0, n.maxCredibility))
            }
            player.earn(pesos).flow(MoneyFlow.STORY_PAY, pesos)
                .gainBonusXp(tunables, Skill.PUBLIC_SERVICE, n.storyXp)
                .copy(reporter = reporter)
        }
        val ran = story.copy(pesos = pesos)
        state = state.copy(stories = state.stories.map { if (it === story) ran else it })
        paid += ran
    }
    return state to paid
}

/** A lead before it gets its id and days ([days]: how long it stays open, null for [NewsTunables.leadDays]). */
private data class LeadSeed(
    val kind: LeadKind,
    val subject: String,
    val witness: String,
    val days: Int? = null,
    val project: TownProject? = null,
    val pesos: Long = 0,
)

/** Drops what expired, adds [seeds] (ids from [Reporter.nextLead]) and keeps at most [max] open leads, oldest dropped. */
private fun Reporter.withLeads(seeds: List<LeadSeed>, today: Int, n: NewsTunables): Reporter {
    var next = nextLead
    val added = seeds.map { seed ->
        Lead(
            "lead-${next++}",
            seed.kind,
            seed.subject,
            seed.witness,
            today,
            today + (seed.days ?: n.leadDays),
            project = seed.project,
            pesos = seed.pesos,
        )
    }
    var all = leads + added
    var open = all.count { !it.done }
    while (open > n.maxLeads) {
        val oldest = all.first { !it.done }
        all = all - oldest
        open--
    }
    return copy(leads = all, nextLead = next)
}

/**
 * The night's news (CTL-941, [NightStep.NEWS]): every reporter drops leads that ran out ([Lead.expires] before
 * tomorrow) and gets a lead for each of tonight's events: the judged festival [contest]'s winner, each player's
 * record harvest, each wedding held today, then, at [NewsTunables.tipChancePercent] from [newsSeed], a TIP about one
 * present villager. It also moves every player's [Player.harvestMark] to their harvest total. Nothing changes for a
 * world with no reporter (brains never report), and no shared random stream is touched.
 *
 * Witnesses: the engine has no villager positions, so Rosa stands for projects (written by [projectLeadsWritten]), the
 * contest's organiser for its winner and Pilar for harvests and weddings.
 */
internal fun GameState.newsWritten(contest: ContestResult?): GameState {
    val n = tunables.news
    val today = date.day
    val events = buildList {
        contest?.ranking?.firstOrNull()?.let { add(LeadSeed(LeadKind.CONTEST_WINNER, it.playerId, contest.organiser)) }
        players.filter { it.tally.harvestedKg - it.harvestMark >= n.recordHarvestKg }
            .forEach { add(LeadSeed(LeadKind.RECORD_HARVEST, it.id, PILAR)) }
        players.filter { it.spouse?.since == date }.forEach { add(LeadSeed(LeadKind.WEDDING, it.id, PILAR)) }
    }
    val present = Villagers.ALL.filter { it.present }
    return copy(
        players = players.map { player ->
            val marked = player.copy(harvestMark = player.tally.harvestedKg)
            val reporter = player.reporter ?: return@map marked
            val random = SeededRandom(newsSeed(today, player.id))
            val tip = if (random.nextInt(0, 100) < n.tipChancePercent) {
                val villager = present[random.nextInt(0, present.size)].id
                listOf(LeadSeed(LeadKind.TIP, villager, villager))
            } else {
                emptyList()
            }
            val kept = reporter.copy(leads = reporter.leads.filter { it.expires > today })
            marked.copy(reporter = kept.withLeads(events + tip, today, n))
        },
    )
}

/**
 * A witnessed incident is a story tip (CTL-957, D-1404): a TIP lead about [villager] (subject and witness) for every
 * reporter, dated today, with the cap ([NewsTunables.maxLeads]). Nothing changes when nobody is a reporter.
 */
internal fun GameState.tipLeadsWritten(villager: String): GameState {
    if (players.none { it.reporter != null }) return this
    val seeds = listOf(LeadSeed(LeadKind.TIP, villager, villager))
    return copy(
        players = players.map { player ->
            val reporter = player.reporter ?: return@map player
            player.copy(reporter = reporter.withLeads(seeds, date.day, tunables.news))
        },
    )
}

/**
 * Tonight's project news (CTL-941): a lead for each reporter when a town project [finished] or [started] tonight,
 * witness Rosa. Written from TOWN_PROJECT, the night's last step, after [NightStep.NEWS], so it applies the cap
 * ([NewsTunables.maxLeads]) itself; the lead is dated tonight and lasts [NewsTunables.leadDays] days.
 */
internal fun GameState.projectLeadsWritten(started: TownProject?, finished: TownProject?): GameState {
    val seeds = listOfNotNull(
        finished?.let { LeadSeed(LeadKind.PROJECT_FINISHED, it.name, ROSA) },
        started?.let { LeadSeed(LeadKind.PROJECT_STARTED, it.name, ROSA) },
    )
    if (seeds.isEmpty()) return this
    return copy(
        players = players.map { player ->
            val reporter = player.reporter ?: return@map player
            player.copy(reporter = reporter.withLeads(seeds, date.day, tunables.news))
        },
    )
}

/**
 * Tonight's scandal leads (CTL-958): for each skim made today, a [LeadKind.SCANDAL] lead for every reporter (subject the
 * official, witness [Scandal.witness], the project and pesos), open [DramaTunables.scandalLeadDays] days. Written from
 * TOWN_PROJECT, the night's last step, so it applies the cap ([NewsTunables.maxLeads]) itself.
 */
internal fun GameState.scandalLeadsWritten(): GameState {
    val seeds = scandals.filter { it.day == date.day && it.storyOn == null }.map {
        LeadSeed(LeadKind.SCANDAL, it.official.id, it.witness, tunables.drama.scandalLeadDays, it.project, it.pesos)
    }
    if (seeds.isEmpty()) return this
    return copy(
        players = players.map { player ->
            val reporter = player.reporter ?: return@map player
            player.copy(reporter = reporter.withLeads(seeds, date.day, tunables.news))
        },
    )
}
