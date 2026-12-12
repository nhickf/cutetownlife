package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * CTL-967: the Village Watch and Health Worker posts: applying and its refusals, leaving, the shifts' times and the
 * shared cap, pay from the Village Fund (a short Fund, the Fund line and entry), Public Service XP, reputation every 5
 * shifts, the theft and sickness guards, the self-cure, the summary's flags, and save 57.
 */
class PostsTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.at(clock: Clock, id: String = "p1") = withPlayer(id) { it.copy(clock = clock) }

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action, id: String = "p1"): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    /** Every player still up goes to bed; the night runs when the last one does. */
    private fun GameState.night(): GameState =
        players.filter { it.bedtime == null }.map { it.id }.fold(this) { s, id -> s.act(Action.Sleep, id) }

    private fun GameState.mine(): PlayerNight = lastNight!!.players.first { it.playerId == "p1" }

    /**
     * A calm farmer on [day] (40: Rainy 12, a Friday) at [clock] with reputation [reputation], ₱1,000 and an empty bag,
     * a Village Fund of [fund] (book opened at it), the AI Chief off, every incident chance 0 unless set, and a second
     * human "p2" when [second].
     */
    private fun world(
        day: Int = 40,
        clock: Clock = Clock.at(9, 0),
        reputation: Int = 5,
        fund: Long = 5_000,
        second: Boolean = false,
        theft: Int = 0,
        sick: Int = 0,
    ): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val base = farmer.copy(
            date = GameDate(day),
            forecast = emptyList(),
            villageFund = fund,
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
                drama = DramaTunables(
                    theftChancePercent = theft,
                    sickChancePercent = sick,
                    sickSkippedMealsPercent = 0,
                    fireChancePercent = 0,
                    fireDryPercent = 0,
                    fireCookedPercent = 0,
                ),
            ),
        ).withPlayer {
            it.copy(plots = emptyList(), clock = clock, cash = 1_000, reputation = reputation, inventory = Inventory())
        }
        val withTwo = if (second) base.copy(players = base.players + base.p().copy(id = "p2", name = "Two")) else base
        return withTwo.copy(fundBook = FundBook.opened(fund, GameDate(day)))
    }

    @Test
    fun theNumbers() {
        val g = Balance.DEFAULT.government
        assertEquals(5, g.postMinReputation)
        assertEquals(300L, g.postShiftPesos)
        assertEquals(5, g.postReputationShifts)
        assertEquals(listOf(Clock.at(18, 0)), g.postShiftStarts[Job.WATCH_PATROL])
        assertEquals(listOf(Clock.at(8, 0), Clock.at(13, 0)), g.postShiftStarts[Job.HEALTH_DESK])
        assertEquals(Job.WATCH_PATROL, Post.WATCH.job)
        assertEquals(Post.HEALTH_WORKER, Job.HEALTH_DESK.post)
        assertNull(Job.PORTER.post)
        // The brains' list of shifts holds no post's shift.
        assertFalse(Job.WATCH_PATROL in Balance.DEFAULT.shiftStarts)
        assertFalse(Job.HEALTH_DESK in Balance.DEFAULT.shiftStarts)
        assertEquals(
            Balance.DEFAULT.shiftStarts.keys,
            Job.entries.filter {
                it.post == null && it.townLevel == null
            }.toSet(),
        )
    }

    @Test
    fun applyingAndItsRefusals() {
        val s = world()
        val applied = s.act(Action.ApplyForPost(Post.WATCH))
        assertEquals(Post.WATCH, applied.p().post)
        // Free: no clock, no stamina.
        assertEquals(s.p().clock, applied.p().clock)
        assertEquals(s.p().stamina, applied.p().stamina)
        val apply = Action.ApplyForPost(Post.HEALTH_WORKER)
        assertEquals(Rejection.HumansOnly, s.withPlayer { it.copy(human = false) }.refused(apply))
        assertEquals(
            Rejection.NotHere(VILLAGE_HALL_PLACE),
            s.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }.refused(apply),
        )
        val closed = Rejection.HallClosed(Clock.at(8, 0), Clock.at(17, 0))
        assertEquals(closed, s.at(Clock.at(7, 59)).refused(apply))
        assertEquals(closed, s.at(Clock.at(17, 0)).refused(apply))
        assertNull(s.at(Clock.at(8, 0)).refused(apply))
        assertEquals(Rejection.ReputationTooLow(5, 4), world(reputation = 4).refused(apply))
        // One post a player, the same or the other.
        assertEquals(Rejection.HasPost(Post.WATCH), applied.refused(apply))
        assertEquals(Rejection.HasPost(Post.WATCH), applied.refused(Action.ApplyForPost(Post.WATCH)))
    }

    @Test
    fun anyNumberHoldTheSamePost() {
        val both = world(second = true).act(Action.ApplyForPost(Post.WATCH)).act(Action.ApplyForPost(Post.WATCH), "p2")
        assertEquals(listOf("p1", "p2"), both.postHolders(Post.WATCH).map { it.id })
    }

    @Test
    fun leavingAPost() {
        val s = world()
        assertEquals(Rejection.NoPost, s.refused(Action.LeavePost))
        val held = s.act(Action.ApplyForPost(Post.HEALTH_WORKER)).withPlayer { it.copy(postShifts = 3) }
        // Any time, anywhere: the Hall closed and at the quarry.
        val away = held.at(Clock.at(22, 0)).withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }
        val left = away.act(Action.LeavePost)
        assertNull(left.p().post)
        assertEquals(3, left.p().postShifts)
        assertEquals(away.p().clock, left.p().clock)
        // Then a post again.
        assertEquals(
            Post.WATCH,
            left.withPlayer { it.copy(mining = it.mining.copy(atQuarry = false)) }
                .at(Clock.at(9, 0)).act(Action.ApplyForPost(Post.WATCH)).p().post,
        )
    }

    @Test
    fun aPostShiftNeedsThePostAndItsTimes() {
        val s = world()
        assertEquals(
            Rejection.NotYourPost(Post.WATCH),
            s.at(Clock.at(18, 0)).refused(Action.WorkShift(Job.WATCH_PATROL)),
        )
        val watch = s.act(Action.ApplyForPost(Post.WATCH))
        assertEquals(
            Rejection.NotYourPost(Post.HEALTH_WORKER),
            watch.at(Clock.at(8, 0)).refused(Action.WorkShift(Job.HEALTH_DESK)),
        )
        assertEquals(
            Rejection.NotAStartTime(Job.WATCH_PATROL, Clock.at(17, 0)),
            watch.at(Clock.at(17, 0)).refused(Action.WorkShift(Job.WATCH_PATROL)),
        )
        val patrolled = watch.at(Clock.at(18, 0)).act(Action.WorkShift(Job.WATCH_PATROL))
        // A normal shift: 4 hours and 25 stamina.
        assertEquals(Clock.at(22, 0), patrolled.p().clock)
        assertEquals(watch.p().stamina - 25, patrolled.p().stamina)
        assertEquals(1, patrolled.p().shiftsToday)
        assertEquals(0, patrolled.p().wagesDue)
        assertEquals(300, patrolled.p().postPayDue)
        assertTrue(patrolled.postWorked(Post.WATCH))

        val desk = s.act(Action.ApplyForPost(Post.HEALTH_WORKER))
        assertEquals(
            Rejection.NotAStartTime(Job.HEALTH_DESK, Clock.at(9, 0)),
            desk.refused(Action.WorkShift(Job.HEALTH_DESK)),
        )
        val morning = desk.at(Clock.at(8, 0)).act(Action.WorkShift(Job.HEALTH_DESK))
        assertEquals(Clock.at(12, 0), morning.p().clock)
        val afternoon = morning.at(Clock.at(13, 0)).act(Action.WorkShift(Job.HEALTH_DESK))
        assertEquals(600, afternoon.p().postPayDue)
        assertEquals(2, afternoon.p().shiftsToday)
    }

    @Test
    fun theTwoShiftsCapIsSharedWithSideJobs() {
        // Apply needs the Hall's hours: the porter's shift first, then apply, then the desk.
        val porter = world(clock = Clock.at(5, 0)).act(Action.WorkShift(Job.PORTER))
        assertEquals(Clock.at(9, 0), porter.p().clock)
        val two = porter.act(Action.ApplyForPost(Post.HEALTH_WORKER)).at(Clock.at(13, 0))
            .act(Action.WorkShift(Job.HEALTH_DESK))
        assertEquals(2, two.p().shiftsToday)
        assertEquals(Rejection.ShiftLimitReached(2), two.at(Clock.at(14, 0)).refused(Action.WorkShift(Job.DELIVERY)))
    }

    @Test
    fun thePayComesOutOfTheFundAfterTheHonoraria() {
        val s = world().act(Action.ApplyForPost(Post.WATCH)).at(Clock.at(18, 0)).act(Action.WorkShift(Job.WATCH_PATROL))
        val after = s.night()
        assertEquals(1_000 + 300, after.p().cash)
        assertEquals(0, after.p().postPayDue)
        assertEquals(300, after.mine().postPay)
        assertEquals(300, after.mine().flows[MoneyFlow.HONORARIUM])
        assertNull(after.mine().flows[MoneyFlow.SALARY])
        assertEquals(300, after.fundBook.thisSeason.total(FundLine.SALARIES))
        assertEquals(listOf(FundEntry(40, FundLine.SALARIES, 300, "p1", approvedBy = "carmen")), after.fundBook.entries)
        assertEquals(after.villageFund, after.fundBook.thisSeason.closing)
        assertEquals(5_000 - 300, after.villageFund)
        // The wage index scales it: 300 x 1.581 = 474.3.
        assertEquals(474, world().copy(wageIndexPermille = 1_581).postShiftPay())
        // Debt first, as any income.
        val owing = s.withPlayer { it.copy(debt = 200) }.night()
        assertEquals(1_100, owing.p().cash)
        assertEquals(0, owing.p().debt)
    }

    @Test
    fun aShortFundPaysWhatItHoldsAndNeverDebt() {
        val short = world(fund = 120).act(Action.ApplyForPost(Post.WATCH)).at(Clock.at(18, 0))
            .act(Action.WorkShift(Job.WATCH_PATROL)).night()
        assertEquals(1_120, short.p().cash)
        assertEquals(120, short.mine().postPay)
        assertEquals(0, short.p().debt)
        assertEquals(0, short.p().postPayDue)
        assertEquals(120, short.fundBook.thisSeason.total(FundLine.SALARIES))
        val empty = world(fund = 0).act(Action.ApplyForPost(Post.WATCH)).at(Clock.at(18, 0))
            .act(Action.WorkShift(Job.WATCH_PATROL)).night()
        assertEquals(1_000, empty.p().cash)
        assertEquals(0, empty.mine().postPay)
        assertEquals(0, empty.p().postPayDue)
        assertEquals(emptyList(), empty.fundBook.entries)
    }

    @Test
    fun postXpAndReputationEveryFiveShifts() {
        val s = world().act(Action.ApplyForPost(Post.HEALTH_WORKER)).at(Clock.at(8, 0))
        val worked = s.act(Action.WorkShift(Job.HEALTH_DESK))
        // CTL-1023: the desk's XP (47) in Health, not Public Service, the farmer's core skill or Labor.
        assertEquals(s.p().xp(Skill.HEALTH) + 47, worked.p().xp(Skill.HEALTH))
        assertEquals(s.p().xp(Skill.PUBLIC_SERVICE), worked.p().xp(Skill.PUBLIC_SERVICE))
        assertEquals(s.p().xp(Skill.LABOR), worked.p().xp(Skill.LABOR))
        // The Watch stays Public Service.
        val watch = world().act(Action.ApplyForPost(Post.WATCH)).at(Clock.at(18, 0))
        val patrolled = watch.act(Action.WorkShift(Job.WATCH_PATROL))
        assertEquals(watch.p().xp(Skill.PUBLIC_SERVICE) + 47, patrolled.p().xp(Skill.PUBLIC_SERVICE))
        assertEquals(watch.p().xp(Skill.HEALTH), patrolled.p().xp(Skill.HEALTH))
        assertEquals(1, worked.p().postShifts)
        assertEquals(5, worked.p().reputation)
        val fifth = s.withPlayer { it.copy(postShifts = 4) }.act(Action.WorkShift(Job.HEALTH_DESK))
        assertEquals(5, fifth.p().postShifts)
        assertEquals(6, fifth.p().reputation)
        val sixth = fifth.at(Clock.at(13, 0)).act(Action.WorkShift(Job.HEALTH_DESK))
        assertEquals(6, sixth.p().reputation)
    }

    @Test
    fun aWatchPatrolStopsTheftsForEveryHuman() {
        val goods = { p: Player -> p.copy(inventory = Inventory().add(ItemIds.STONE, 20, GameDate(40))) }
        val s = world(theft = 100, second = true).withPlayer(change = goods).withPlayer("p2", goods)
        val robbed = s.night()
        assertNotNull(robbed.mine().theft)
        assertFalse(robbed.lastNight!!.watchOnDuty)
        val guarded = s.act(Action.ApplyForPost(Post.WATCH)).at(Clock.at(18, 0))
            .act(Action.WorkShift(Job.WATCH_PATROL)).night()
        assertTrue(guarded.lastNight!!.watchOnDuty)
        assertTrue(guarded.lastNight!!.players.all { it.theft == null })
        // The patrol counts for its own night only.
        assertNotNull(guarded.at(Clock.at(9, 0)).night().mine().theft)
    }

    @Test
    fun aHealthDeskShiftStopsColdsForEveryHuman() {
        val s = world(sick = 100, second = true)
        val sneezing = s.night()
        assertNotNull(sneezing.mine().sick)
        assertFalse(sneezing.lastNight!!.healthDeskOpen)
        val desk = s.act(Action.ApplyForPost(Post.HEALTH_WORKER)).at(Clock.at(8, 0))
            .act(Action.WorkShift(Job.HEALTH_DESK)).night()
        assertTrue(desk.lastNight!!.healthDeskOpen)
        assertTrue(desk.lastNight!!.players.all { it.sick == null })
        assertTrue(desk.players.all { it.sick == null })
    }

    @Test
    fun aSickWorkerIsCuredAtTheDesk() {
        val s = world().act(Action.ApplyForPost(Post.HEALTH_WORKER)).at(Clock.at(8, 0))
            .withPlayer { it.copy(sick = Sickness(since = 39, until = 41)) }
        val cured = s.act(Action.WorkShift(Job.HEALTH_DESK))
        assertNull(cured.p().sick)
        // No fee: the pay is due tonight and nothing was charged.
        assertEquals(s.p().cash, cured.p().cash)
        assertNull(cured.p().flowsToday[MoneyFlow.HILOT])
        // A Watch patrol cures nothing.
        val watch = world().act(Action.ApplyForPost(Post.WATCH)).at(Clock.at(18, 0))
            .withPlayer { it.copy(sick = Sickness(since = 39, until = 41)) }
            .act(Action.WorkShift(Job.WATCH_PATROL))
        assertNotNull(watch.p().sick)
    }

    @Test
    fun postsSurviveASave() {
        val state = world().act(Action.ApplyForPost(Post.WATCH)).at(Clock.at(18, 0))
            .act(Action.WorkShift(Job.WATCH_PATROL)).withPlayer { it.copy(postShifts = 3) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion56SaveLoadsWithNobodyInAPost() {
        assertEquals(85, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(1)
        val json = Json.parseToJsonElement(SaveCodec.encode(state)) as JsonObject
        val saved = json["state"] as JsonObject
        val tunables = saved["tunables"] as JsonObject
        val government = (tunables["government"] as JsonObject).filterKeys {
            it !in setOf("postMinReputation", "postShiftPesos", "postReputationShifts", "postShiftStarts")
        }
        val players = (saved["players"] as JsonArray).map { player ->
            JsonObject((player as JsonObject).filterKeys { it !in setOf("post", "postShifts", "postPayDue") })
        }
        val oldState = JsonObject(
            saved.filterKeys { it != "onDuty" } +
                ("tunables" to JsonObject(tunables + ("government" to JsonObject(government)))) +
                ("players" to JsonArray(players)),
        )
        val old = JsonObject(json + ("version" to JsonPrimitive(56)) + ("state" to oldState)).toString()
        assertFalse(old.contains("postShiftPesos"))
        assertFalse(old.contains("postPayDue"))
        assertFalse(old.contains("onDuty"))
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(56, result.fromVersion)
        assertEquals(GovernmentTunables(), result.state.tunables.government)
        assertTrue(result.state.players.all { it.post == null && it.postShifts == 0 && it.postPayDue == 0L })
        assertEquals(emptyMap(), result.state.onDuty)
        assertEquals(state, result.state)
    }
}
