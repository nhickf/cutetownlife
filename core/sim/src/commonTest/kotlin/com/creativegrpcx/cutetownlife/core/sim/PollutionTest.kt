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

/**
 * CTL-1026: pollution at City level (the last 28 days' kg mined at 2,000, or the new businesses with the quota off),
 * its fishing and sickness effects, the clean-up drive at the river, the council's quarry quota, the waste facility and
 * save 88.
 */
class PollutionTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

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

    private fun GameState.up(clock: Clock = Clock.at(9, 0)): GameState =
        copy(players = players.map { it.copy(clock = clock) })

    private fun GameState.painNotices(id: String = "p1"): List<List<String>> =
        p(id).inbox.filter { it.kind == NoticeKind.GROWING_PAIN && it.day == date.day }.map { it.args }

    private fun GameState.plusPlayer(id: String) =
        copy(players = players + Player(id = id, name = id.uppercase(), cash = 500, clock = Clock.at(9, 0)))

    /**
     * A City farmer on day 40 (Rainy 12) at 09:00 with 500 stamina, the quarry pass, no weather or events, the AI Chief
     * off and nothing mined yet; [level] sets the town.
     */
    private fun world(level: TownLevel = TownLevel.CITY): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(40),
            forecast = emptyList(),
            weather = Weather.CLEAR,
            population = 1_000,
            townLevel = level,
            economyEvents = emptyList(),
            projects = farmer.projects + TownProject.QUARRY_ROAD,
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
            ),
        ).withPlayer {
            it.copy(clock = Clock.at(9, 0), cash = 5_000, stamina = 500, mining = it.mining.copy(pass = true))
        }
    }

    /** [this] with 2,000 kg mined over the last days: polluted at City with pains on. */
    private fun GameState.dirty(): GameState = copy(minedKg = listOf(1_000L, 1_000L))

    private fun GameState.switched(on: Boolean): GameState {
        val g = tunables.government
        return copy(
            tunables = tunables.copy(
                government = g.copy(town = g.town.copy(pains = g.town.pains.copy(enabled = on))),
            ),
        )
    }

    private fun GameState.atQuarry(): GameState = withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }

    private fun GameState.playerChief(): GameState = copy(offices = offices.copy(chief = Holder.Player("p1")))

    @Test
    fun theNumbers() {
        val pains = Balance.DEFAULT.government.town.pains
        assertEquals(2_000L, pains.pollutionKg)
        assertEquals(28, pains.pollutionDays)
        assertEquals(10, pains.pollutionBitePercent)
        assertEquals(2, pains.pollutionSickPercent)
        assertEquals(5, pains.cleanUpJoins)
        assertEquals(28, pains.cleanUpDays)
        assertEquals(60, pains.cleanUpMinutes)
        assertEquals(10, pains.cleanUpStamina)
        assertEquals(20, pains.cleanUpXp)
        assertEquals(Clock.at(6, 0), pains.cleanUpOpens)
        assertEquals(Clock.at(17, 0), pains.cleanUpCloses)
        assertEquals(60, pains.quarryQuotaKg)
        assertEquals(2, pains.pollutionLegacyProjects)
        assertEquals("River", CLEAN_UP_PLACE)
    }

    @Test
    fun theNightLogsEachDaysKgMinedInARingOf28() {
        val mined = world().atQuarry().act(Action.MineNode)
        val grams = mined.p().mining.minedGramsToday
        assertTrue(grams > 0, "a node's find is counted, carried or stored")
        val after = mined.withPlayer { it.copy(mining = it.mining.copy(atQuarry = false)) }.night()
        assertEquals(listOf((grams + 500) / 1_000), after.minedKg)
        assertEquals(0L, after.p().mining.minedGramsToday, "the morning starts again")
        // A day with nothing mined logs 0; only the last 28 days are kept, oldest first.
        val full = world().copy(minedKg = (1L..28L).toList()).night()
        assertEquals((2L..28L).toList() + 0L, full.minedKg)
    }

    @Test
    fun pollutionComesAt2000KgOnlyInACityWithPainsOn() {
        val s = world()
        assertFalse(s.copy(minedKg = listOf(1_999L)).polluted())
        assertTrue(s.copy(minedKg = listOf(1_999L, 1L)).polluted())
        assertFalse(world(TownLevel.TOWN).dirty().polluted(), "below City nothing")
        assertFalse(s.dirty().switched(on = false).polluted(), "the switch off")
        assertFalse(s.dirty().copy(projects = s.projects + TownProject.WASTE_FACILITY).polluted(), "the waste facility")
        assertEquals(setOf(GrowingPain.COSTS, GrowingPain.POLLUTION), s.dirty().painsNow())
    }

    @Test
    fun theNewBusinessesPolluteWhileTheQuotaIsOff() {
        val s = world()
        val one = s.copy(projects = s.projects + TownProject.CENTRAL_PARK)
        assertFalse(one.polluted())
        val two = one.copy(projects = one.projects + TownProject.OWN_FESTIVAL)
        assertTrue(two.polluted())
        assertFalse(two.copy(quarryQuota = true).polluted())
        assertTrue(two.copy(quarryQuota = true).dirty().polluted(), "the kg still pollute")
    }

    @Test
    fun pollutionStartsAndEndsOnceWithItsNotice() {
        // 1,999 kg logged; a night with 1 kg more starts it.
        val start = world().copy(minedKg = listOf(1_999L)).withPlayer {
            it.copy(mining = it.mining.copy(minedGramsToday = 1_000))
        }.night()
        assertTrue(start.polluted())
        assertTrue(GrowingPain.POLLUTION in start.painsRunning)
        assertTrue(assertNotNull(start.lastNight?.pains).polluted)
        assertTrue(listOf("pollution", "started") in start.painNotices())
        val still = start.up().night()
        assertFalse(still.painNotices().any { it[0] == "pollution" }, "once")
        // The waste facility built: it ends that night.
        val built = still.up().copy(projects = still.projects + TownProject.WASTE_FACILITY).night()
        assertFalse(built.polluted())
        assertTrue(listOf("pollution", "ended") in built.painNotices())
    }

    @Test
    fun dirtyWaterBitesLessAtThePondAndTheRiver() {
        val s = world().dirty()
        val player = s.p().copy(tools = s.p().tools + (Tool.ROD to HeldTool()))
        val clean = s.tunables.biteChancePercent(player, bait = false)
        assertEquals(clean - 10, s.biteChancePercent(player, FishingSpot.POND, bait = false))
        assertEquals(clean - 10, s.biteChancePercent(player, FishingSpot.RIVER, bait = false))
        assertEquals(clean, s.biteChancePercent(player, FishingSpot.COAST, bait = false), "the sea is clean")
        assertEquals(clean, world().biteChancePercent(player, FishingSpot.RIVER, bait = false))
        assertTrue(s.pollutedWater(FishingSpot.POND))
        assertFalse(s.pollutedWater(FishingSpot.DEEP_SEA))
    }

    @Test
    fun dirtyWaterKeepsItsRareFish() {
        // The river with its milkfish made a rare row: never caught while polluted, caught at times when clean.
        val f = Balance.DEFAULT.fishing
        val river = f.spots.getValue(FishingSpot.RIVER)
        val rareRiver = river.copy(
            catches = river.catches.map { if (it.itemId == ItemIds.MILKFISH) it.copy(rare = true) else it },
        )
        val s = world().let { w ->
            w.copy(tunables = w.tunables.copy(fishing = f.copy(spots = f.spots + (FishingSpot.RIVER to rareRiver))))
        }
        val player = s.p().copy(skillMilliXp = mapOf(Skill.FISHING to 1_000_000_000L))
        fun catches(state: GameState) =
            (0 until 200).map { state.pickCatch(player, FishingSpot.RIVER, SeededRandom(it)).itemId }.toSet()
        assertEquals(setOf(ItemIds.MILKFISH, ItemIds.TILAPIA), catches(s))
        assertEquals(setOf(ItemIds.TILAPIA), catches(s.dirty()))
    }

    @Test
    fun aPollutedRiverBringsMoreColds() {
        val t = Balance.DEFAULT
        val player = world().p().copy(mealsToday = 1)
        assertEquals(2, t.incidentChances(player, Season.RAINY, 40).sick)
        assertEquals(4, t.incidentChances(player, Season.RAINY, 40, polluted = true).sick)
        assertEquals(2, t.incidentChances(player, Season.DRY, 40, polluted = true).sick)
        val low = t.copy(drama = t.drama.copy(incidents = IncidentLevel.LOW))
        assertEquals(2, low.incidentChances(player, Season.RAINY, 40, polluted = true).sick, "Low halves it")
        val off = t.copy(drama = t.drama.copy(incidents = IncidentLevel.OFF))
        assertEquals(0, off.incidentChances(player, Season.RAINY, 40, polluted = true).sick, "Off none")
        val sick = player.copy(sick = Sickness(since = 39, until = 41))
        assertEquals(0, t.incidentChances(sick, Season.RAINY, 40, polluted = true).sick, "no second cold")
    }

    @Test
    fun aTurnAtTheCleanUpDrive() {
        val s = world().dirty()
        val before = s.p()
        val after = s.act(Action.JoinCleanUp(CLEAN_UP_PLACE)).p()
        assertEquals(Clock.at(10, 0), after.clock)
        assertEquals(before.stamina - 10, after.stamina)
        assertEquals(before.xp(Skill.PUBLIC_SERVICE) + 20, after.xp(Skill.PUBLIC_SERVICE))
        assertEquals(before.reputation + 1, after.reputation)
        val joined = s.act(Action.JoinCleanUp(CLEAN_UP_PLACE))
        assertEquals(listOf(CleanUpJoin("p1", 40)), joined.cleanUpJoins)
        assertTrue(joined.polluted(), "one turn of five")
    }

    @Test
    fun theCleanUpDrivesRefusals() {
        val s = world().dirty()
        val join = Action.JoinCleanUp(CLEAN_UP_PLACE)
        assertEquals(Rejection.NotPolluted, world().refused(join))
        assertEquals(Rejection.NotHere(CLEAN_UP_PLACE), s.refused(Action.JoinCleanUp("Plaza")))
        assertEquals(Rejection.NotHere(CLEAN_UP_PLACE), s.atQuarry().refused(join))
        assertEquals(Rejection.CleanedToday, s.act(join).refused(join))
        val closed = Rejection.CleanUpClosed(Clock.at(6, 0), Clock.at(17, 0))
        assertEquals(closed, s.up(Clock.at(5, 30)).refused(join))
        assertEquals(closed, s.up(Clock.at(16, 30)).refused(join), "it ends by 17:00")
        assertNull(s.up(Clock.at(16, 0)).refused(join))
        assertNull(s.up(Clock.at(6, 0)).refused(join))
        assertEquals(Rejection.TooTired(10, 5), s.withPlayer { it.copy(stamina = 5) }.refused(join))
    }

    @Test
    fun fiveTurnsCleanTheRiverFor28Days() {
        // Four players today, then p1 again tomorrow: five turns in the season.
        val s = world().dirty().plusPlayer("p2").plusPlayer("p3").plusPlayer("p4")
        val join = Action.JoinCleanUp(CLEAN_UP_PLACE)
        val four = listOf("p1", "p2", "p3", "p4").fold(s) { state, id -> state.act(join, id) }
        assertEquals(4, four.cleanUpJoinsThisSeason().size)
        val tomorrow = four.night().up()
        assertTrue(tomorrow.polluted())
        val cleaned = tomorrow.act(join)
        assertEquals(41 + 28, cleaned.cleanUntil)
        assertTrue(cleaned.cleanUpJoins.isEmpty(), "the turns reset")
        assertFalse(cleaned.polluted(), "it ends at once")
        assertEquals(Rejection.NotPolluted, cleaned.refused(join, "p2"))
        val night = cleaned.night()
        assertTrue(listOf("pollution", "ended") in night.painNotices())
        // Still 2,000 kg on day 68: held off; on day 69 it comes back.
        assertFalse(night.copy(date = GameDate(68)).dirty().polluted())
        assertTrue(night.copy(date = GameDate(69)).dirty().polluted())
    }

    @Test
    fun turnsFromAnotherSeasonDontCount() {
        // Day 57 is Typhoon 1: last season's four turns are gone, so a fifth doesn't clean.
        val old = (1..4).map { CleanUpJoin("p$it", 50) }
        val s = world().dirty().copy(date = GameDate(57), cleanUpJoins = old)
        assertTrue(s.cleanUpJoinsThisSeason().isEmpty())
        val joined = s.act(Action.JoinCleanUp(CLEAN_UP_PLACE))
        assertNull(joined.cleanUntil)
        assertEquals(listOf(CleanUpJoin("p1", 57)), joined.cleanUpJoins)
    }

    @Test
    fun theCouncilVotesTheQuarryQuota() {
        val s = world().dirty().playerChief()
        assertEquals(Rejection.QuotaUnchanged(false), s.refused(Action.ProposeChange(Change.QuarryQuota(false))))
        val voted = s.act(Action.ProposeChange(Change.QuarryQuota(true))).night()
        val result = assertNotNull(voted.lastNight?.councilVote)
        assertTrue(result.passed, "the AI councilors vote yes while polluted")
        assertEquals(3, result.yes)
        assertTrue(voted.quarryQuota)
        val notice = voted.p().inbox.last { it.kind == NoticeKind.COUNCIL_RESULT }
        assertEquals(listOf("quarryQuota", "on"), notice.args.take(2))
        // Lifting it while the kg still pollute: no.
        val lift = voted.up().act(Action.ProposeChange(Change.QuarryQuota(false))).night()
        assertFalse(assertNotNull(lift.lastNight?.councilVote).passed)
        assertTrue(lift.quarryQuota)
        // Not polluted: the AI councilors vote a new quota down.
        val clean = world().playerChief().act(Action.ProposeChange(Change.QuarryQuota(true))).night()
        assertFalse(assertNotNull(clean.lastNight?.councilVote).passed)
        assertFalse(clean.quarryQuota)
        // Below City or with pains off it isn't proposed.
        listOf(world(TownLevel.TOWN).playerChief(), world().switched(on = false).playerChief()).forEach {
            assertEquals(Rejection.NoGrowingPains, it.refused(Action.ProposeChange(Change.QuarryQuota(true))))
        }
    }

    @Test
    fun theQuotaStopsMiningAt60KgADay() {
        val s = world().atQuarry().copy(quarryQuota = true)
        val reached = s.withPlayer { it.copy(mining = it.mining.copy(minedGramsToday = 60_000)) }
        assertEquals(Rejection.QuotaReached(60), reached.refused(Action.MineNode))
        // Below it, the find that crosses it lands whole.
        val near = s.withPlayer { it.copy(mining = it.mining.copy(minedGramsToday = 59_000)) }
        val crossed = near.act(Action.MineNode)
        assertTrue(crossed.p().mining.minedGramsToday > 60_000)
        assertEquals(Rejection.QuotaReached(60), crossed.refused(Action.MineNode))
        // In the cave too.
        val cave = reached.withPlayer { it.copy(mining = it.mining.copy(floor = 1)) }
        assertEquals(Rejection.QuotaReached(60), cave.refused(Action.MineRock))
        // Without the quota, below City or with pains off: no cap.
        assertNull(reached.copy(quarryQuota = false).refused(Action.MineNode))
        assertNull(reached.copy(townLevel = TownLevel.TOWN).refused(Action.MineNode))
        assertNull(reached.switched(on = false).refused(Action.MineNode))
    }

    @Test
    fun pollutionIsSaved() {
        val s = world().dirty().copy(
            cleanUpJoins = listOf(CleanUpJoin("p1", 40)),
            cleanUntil = 70,
            quarryQuota = true,
        ).withPlayer { it.copy(mining = it.mining.copy(minedGramsToday = 12_000)) }
        assertEquals(s, assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(s))).state)
        assertEquals(88, SaveCodec.CURRENT_VERSION)
        val proposal = world().copy(proposal = Proposal(1, Change.QuarryQuota(true), by = "p1", day = 40))
        assertEquals(proposal, assertIs<DecodeResult.Ok>(SaveCodec.decode(SaveCodec.encode(proposal))).state)
    }
}
