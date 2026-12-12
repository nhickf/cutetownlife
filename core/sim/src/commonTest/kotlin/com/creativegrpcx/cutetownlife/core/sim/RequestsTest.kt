package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-865: villagers' requests (D-903): rolled each night, taken, dropped, finished, expired; saved. */
class RequestsTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action, id: String? = null): GameState {
        val outcome = if (id == null) reduce(this, action) else reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    // Fix requests (CTL-891, FixRequestsTest) and hauls (CTL-1014, HaulingTest) off: these tests hold the BRING rules alone.
    private fun GameState.noFix() = copy(tunables = tunables.copy(requests = NO_FIX))

    /** No lost things (CTL-957): these tests hold the BRINGs alone, as [noFix] does for fixes. */
    private fun GameState.noFind() = copy(tunables = tunables.copy(drama = tunables.drama.copy(lostChancePercent = 0)))

    private fun farmerOn(day: Int = 3) =
        GameState.newFarmer(seed = 1).noStorms().noFix().noFind().noTownProjects().copy(date = GameDate(day))

    private fun request(id: Int, count: Long = 3, dueDay: Int = 5, takenBy: String? = null, itemId: String = TOMATO) =
        Request(
            id = id,
            requester = "mel",
            itemId = itemId,
            count = count,
            pay = 300,
            postedOn = 3,
            dueDay = dueDay,
            takenBy = takenBy,
        )

    /** A farmer on day 3 with 5 tomatoes (two days) and requests 1..[open] on the board. */
    private fun board(open: Int = 1): GameState = farmerOn().withPlayer {
        it.copy(inventory = Inventory.of(TOMATO to 2L, on = GameDate(1)).add(TOMATO, 3, GameDate(2), Quality.GOLD))
    }.copy(requests = (1..open).map { request(it) }, nextRequestId = open + 1)

    private fun GameState.sleepAll(): GameState = players.fold(this) { s, p -> s.act(Action.Sleep, p.id) }

    // Rolls

    @Test
    fun eachMorningPostsOneToThreeAndTheBoardHoldsAtMostSix() {
        var state = farmerOn(1)
        var maxSeen = 0
        repeat(60) {
            val before = state.requests.map { it.id }.toSet()
            state = state.sleepAll()
            val posted = state.requests.filter { it.id !in before }
            assertTrue(posted.all { it.postedOn == state.date.day }, "${state.date}")
            val room = 6 - state.requests.count { it.id in before }
            assertTrue(posted.size in 0..3 && posted.size <= room, "${state.date}: ${posted.size}")
            if (room >= 3) assertTrue(posted.isNotEmpty(), "${state.date}: none posted with room")
            assertTrue(state.requests.size <= 6)
            maxSeen = maxOf(maxSeen, state.requests.size)
        }
        assertEquals(6, maxSeen, "the board fills up over 60 days")
    }

    @Test
    fun aRequestIsAPresentVillagerATradedGoodACountAndADueDay() {
        var state = farmerOn(1)
        val all = mutableListOf<Request>()
        repeat(40) {
            state = state.sleepAll()
            all += state.requests.filter { r -> all.none { it.id == r.id } }
        }
        val present = Villagers.ALL.filter { it.present }.map { it.id }.toSet()
        val goods = Wholesale.goods(state.tunables)
        assertTrue(all.size > 20)
        all.forEach {
            assertEquals(RequestKind.BRING, it.kind)
            assertTrue(it.requester in present, it.requester)
            assertTrue(it.itemId in goods, it.itemId)
            assertTrue(it.count in 3L..10L, "${it.count}")
            assertTrue(it.dueDay - it.postedOn + 1 in 1..5, "$it")
            assertNull(it.takenBy)
        }
        assertEquals(all.map { it.id }, (1..all.size).toList(), "ids count up")
        assertTrue(all.map { it.requester }.toSet().size > 3, "several villagers ask")
    }

