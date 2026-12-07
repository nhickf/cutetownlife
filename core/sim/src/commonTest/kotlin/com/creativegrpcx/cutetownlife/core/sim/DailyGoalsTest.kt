package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-880: Today's three goals: rolled each morning to fit the player's unlocks, counted on actions, paid once. */
class DailyGoalsTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = listOf(change(player)) + players.drop(1))

    private fun GameState.act(action: Action, id: String = SOLO_PLAYER_ID): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    private fun GameState.sleepAll(): GameState = players.fold(this) { s, p -> s.act(Action.Sleep, p.id) }

    /** The kinds [start]'s player is given over [days] mornings. */
    private fun kindsOver(start: GameState, days: Int): List<DailyGoals> {
        var state = start
        return List(days) {
            state = state.sleepAll()
            state.dailyGoalsOf(SOLO_PLAYER_ID)
        }
    }

    // Fitting the player's unlocks

    @Test
    fun aFarmerGetsThreeDifferentGoalsThatFitAFarmer() {
        val days = kindsOver(GameState.newFarmer(seed = 1).noStorms(), 40)
        val farmerKinds = setOf(
            DailyGoalKind.WATER_PLANTS,
            DailyGoalKind.WORK_SHIFT,
            DailyGoalKind.TALK_VILLAGERS,
            DailyGoalKind.GIVE_GIFT,
            DailyGoalKind.EAT_MEAL,
            DailyGoalKind.FINISH_REQUEST,
        )
        days.forEach { daily ->
            assertEquals(3, daily.goals.size)
            assertEquals(3, daily.goals.map { it.kind }.toSet().size)
            assertTrue(daily.goals.all { it.kind in farmerKinds }, "${daily.goals}")
            // Watering asks for no more plots than the farmer leases (4), not the pool's 10.
            daily.goals.filter { it.kind == DailyGoalKind.WATER_PLANTS }.forEach { assertEquals(4, it.target) }
        }
        assertTrue(days.any { d -> d.goals.any { it.kind == DailyGoalKind.WATER_PLANTS } })
    }

    @Test
    fun goalsFollowWhatThePlayerHasUnlocked() {
        val vendor = kindsOver(GameState.newVendor(seed = 2).noStorms(), 30).flatMap { d -> d.goals.map { it.kind } }
        assertTrue(DailyGoalKind.WATER_PLANTS !in vendor && DailyGoalKind.CATCH_FISH !in vendor)
        assertTrue(DailyGoalKind.SELL_TO_VILLAGER in vendor)
        val fisher = kindsOver(GameState.newFisher(seed = 3).noStorms(), 30).flatMap { d -> d.goals.map { it.kind } }
        assertTrue(DailyGoalKind.CATCH_FISH in fisher && DailyGoalKind.WATER_PLANTS !in fisher)
        val butcher = kindsOver(GameState.newButcher(seed = 4).noStorms(), 30).flatMap { d -> d.goals.map { it.kind } }
        assertTrue(DailyGoalKind.FEED_ANIMALS in butcher && DailyGoalKind.MINE_ROCKS !in butcher)

        val state = GameState.newFarmer(seed = 1)
        assertFalse(state.dailyGoalFits(state.player, DailyGoalKind.MINE_ROCKS))
        val miner = state.copy(projects = setOf(TownProject.QUARRY_ROAD))
            .withPlayer { it.copy(mining = it.mining.copy(pass = true)) }
        assertTrue(miner.dailyGoalFits(miner.player, DailyGoalKind.MINE_ROCKS))
        // A request goal only with a request on the board, open or the player's own.
        assertFalse(state.dailyGoalFits(state.player, DailyGoalKind.FINISH_REQUEST))
        val posted = state.copy(
            requests = listOf(
                Request(
                    1,
                    requester = "mel",
                    itemId = ItemIds.TOMATO,
                    count = 3,
                    pay = 300,
                    postedOn = 1,
                    dueDay = 3,
                    takenBy = "p9",
                ),
            ),
        )
        assertFalse(posted.dailyGoalFits(posted.player, DailyGoalKind.FINISH_REQUEST))
        val open = posted.copy(requests = posted.requests.map { it.copy(takenBy = null) })
        assertTrue(open.dailyGoalFits(open.player, DailyGoalKind.FINISH_REQUEST))
    }

    // Rolls

    @Test
    fun rollsAreTheSameForTheSameWorldAndMoveNoOtherRoll() {
        val start = GameState.newFarmer(seed = 1).noStorms()
        val a = (1..5).fold(start) { s, _ -> s.sleepAll() }
        val b = (1..5).fold(start) { s, _ -> s.sleepAll() }
        assertEquals(a.player.daily, b.player.daily)
        // The game's shared stream moved, the world seed didn't: the same goals.
        val moved = (1..5).fold(start.copy(rngState = 777)) { s, _ -> s.sleepAll() }
        assertEquals(a.player.daily, moved.player.daily)
        // A world with no goals plays exactly the same otherwise.
        val none = start.copy(tunables = start.tunables.copy(daily = DailyGoalTunables(perDay = 0)))
        val played = (1..5).fold(none) { s, _ -> s.sleepAll() }
        assertTrue(played.player.daily!!.goals.isEmpty())
        assertEquals(
            played.copy(tunables = a.tunables, players = played.players.map { it.copy(daily = a.player.daily) }),
            a,
        )
    }

    @Test
    fun aiNeighborsNeverGetGoals() {
        val solo = GameState.newSolo(seed = 5, role = Role.FARMER).noStorms().sleepAll()
        assertEquals(GameDate(2), solo.date)
        assertTrue(solo.players.first().daily != null)
        assertTrue(solo.players.drop(1).all { it.isNeighbor && it.daily == null })
    }

    @Test
    fun theFirstActionKeepsTheGoalsShownBeforeItAndARefusalKeepsNothing() {
        val state = GameState.newFarmer(seed = 1)
        assertNull(state.player.daily)
        val shown = state.dailyGoalsOf(SOLO_PLAYER_ID)
        assertEquals(1, shown.day)
        assertEquals(state, reduce(state, Action.Water(0)).state)
        assertEquals(shown, state.act(Action.Wait(1)).player.daily)
    }

    // Counting and paying

    /** A farmer on day 3 at 12:00 (stamina 40, a stew and tomatoes in the bag) with three set goals. */
    private fun goals(vararg goals: DailyGoal): GameState = GameState.newFarmer(seed = 1).noStorms()
        .copy(date = GameDate(3))
        .withPlayer {
            it.copy(
                clock = Clock.at(12, 0),
                stamina = 40,
                inventory = it.inventory.add(
                    ItemIds.VEGETABLE_STEW,
                    1,
                    GameDate(3),
                ).add(ItemIds.TOMATO, 2, GameDate(3)),
                daily = DailyGoals(3, goals.toList()),
            )
        }

    private val talk = DailyGoal(DailyGoalKind.TALK_VILLAGERS, 2, DailyReward.PESOS)
    private val gift = DailyGoal(DailyGoalKind.GIVE_GIFT, 1, DailyReward.FRIENDSHIP)
    private val eat = DailyGoal(DailyGoalKind.EAT_MEAL, 1, DailyReward.XP)

    @Test
    fun actionsCountAndEachGoalPaysOnceWithTheBonusOnTheLast() {
        var state = goals(talk, gift, eat)
        assertEquals(Rejection.DailyGoalNotDone(0, 0, 2), state.refused(Action.ClaimDailyGoal(0)))
        assertEquals(Rejection.NoSuchDailyGoal(3), state.refused(Action.ClaimDailyGoal(3)))

        // Talking to the same villager twice counts once.
        state = state.act(Action.Talk("teddy")).act(Action.Talk("teddy"))
        assertEquals(1, state.player.daily!!.goals[0].done)
        state = state.act(Action.Talk("mel"))
        assertTrue(state.player.daily!!.goals[0].complete)

        val cash = state.player.cash
        state = state.act(Action.ClaimDailyGoal(0))
        assertEquals(cash + 100, state.player.cash)
        assertEquals(100, state.player.flowsToday[MoneyFlow.DAILY_GOAL])
        assertEquals(FlowClass.FAUCET, MoneyFlow.DAILY_GOAL.flowClass)
        assertEquals(Rejection.DailyGoalClaimed(0), state.refused(Action.ClaimDailyGoal(0)))

        state = state.act(Action.GiveGift("rudy", ItemIds.TOMATO))
        val pilar = state.player.friendshipWith("pilar").points
        state = state.act(Action.ClaimDailyGoal(1))
        assertEquals(pilar + 10, state.player.friendshipWith("pilar").points)
        assertEquals(cash + 100, state.player.cash)
        assertFalse(state.player.daily!!.bonusClaimed)

        state = state.act(Action.Eat(ItemIds.VEGETABLE_STEW))
        val farming = state.player.skillMilliXp[Skill.FARMING] ?: 0
        state = state.act(Action.ClaimDailyGoal(2))
        // 15 XP in the core skill, +25% as core XP.
        assertEquals(farming + 18_750, state.player.skillMilliXp[Skill.FARMING])
        // The last claim brings the bonus: ₱250.
        assertEquals(cash + 100 + 250, state.player.cash)
        assertEquals(350, state.player.flowsToday[MoneyFlow.DAILY_GOAL])
        assertTrue(state.player.daily!!.bonusClaimed)
        assertEquals(Rejection.DailyGoalClaimed(2), state.refused(Action.ClaimDailyGoal(2)))
    }

    @Test
    fun theNextMorningBringsNewGoalsAndYesterdaysCantBeClaimed() {
        val done = goals(talk, gift, eat).act(Action.Talk("teddy")).act(Action.Talk("mel"))
        val morning = done.sleepAll()
        assertEquals(4, morning.player.daily!!.day)
        assertTrue(morning.player.daily!!.goals.none { it.claimed })
        assertTrue(morning.player.daily!!.goals.all { it.done == 0 })
    }

    @Test
    fun anOldSaveLoadsWithoutGoalsAndGetsThemOnItsFirstAction() {
        val state = GameState.newFarmer(seed = 1)
        val json = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":23")
        val loaded = (SaveCodec.decode(json) as DecodeResult.Ok).state
        assertNull(loaded.player.daily)
        assertEquals(DailyGoalTunables(), loaded.tunables.daily)
        assertEquals(3, loaded.act(Action.Wait(1)).player.daily!!.goals.size)
    }
}
