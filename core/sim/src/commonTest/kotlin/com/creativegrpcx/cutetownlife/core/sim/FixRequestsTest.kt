package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FixSpots
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-891: fix requests (D-903): posted after a typhoon and now and then, done at the spot, expired; saved. */
class FixRequestsTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) = copy(players = listOf(change(player)))

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private fun GameState.noStorms() = copy(tunables = tunables.copy(stormTenthsPerSeason = emptyMap()))

    private fun GameState.withRequests(t: RequestTunables) = copy(tunables = tunables.copy(requests = t))

    private fun farmerOn(day: Int = 3) =
        GameState.newFarmer(seed = 1).noStorms().noTownProjects().copy(date = GameDate(day))

    private fun typhoon(day: Int) = Storm(StormStrength.TYPHOON, GameDate(day), GameDate(day - 2), 30)

    private fun GameState.sleep(): GameState = act(Action.Sleep)

    private fun GameState.fixes(): List<Request> = requests.filter { it.kind == RequestKind.FIX }

    private fun fix(id: Int, spot: String = "market-roof", takenBy: String? = SOLO_PLAYER_ID, dueDay: Int = 5) =
        Request(
            id = id,
            kind = RequestKind.FIX,
            requester = FixSpots.byId(spot)!!.requester,
            itemId = "",
            count = 0,
            pay = 450,
            postedOn = 3,
            dueDay = dueDay,
            takenBy = takenBy,
            place = spot,
        )

    /** A farmer on day 3 with the fix request 1 at the market roof, taken. */
    private fun taken(): GameState = farmerOn().copy(requests = listOf(fix(1)), nextRequestId = 2)

    // Spots

    @Test
    fun fiveSpotsEachWithItsRequester() {
        assertEquals(
            listOf(
                "plaza-fence" to "pilar",
                "market-roof" to "rudy",
                "bridge-rail" to "joel",
                "hall-window" to "teddy",
                "farm-fence" to "carmen",
            ),
            FixSpots.ALL.map { it.id to it.requester },
        )
        assertEquals("the plaza fence", FixSpots.byId("plaza-fence")!!.name)
        assertNull(FixSpots.byId("nowhere"))
    }

    @Test
    fun theTunablesAreTheTickets() {
        val t = RequestTunables()
        assertEquals(2 to 3, t.fixAfterLandfallMin to t.fixAfterLandfallMax)
        assertEquals(15, t.fixChancePercent)
        assertEquals(2 to 4, t.fixDueDaysMin to t.fixDueDaysMax)
        assertEquals(60 to 15, t.fixMinutes to t.fixStamina)
        assertEquals(listOf(300L, 600L, 20L), listOf(t.fixPayMin, t.fixPayMax, t.fixXp))
    }

    // Posting

    @Test
    fun theMorningAfterATyphoonPostsTwoOrThreeStormFixes() {
        val seen = mutableSetOf<Int>()
        (5..40).forEach { day ->
            val after = farmerOn(day).copy(stormToday = typhoon(day)).sleep()
            val fixes = after.fixes()
            assertTrue(fixes.size in 2..3, "day $day: ${fixes.size}")
            seen += fixes.size
            assertTrue(fixes.all { it.storm }, "storm flag")
            assertEquals(fixes.size, fixes.map { it.place }.toSet().size, "one a spot")
            fixes.forEach {
                val spot = FixSpots.byId(it.place!!)!!
                assertEquals(spot.requester, it.requester)
                assertEquals("", it.itemId)
                assertEquals(0, it.count)
                assertEquals(day + 1, it.postedOn)
                assertTrue(it.dueDay - it.postedOn + 1 in 2..4, "$it")
                assertTrue(it.pay in 300L..600L && it.pay % 10 == 0L, "${it.pay}")
            }
        }
        assertEquals(setOf(2, 3), seen)
        // A super typhoon too.
        val superDay = farmerOn(10).copy(stormToday = typhoon(10).copy(strength = StormStrength.SUPER_TYPHOON)).sleep()
        assertTrue(superDay.fixes().size in 2..3)
    }

    @Test
    fun calmMorningsPostOneNowAndThenNeverAStormOne() {
        // A plain storm (not a typhoon) is a calm morning for fixes.
        var posted = 0
        val mornings = 400
        (1..mornings).forEach { day ->
            val storm = Storm(StormStrength.STORM, GameDate(day), GameDate(day), 10)
            val before = farmerOn(day).copy(stormToday = storm)
            val fixes = before.sleep().fixes()
            assertTrue(fixes.size <= 1, "day $day")
            assertTrue(fixes.none { it.storm })
            posted += fixes.size
        }
        // 15% of 400: about 60.
        assertTrue(posted in 35..85, "$posted of $mornings")
        val never = farmerOn(1).withRequests(RequestTunables(fixChancePercent = 0))
        var state = never
        repeat(30) { state = state.sleep() }
        assertTrue(state.fixes().isEmpty())
    }

    @Test
    fun onlyOneRequestASpotAndTheBoardsRoomCountsBoth() {
        // Four spots taken: a typhoon morning posts at most the fifth.
        val four = FixSpots.ALL.take(4).mapIndexed { i, s -> fix(i + 1, s.id, takenBy = null, dueDay = 30) }
        val state = farmerOn(10).copy(stormToday = typhoon(10), requests = four, nextRequestId = 5)
            .withRequests(RequestTunables(maxOpen = 10))
        val after = state.sleep()
        assertEquals(listOf("farm-fence"), after.fixes().filter { it.id >= 5 }.map { it.place })
        // A full board posts none of either kind.
        val full = farmerOn(10).copy(stormToday = typhoon(10), requests = four, nextRequestId = 5)
            .withRequests(RequestTunables(maxOpen = 4))
        assertEquals(four, full.sleep().requests)
        // Fixes first, then BRINGs into the room left: 6 at most.
        val busy = farmerOn(10).copy(stormToday = typhoon(10)).sleep()
        assertTrue(busy.requests.size <= 6)
        assertTrue(busy.fixes().size >= 2)
    }

    @Test
    fun fixRollsAreDeterministicAndLeaveTheBringsAlone() {
        val a = farmerOn(10).copy(stormToday = typhoon(10)).sleep()
        val b = farmerOn(10).copy(stormToday = typhoon(10)).copy(rngState = 999).sleep()
        assertEquals(a.fixes().map { it.place to it.pay }, b.fixes().map { it.place to it.pay })
        // With room for everything, the BRINGs are the ones a world without fixes posts.
        val roomy = RequestTunables(maxOpen = 20)
        val with = farmerOn(10).copy(stormToday = typhoon(10)).withRequests(roomy).sleep()
        val without = farmerOn(10).copy(stormToday = typhoon(10))
            .withRequests(roomy.copy(fixAfterLandfallMin = 0, fixAfterLandfallMax = 0)).sleep()
        fun List<Request>.brings() =
            filter { it.kind == RequestKind.BRING }.map { Triple(it.requester, it.itemId, it.count) }
        assertEquals(without.requests.brings(), with.requests.brings())
        assertEquals(without.rngState, with.rngState, "the shared stream doesn't move")
    }

    @Test
    fun noFixRequestsWithoutAHuman() {
        val brains = farmerOn(10).copy(stormToday = typhoon(10))
            .withPlayer { it.copy(human = false, difficulty = Difficulty.NORMAL) }
        assertTrue(brains.sleep().requests.isEmpty())
    }

    // Finishing

    @Test
    fun finishingAtTheSpotTakesAnHourAndStaminaAndPays() {
        val state = taken()
        val before = state.player
        val done = state.act(Action.FinishRequest(1, spot = "market-roof"))
        val after = done.player
        assertTrue(done.requests.isEmpty())
        assertEquals(before.clock + 60, after.clock)
        assertEquals(before.stamina - 15, after.stamina)
        assertEquals(before.cash + 450, after.cash)
        assertEquals(450, after.flowsToday[MoneyFlow.REQUEST_PAY])
        assertEquals(100, after.friendshipWith("rudy").points)
        assertTrue(after.friendshipWith("rudy").met)
        assertEquals(1, after.reputation)
        // 20 Labor XP: a farmer's Labor isn't its core skill.
        val labor = (after.skillMilliXp[Skill.LABOR] ?: 0) - (before.skillMilliXp[Skill.LABOR] ?: 0)
        assertEquals(20_000, labor)
        assertEquals(before.skillMilliXp[Skill.FARMING], after.skillMilliXp[Skill.FARMING])
    }

    @Test
    fun aWorkersLaborIsItsCoreSkillSoTheFixGivesItTwentyFivePercentMore() {
        val worker = GameState.newWorker(seed = 1).noStorms().copy(date = GameDate(3), requests = listOf(fix(1)))
        val before = worker.player.skillMilliXp[Skill.LABOR] ?: 0
        val after = worker.act(Action.FinishRequest(1, spot = "market-roof")).player.skillMilliXp[Skill.LABOR] ?: 0
        assertEquals(25_000, after - before)
    }

    @Test
    fun payClearsDebtFirst() {
        val state = taken().withPlayer { it.copy(debt = 100) }
        val done = state.act(Action.FinishRequest(1, spot = "market-roof")).player
        assertEquals(0, done.debt)
        assertEquals(state.player.cash + 350, done.cash)
    }

    @Test
    fun refusals() {
        val state = taken()
        assertEquals(Rejection.NotHere("market-roof"), state.refused(Action.FinishRequest(1, spot = "plaza-fence")))
        assertEquals(Rejection.NotHere("market-roof"), state.refused(Action.FinishRequest(1)))
        val tired = state.withPlayer { it.copy(stamina = 14) }
        assertEquals(Rejection.TooTired(15, 14), tired.refused(Action.FinishRequest(1, spot = "market-roof")))
        val late = state.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 30)) }
        assertEquals(
            Rejection.TooLate(Clock.DAY_LENGTH + 30),
            late.refused(Action.FinishRequest(1, spot = "market-roof")),
        )
        // Not taken, or someone else's.
        val open = farmerOn().copy(requests = listOf(fix(1, takenBy = null)), nextRequestId = 2)
        assertEquals(Rejection.NotYourRequest(1), open.refused(Action.FinishRequest(1, spot = "market-roof")))
        assertEquals(Rejection.RequestGone(9), state.refused(Action.FinishRequest(9, spot = "market-roof")))
        // The screen's check reads the same.
        assertEquals(Rejection.TooTired(15, 14), tired.tunables.fixRefusal(tired.player, fix(1), "market-roof"))
        assertNull(state.tunables.fixRefusal(state.player, fix(1), "market-roof"))
    }

    @Test
    fun theLastStaminaFinishesTheFixThenPassesOut() {
        val state = taken().withPlayer { it.copy(stamina = 15) }
        val done = state.act(Action.FinishRequest(1, spot = "market-roof"))
        // Solo: passing out ends the day, so the night ran; the fix was paid first.
        assertEquals(4, done.date.day)
        assertTrue(done.requests.none { it.id == 1 })
        assertEquals(1, done.player.reputation)
        assertEquals(100, done.player.friendshipWith("rudy").points)
    }

    @Test
    fun takeAndDropWorkAsForABringAndTakenCountsBothKinds() {
        val open = farmerOn().copy(
            requests = listOf(fix(1, takenBy = null), fix(2, "plaza-fence", takenBy = null)),
            nextRequestId = 3,
        ).withRequests(RequestTunables(maxTaken = 1))
        val one = open.act(Action.TakeRequest(1))
        assertEquals(SOLO_PLAYER_ID, one.requests.first().takenBy)
        assertEquals(Rejection.TooManyRequests(1), one.refused(Action.TakeRequest(2)))
        assertNull(one.act(Action.DropRequest(1)).requests.first().takenBy)
    }

    // Expiry

    @Test
    fun aTakenFixLeavesTheNightOfItsDueDayWithANoticeNamingTheSpot() {
        val state = farmerOn(5).copy(requests = listOf(fix(1, dueDay = 5)), nextRequestId = 2)
            .withRequests(RequestTunables(perDayMin = 0, perDayMax = 0, fixChancePercent = 0, haulChancePercent = 0))
        val next = state.sleep()
        assertTrue(next.requests.isEmpty())
        assertEquals(
            listOf(Notice(6, NoticeFrom.VILLAGE_HALL, NoticeKind.REQUEST_EXPIRED, listOf("rudy", "", "market-roof"))),
            next.player.inbox,
        )
        assertEquals(0, next.player.friendshipWith("rudy").points, "no hearts lost")
    }

    // Save

    @Test
    fun fixRequestsSurviveASave() {
        val state = farmerOn().copy(
            requests = listOf(fix(1), fix(2, "bridge-rail", takenBy = null).copy(storm = true)),
            nextRequestId = 3,
        ).withRequests(RequestTunables(fixPayMax = 800))
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion28SavesRequestsLoadAsBrings() {
        assertEquals(91, SaveCodec.CURRENT_VERSION)
        val bring =
            Request(id = 1, requester = "mel", itemId = ItemIds.TOMATO, count = 3, pay = 300, postedOn = 3, dueDay = 5)
        val state = farmerOn().copy(requests = listOf(bring), nextRequestId = 2)
        // As version 28 wrote it: no `place` or `storm` on a request, no fix tunables.
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val saved = root.getValue("state").jsonObject
        val requests = saved.getValue("requests").jsonArray.map { JsonObject(it.jsonObject - "place" - "storm") }
        val tunables = saved.getValue("tunables").jsonObject
        val rt = tunables["requests"]?.jsonObject?.filterKeys { !it.startsWith("fix") }
        val oldTunables = if (rt == null) tunables else JsonObject(tunables + ("requests" to JsonObject(rt)))
        val oldState = JsonObject(saved + ("requests" to JsonArray(requests)) + ("tunables" to oldTunables))
        val old = JsonObject(root + ("version" to JsonPrimitive(28)) + ("state" to oldState))
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(28, result.fromVersion)
        assertEquals(state, result.state)
        assertNull(result.state.requests.single().place)
        assertEquals(RequestTunables(), result.state.tunables.requests)
    }
}