    @Test
    fun rollsAreDeterministicAndOnTheirOwnStream() {
        val a = farmerOn(1).sleepAll().sleepAll().sleepAll()
        val b = farmerOn(1).sleepAll().sleepAll().sleepAll()
        assertEquals(a.requests, b.requests)
        // The game's shared stream moved, the world seed didn't: the same requests.
        val moved = farmerOn(1).copy(rngState = 12345).sleepAll().sleepAll().sleepAll()
        assertEquals(a.requests.map { it.requester to it.itemId }, moved.requests.map { it.requester to it.itemId })
        // Requests don't touch the shared stream: the same as a world that rolls none.
        val none = farmerOn(1).copy(tunables = farmerOn(1).tunables.copy(requests = NO_FIX.copy(maxOpen = 0)))
            .sleepAll().sleepAll().sleepAll()
        assertTrue(none.requests.isEmpty())
        assertEquals(none.rngState, a.rngState)
        // Today's goals read the board (a request goal fits only with one on it, CTL-880), so they are left out.
        fun GameState.withoutGoals() = copy(players = players.map { it.copy(daily = null) })
        assertEquals(
            none.copy(requests = a.requests, nextRequestId = a.nextRequestId, tunables = a.tunables).withoutGoals(),
            a.withoutGoals(),
        )
    }

    @Test
    fun theMorningAfterALandfallPostsTwoMore() {
        val one = farmerOn(10).let { it.copy(tunables = it.tunables.copy(requests = NO_FIX.copy(perDayMax = 1))) }
        assertEquals(1, one.sleepAll().requests.size)
        val stormed = one.copy(stormToday = Storm(StormStrength.TYPHOON, GameDate(10), GameDate(8), 30))
        val after = stormed.sleepAll()
        assertEquals(3, after.requests.size)
        // Still up to the board's room.
        val full = stormed.copy(requests = (1..5).map { request(it, dueDay = 30) }, nextRequestId = 6)
        assertEquals(6, full.sleepAll().requests.size)
    }

    @Test
    fun noRequestsWithoutAHuman() {
        val brains = farmerOn(1).withPlayer { it.copy(human = false, difficulty = Difficulty.NORMAL) }
        var state = brains
        repeat(10) { state = state.sleepAll() }
        assertTrue(state.requests.isEmpty())
        assertEquals(1, state.nextRequestId)
    }

    @Test
    fun payIsCountTimesTheMiddleAtOneAndAHalfRoundedToTenPesos() {
        val state = farmerOn(1).sleepAll()
        assertTrue(state.requests.isNotEmpty())
        state.requests.forEach {
            val middle = state.wholesaleMiddle(it.itemId)
            val exact = it.count * middle * 150 // in hundredths
            assertEquals((exact + 500) / 1_000 * 10, it.pay, "$it at $middle")
            assertEquals(0, it.pay % 10)
        }
        // To the nearest ₱10, half up: ₱31.50 -> ₱30, ₱52.50 -> ₱50, ₱15 -> ₱20.
        assertEquals(30, roundDiv(3L * 7 * 150, 1_000) * 10)
        assertEquals(50, roundDiv(5L * 7 * 150, 1_000) * 10)
        assertEquals(20, roundDiv(1L * 10 * 150, 1_000) * 10)
    }

    // Take, drop, finish

    @Test
    fun takeMakesItYoursAndDropPutsItBack() {
        val taken = board().act(Action.TakeRequest(1))
        assertEquals(SOLO_PLAYER_ID, taken.requests.single().takenBy)
        assertEquals(listOf(1), taken.requestsTakenBy(SOLO_PLAYER_ID).map { it.id })
        assertTrue(taken.openRequests().isEmpty())
        val dropped = taken.act(Action.DropRequest(1))
        assertNull(dropped.requests.single().takenBy)
        assertEquals(taken.player.cash, dropped.player.cash, "no penalty")
        assertEquals(taken.player.clock, dropped.player.clock, "no clock")
    }

    @Test
    fun takeRefusals() {
        assertEquals(Rejection.RequestGone(9), board().refused(Action.TakeRequest(9)))
        assertEquals(Rejection.AlreadyTaken(1), board().act(Action.TakeRequest(1)).refused(Action.TakeRequest(1)))
        val other = board().copy(requests = listOf(request(1, takenBy = "p2")))
        assertEquals(Rejection.AlreadyTaken(1), other.refused(Action.TakeRequest(1)))
        val three = board(open = 4).act(Action.TakeRequest(1)).act(Action.TakeRequest(2)).act(Action.TakeRequest(3))
        assertEquals(Rejection.TooManyRequests(3), three.refused(Action.TakeRequest(4)))
    }

    @Test
    fun dropAndFinishRefusals() {
        assertEquals(Rejection.RequestGone(9), board().refused(Action.DropRequest(9)))
        assertEquals(Rejection.NotYourRequest(1), board().refused(Action.DropRequest(1)))
        assertEquals(Rejection.RequestGone(9), board().refused(Action.FinishRequest(9)))
        assertEquals(Rejection.NotYourRequest(1), board().refused(Action.FinishRequest(1)))
        val big = board().copy(requests = listOf(request(1, count = 6))).act(Action.TakeRequest(1))
        assertEquals(Rejection.NeedItems(TOMATO, 6, 5), big.refused(Action.FinishRequest(1)))
    }

