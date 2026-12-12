package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SPARE_PARTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-1018: repair requests from villagers: rolled only with a certified human, done at the place for Trades XP. */
class RepairRequestsTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == SOLO_PLAYER_ID) change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? {
        val outcome = reduce(this, action)
        if (outcome.rejection != null) assertEquals(this, outcome.state, "a refusal changes nothing")
        return outcome.rejection
    }

    private fun GameState.withRequests(change: (RequestTunables) -> RequestTunables) =
        copy(tunables = tunables.copy(requests = change(tunables.requests)))

    private fun GameState.repairs(): List<Request> = requests.filter { it.kind == RequestKind.REPAIR }

    private fun GameState.night(): GameState = act(Action.Sleep)

    private fun xpAt(skill: Skill, level: Int): Pair<Skill, Long> = skill to Balance.XP_FOR_LEVEL[level - 1] * 1_000

    /** A farmer on [day], 09:00, clear, no storms; [certified] at Trades [level], with [parts] spare parts. */
    private fun farmerOn(day: Int = 5, certified: Boolean = true, level: Int = 1, parts: Long = 2): GameState {
        val farmer = GameState.newFarmer(seed = 1).noTownProjects()
        return farmer.copy(
            date = GameDate(day),
            weather = Weather.CLEAR,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        ).withPlayer {
            it.copy(
                clock = Clock.at(9, 0),
                stamina = 80,
                trades = if (certified) TradesCourse(1, 3, 3, certifiedOn = 3) else null,
                skillMilliXp = it.skillMilliXp + xpAt(Skill.TRADES, level),
                inventory = if (parts > 0) it.inventory.add(SPARE_PARTS, parts, GameDate(day)) else it.inventory,
            )
        }
    }

    /** Only repairs roll at night, so a test sees only its own. */
    private fun GameState.quiet(): GameState = withRequests {
        it.copy(perDayMin = 0, perDayMax = 0, fixChancePercent = 0, haulChancePercent = 0)
    }.let { s -> s.copy(tunables = s.tunables.copy(drama = s.tunables.drama.copy(lostChancePercent = 0))) }

    private fun repair(
        id: Int = 1,
        thing: String = "radio",
        place: String = "Eatery",
        takenBy: String? = SOLO_PLAYER_ID,
        dueDay: Int = 6,
    ) = Request(
        id = id,
        kind = RequestKind.REPAIR,
        requester = "mel",
        itemId = thing,
        count = 0,
        pay = 450,
        postedOn = 5,
        dueDay = dueDay,
        takenBy = takenBy,
        place = place,
    )

    private fun GameState.withRepair(request: Request = repair()) = copy(requests = listOf(request), nextRequestId = 2)

    private fun typhoon(day: Int) = Storm(StormStrength.TYPHOON, GameDate(day), GameDate(day - 2), 30)

    @Test
    fun theTunablesAndThingsAreTheTickets() {
        val t = RequestTunables()
        assertEquals(35, t.repairChancePercent)
        assertEquals(1, t.repairAfterLandfall)
        assertEquals(listOf(300L, 700L, 100L), listOf(t.repairPayMin, t.repairPayMax, t.repairPayPerLevel))
        assertEquals(2 to 4, t.repairDueDaysMin to t.repairDueDaysMax)
        assertEquals(60 to 10, t.repairMinutes to t.repairStamina)
        assertEquals(30L, t.repairXp)
        assertEquals(
            listOf(
                RepairThing("radio", RepairTrade.WIRING, 1),
                RepairThing("electric_fan", RepairTrade.WIRING, 1),
                RepairThing("door_hinge", RepairTrade.CARPENTRY, 1),
                RepairThing("water_pump", RepairTrade.PLUMBING, 2),
                RepairThing("roof_gutter", RepairTrade.CARPENTRY, 2),
                RepairThing("wiring", RepairTrade.WIRING, 3),
            ),
            REPAIR_THINGS,
        )
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT, "the numbers live in Tunables.requests")
    }

    // The roll

    @Test
    fun noRepairWithoutACertifiedHuman() {
        (1..60).forEach { day ->
            val state = farmerOn(day, certified = false).withRequests { it.copy(repairChancePercent = 100) }
            assertTrue(state.night().repairs().isEmpty(), "day $day")
            // An enrolled player who isn't certified yet doesn't count either.
            val enrolled = state.withPlayer { it.copy(trades = TradesCourse(enrolledOn = 1, classesDone = 2)) }
            assertTrue(enrolled.night().repairs().isEmpty(), "day $day")
        }
    }

    @Test
    fun withoutACertifiedHumanTheBoardIsTheSameAsBefore() {
        // The whole board (BRINGs, FIXes, FINDs, hauls, ids) is the same whatever the repair numbers say.
        var a = farmerOn(1, certified = false)
        var b = a.withRequests { it.copy(repairChancePercent = 100, repairAfterLandfall = 5) }
        repeat(30) { day ->
            a = a.night()
            b = b.night()
            assertEquals(a.requests, b.requests, "day ${day + 2}")
            assertEquals(a.nextRequestId, b.nextRequestId)
            a = a.withPlayer { it.copy(stamina = 80) }
            b = b.withPlayer { it.copy(stamina = 80) }
        }
    }

    @Test
    fun aRepairAboutAThirdOfMorningsFromItsOwnStream() {
        val posted = (1..400).count { day -> farmerOn(day).quiet().night().repairs().isNotEmpty() }
        assertTrue(posted in 105..175, "$posted of 400")
        // The same seed and day, the same board.
        (1..40).forEach { day ->
            assertEquals(farmerOn(day).night().requests, farmerOn(day).night().requests)
        }
        // Repairs don't move the other kinds' rolls: with repairs on, the rest of the board is what it was without.
        (1..40).forEach { day ->
            val roomy = farmerOn(day).withRequests { it.copy(maxOpen = 20) }
            val with = roomy.night().requests.filter { it.kind != RequestKind.REPAIR }
            val without = roomy.withRequests { it.copy(repairChancePercent = 0) }.night().requests
            assertEquals(without.map { it.copy(id = 0) }, with.map { it.copy(id = 0) }, "day $day")
        }
    }

    @Test
    fun eachRepairIsAThingAPlaceAPayAndADueDay() {
        val seenThings = mutableSetOf<String>()
        val seenDays = mutableSetOf<Int>()
        (1..300).forEach { day ->
            farmerOn(day).quiet().withRequests { it.copy(repairChancePercent = 100) }.night().repairs().forEach {
                val thing = repairThing(it.itemId)!!
                seenThings += thing.id
                assertTrue(it.place in RIDE_PLACES, "${it.place}")
                assertEquals(0, it.count)
                assertNull(it.takenBy)
                assertEquals(day + 1, it.postedOn)
                val days = it.dueDay - it.postedOn + 1
                seenDays += days
                assertTrue(days in 2..4, "$it")
                val base = it.pay - 100 * (thing.level - 1)
                assertTrue(base in 300L..700L && base % 10 == 0L, "${it.pay} for ${thing.id}")
            }
        }
        assertEquals(REPAIR_THINGS.map { it.id }.toSet(), seenThings)
        assertEquals(setOf(2, 3, 4), seenDays)
    }

    @Test
    fun thePayStepsByTheTradesLevel() {
        val t = Balance.DEFAULT
        assertEquals(400L, t.repairPay(repairThing("radio")!!, 400))
        assertEquals(500L, t.repairPay(repairThing("water_pump")!!, 400))
        assertEquals(600L, t.repairPay(repairThing("wiring")!!, 400))
    }

    @Test
    fun theMorningAfterATyphoonBringsOneMore() {
        (5..60).forEach { day ->
            val calm = farmerOn(day).quiet().withRequests { it.copy(repairChancePercent = 0) }
            assertTrue(calm.night().repairs().isEmpty())
            val stormy = calm.copy(stormToday = typhoon(day)).night().repairs()
            assertEquals(1, stormy.size, "day $day")
            val sure = farmerOn(day).quiet().withRequests { it.copy(repairChancePercent = 100) }
            assertEquals(2, sure.copy(stormToday = typhoon(day)).night().repairs().size, "day $day")
        }
    }

    @Test
    fun oneRepairAThingAtATimeWithinMaxOpen() {
        var state = farmerOn(5).quiet().withRequests { it.copy(repairChancePercent = 100, maxOpen = 20) }
        repeat(10) {
            state = state.copy(stormToday = typhoon(state.date.day)).night().withPlayer { it.copy(stamina = 80) }
            val things = state.repairs().map { it.itemId }
            assertEquals(things.toSet().size, things.size, "one a thing: $things")
        }
        // Due days run out, so the board turns over, but never two of a thing.
        val full = farmerOn(5).quiet().withRequests { it.copy(repairChancePercent = 100, maxOpen = 1) }
            .copy(requests = listOf(repair(takenBy = null, dueDay = 9)), nextRequestId = 2)
        assertEquals(1, full.copy(stormToday = typhoon(5)).night().requests.size, "maxOpen is full")
    }

    // Finishing

    @Test
    fun theRefusalsInOrder() {
        val start = farmerOn().withRepair(repair(thing = "water_pump"))
        val finish = Action.FinishRequest(1, spot = "Eatery")
        assertEquals(
            Rejection.NotCertified,
            start.withPlayer { it.copy(trades = null) }.refused(Action.FinishRequest(1, spot = "Market")),
        )
        assertEquals(Rejection.SkillTooLow(Skill.TRADES, 2), start.refused(Action.FinishRequest(1, spot = "Market")))
        val skilled = start.withPlayer { it.copy(skillMilliXp = it.skillMilliXp + xpAt(Skill.TRADES, 2)) }
        assertEquals(
            Rejection.NotHere("Eatery"),
            skilled.withPlayer { it.copy(inventory = Inventory()) }
                .refused(Action.FinishRequest(1, spot = "Market")),
        )
        assertEquals(
            Rejection.NotEnoughGoods(SPARE_PARTS, 0),
            skilled.withPlayer { it.copy(inventory = Inventory(), stamina = 1) }.refused(finish),
        )
        assertEquals(Rejection.TooTired(10, 5), skilled.withPlayer { it.copy(stamina = 5) }.refused(finish))
        val late = skilled.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 30)) }
        assertEquals(Rejection.TooLate(Clock.DAY_LENGTH + 30), late.refused(finish))
        assertNull(skilled.tunables.repairRefusal(skilled.player, skilled.requests.single(), "Eatery"))
        // Not the player's: the usual refusals first.
        assertEquals(Rejection.NotYourRequest(1), farmerOn().withRepair(repair(takenBy = null)).refused(finish))
        assertEquals(Rejection.RequestGone(9), start.refused(Action.FinishRequest(9, spot = "Eatery")))
    }

    @Test
    fun aRepairTakesAPartAnHourAndTenStaminaForThePayPointsAndTradesXp() {
        val start = farmerOn().withRepair()
        val before = start.player
        val done = start.act(Action.FinishRequest(1, spot = "Eatery"))
        val after = done.player
        assertTrue(done.requests.isEmpty(), "off the board")
        assertEquals(1, after.inventory.count(SPARE_PARTS))
        assertEquals(before.clock.minutes + 60, after.clock.minutes)
        assertEquals(before.stamina - 10, after.stamina)
        assertEquals(before.cash + 450, after.cash)
        assertEquals(450, after.flowsToday[MoneyFlow.REQUEST_PAY])
        assertEquals(before.reputation + 1, after.reputation)
        assertEquals(Balance.DEFAULT.friendship.request, after.friendshipWith("mel").points)
        assertTrue(after.friendshipWith("mel").met)
        assertEquals(before.xp(Skill.TRADES) + 30, after.xp(Skill.TRADES), "plain Trades XP, no core bonus")
        assertEquals(before.xp(Skill.FARMING), after.xp(Skill.FARMING))
    }

    @Test
    fun anyoneMayTakeARepair() {
        val open = farmerOn(certified = false, parts = 0).withRepair(repair(takenBy = null))
        val taken = open.act(Action.TakeRequest(1))
        assertEquals(SOLO_PLAYER_ID, taken.requests.single().takenBy)
        assertEquals(Rejection.NotCertified, taken.refused(Action.FinishRequest(1, spot = "Eatery")))
        assertEquals(null, taken.act(Action.DropRequest(1)).requests.single().takenBy)
    }

    // Expiry

    @Test
    fun aTakenRepairExpiresWithANoticeNamingTheThingAndThePlace() {
        val next = farmerOn().quiet().withRequests { it.copy(repairChancePercent = 0) }
            .withRepair(repair(dueDay = 5)).night()
        assertTrue(next.requests.isEmpty())
        assertEquals(
            listOf(Notice(6, NoticeFrom.VILLAGE_HALL, NoticeKind.REQUEST_EXPIRED, listOf("mel", "radio", "Eatery"))),
            next.player.inbox,
        )
        assertEquals(0, next.player.friendshipWith("mel").points, "no hearts lost")
        assertEquals(2L, next.player.inventory.count(SPARE_PARTS), "nothing taken")
    }

    // The save

    @Test
    fun aRepairSurvivesTheSaveAndVersion81LoadsWithTheDefaults() {
        assertEquals(87, SaveCodec.CURRENT_VERSION)
        val state = farmerOn().withRepair(repair(takenBy = null))
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
        val json = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val saved = json.getValue("state").jsonObject
        val tunables = saved.getValue("tunables").jsonObject
        val requests = JsonObject(
            tunables.getValue("requests").jsonObject.filterKeys { !it.startsWith("repair") },
        )
        val old = JsonObject(
            mapOf(
                "version" to JsonPrimitive(81),
                "state" to JsonObject(saved + ("tunables" to JsonObject(tunables + ("requests" to requests)))),
            ),
        ).toString()
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(81, result.fromVersion)
        assertEquals(state, result.state)
        assertEquals(RequestTunables(), result.state.tunables.requests)
    }
}