    @Test
    fun finishingTakesTheGoodsPaysAndRaisesFriendshipReputationAndXp() {
        val taken = board().act(Action.TakeRequest(1))
        val before = taken.player
        val done = taken.act(Action.FinishRequest(1))
        val after = done.player
        assertTrue(done.requests.isEmpty())
        // Any quality, oldest first: the two normal tomatoes from day 1, then one gold.
        assertEquals(2, after.inventory.count(TOMATO))
        assertTrue(after.inventory.batches.getValue(TOMATO).all { it.quality == Quality.GOLD })
        assertEquals(before.cash + 300, after.cash)
        assertEquals(300, after.flowsToday[MoneyFlow.REQUEST_PAY])
        assertEquals(FlowClass.FAUCET, MoneyFlow.REQUEST_PAY.flowClass)
        assertEquals(100, after.friendshipWith("mel").points)
        assertTrue(after.friendshipWith("mel").met)
        assertEquals(1, after.reputation)
        // 10 XP in the farmer's core skill, +25% as for any core-skill XP.
        val farming = (after.skillMilliXp[Skill.FARMING] ?: 0) - (before.skillMilliXp[Skill.FARMING] ?: 0)
        assertEquals(12_500, farming)
        assertEquals(before.clock, after.clock)
        assertEquals(before.stamina, after.stamina)
    }

    @Test
    fun payClearsDebtFirstAndFriendshipClampsAtTheTop() {
        val taken = board().withPlayer {
            it.copy(debt = 100, friendship = mapOf("mel" to Friendship(points = 950, met = true)))
        }.act(Action.TakeRequest(1))
        val done = taken.act(Action.FinishRequest(1)).player
        assertEquals(0, done.debt)
        assertEquals(taken.player.cash + 200, done.cash)
        assertEquals(1_000, done.friendshipWith("mel").points)
    }

    // Expiry

    @Test
    fun aRequestLeavesTheNightOfItsDueDayAndATakenOneSendsANotice() {
        val state = farmerOn(5).copy(
            requests = listOf(
                request(1, dueDay = 5, takenBy = SOLO_PLAYER_ID),
                request(2, dueDay = 5),
                request(3, dueDay = 6, takenBy = SOLO_PLAYER_ID),
            ),
            nextRequestId = 4,
            tunables = farmerOn().tunables.copy(requests = NO_FIX.copy(perDayMin = 0, perDayMax = 0)),
        )
        val next = state.act(Action.Sleep)
        assertEquals(listOf(3), next.requests.map { it.id })
        assertEquals(
            listOf(Notice(6, NoticeFrom.VILLAGE_HALL, NoticeKind.REQUEST_EXPIRED, listOf("mel", TOMATO))),
            next.player.inbox,
        )
        assertEquals(0, next.player.friendshipWith("mel").points, "no hearts lost")
        assertEquals(state.player.debt, next.player.debt, "nothing charged")
        val later = next.act(Action.Sleep)
        assertTrue(later.requests.isEmpty())
        assertEquals(2, later.player.inbox.size)
    }

    // Save

    @Test
    fun requestsSurviveASave() {
        val state = board(open = 2).act(Action.TakeRequest(2))
            .let { it.copy(tunables = it.tunables.copy(requests = NO_FIX.copy(maxTaken = 4))) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion22SaveLoadsWithNoRequests() {
        assertEquals(86, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(seed = 1).noStorms().copy(date = GameDate(3))
        val text = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":22")
            .replace(Regex("\"requests\":\\{[^{}]*\\},?"), "")
            .replace(Regex("\"requests\":\\[\\],?"), "")
            .replace(Regex("\"nextRequestId\":1,?"), "")
            .replace(",}", "}")
        assertFalse("requests" in text || "nextRequestId" in text, text)
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(text))
        assertEquals(22, result.fromVersion)
        assertEquals(state, result.state)
        assertTrue(result.state.requests.isEmpty())
        assertEquals(RequestTunables(), result.state.tunables.requests)
        assertNotEquals(0, result.state.nextRequestId)
    }

    private companion object {
        const val TOMATO = ItemIds.TOMATO
        val NO_FIX = RequestTunables(
            fixChancePercent = 0,
            fixAfterLandfallMin = 0,
            fixAfterLandfallMax = 0,
            haulChancePercent = 0,
        )
    }
}
