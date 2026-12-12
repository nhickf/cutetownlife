package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds.SPARE_PARTS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/** CTL-1021: a player's broken vehicle asked for on the board, fixed at the jeep stop by a certified player. */
class PlayerMechanicsTest {
    private val tri = VehicleKind.TRICYCLE

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.with(id: String, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$id: $action")
        return outcome.state
    }

    private fun GameState.refused(id: String, action: Action): Rejection? {
        val outcome = reduce(this, PlayerAction(id, action))
        if (outcome.rejection != null) assertEquals(this, outcome.state, "a refusal changes nothing")
        return outcome.rejection
    }

    private fun xpAt(level: Int): Long = Balance.XP_FOR_LEVEL[level - 1] * 1_000

    /**
     * Day 5, clear, no storms, 09:00: p1 owns a broken tricycle (condition 30), licensed, ₱5,000; p2 (Mara, another human)
     * is Trades-certified at [level] with [parts] spare parts, 80 stamina, ₱1,000.
     */
    private fun world(level: Int = 2, parts: Long = 2, certified: Boolean = true): GameState =
        GameState.newFarmer(seed = 1).let { state ->
            val owner = state.players.single().copy(
                vehicles = mapOf(tri to Vehicle(tri, condition = 30, broken = true)),
                license = License(sinceDay = 1),
                cash = 5_000,
            )
            val mechanic = GameState.newVendor(seed = 1).players.single().let {
                it.copy(
                    id = "p2",
                    name = "Mara",
                    cash = 1_000,
                    stamina = 80,
                    trades = if (certified) TradesCourse(1, 3, 3, certifiedOn = 3) else null,
                    skillMilliXp = it.skillMilliXp + (Skill.TRADES to xpAt(level)),
                    inventory = if (parts > 0) it.inventory.add(SPARE_PARTS, parts, GameDate(5)) else it.inventory,
                )
            }
            state.copy(
                players = listOf(owner, mechanic).map { it.copy(clock = Clock.at(9, 0)) },
                tunables = state.tunables.copy(stormTenthsPerSeason = emptyMap()),
                date = GameDate(5),
                weather = Weather.CLEAR,
            )
        }

    private val asked = world().act("p1", Action.AskForMechanic(tri))

    private val request: Request get() = assertNotNull(asked.mechanicAsked("p1", tri))

    private val taken = asked.act("p2", Action.TakeRequest(request.id))

    @Test
    fun theNumbersAreTheTickets() {
        val t = RequestTunables()
        assertEquals(2, t.vehicleRepairMotorLevel)
        assertEquals(2, t.vehicleRepairDueDays)
        assertEquals("vehicle:TRICYCLE", vehicleRepairId(tri))
        assertEquals(tri, vehicleOfRepair("vehicle:TRICYCLE"))
        assertNull(vehicleOfRepair("radio"))
        // The call-out (₱250 + parts) less the parts: ₱250 for every kind before inflation.
        VehicleKind.entries.filter { world().tunables.vehicleSpec(it) != null }.forEach {
            assertEquals(250L, world().playerMechanicPay(it), "$it")
        }
    }

    @Test
    fun askingPostsARepairAtTheStopForFree() {
        val before = world()
        assertEquals(
            Request(
                id = before.nextRequestId,
                kind = RequestKind.REPAIR,
                requester = "p1",
                itemId = "vehicle:TRICYCLE",
                count = 0,
                pay = 250,
                postedOn = 5,
                dueDay = 6,
                place = TERMINAL_PLACE,
                fromPlayer = "p1",
            ),
            request,
        )
        assertEquals(before.nextRequestId + 1, asked.nextRequestId)
        assertEquals(before.p("p1").clock, asked.p("p1").clock)
        assertEquals(before.p("p1").cash, asked.p("p1").cash)
        assertEquals(before.p("p1").stamina, asked.p("p1").stamina)
    }

    @Test
    fun askingIsRefusedInOrder() {
        assertEquals(Rejection.NoVehicle, world().refused("p2", Action.AskForMechanic(tri)))
        assertEquals(
            Rejection.NotBroken(tri),
            world().with("p1") { it.copy(vehicles = mapOf(tri to Vehicle(tri, condition = 30))) }
                .refused("p1", Action.AskForMechanic(tri)),
        )
        assertEquals(Rejection.MechanicAsked(tri), asked.refused("p1", Action.AskForMechanic(tri)))
        assertEquals(Rejection.NoMechanic, world(certified = false).refused("p1", Action.AskForMechanic(tri)))
        // The owner's own certificate doesn't count: another human must hold one.
        val selfOnly = world(certified = false).with("p1") { it.copy(trades = TradesCourse(1, 3, 3, certifiedOn = 3)) }
        assertEquals(Rejection.NoMechanic, selfOnly.refused("p1", Action.AskForMechanic(tri)))
        // An AI neighbour's certificate doesn't count either.
        val aiOnly = world().with("p2") { it.copy(human = false) }
        assertEquals(Rejection.NoMechanic, aiOnly.refused("p1", Action.AskForMechanic(tri)))
    }

    @Test
    fun theOwnerCantTakeTheirOwnRequest() {
        assertEquals(Rejection.OwnRequest(request.id), asked.refused("p1", Action.TakeRequest(request.id)))
        assertEquals(request.copy(takenBy = "p2"), taken.requests.single { it.id == request.id })
    }

    @Test
    fun fixingRefusalsInOrder() {
        fun refusal(state: GameState, spot: String? = TERMINAL_PLACE) =
            state.refused("p2", Action.FinishRequest(request.id, spot))
        assertEquals(Rejection.NotYourRequest(request.id), refusal(asked))
        assertEquals(Rejection.NotCertified, refusal(taken.with("p2") { it.copy(trades = null) }))
        // A tricycle is a motor vehicle: Trades 2.
        assertEquals(
            Rejection.SkillTooLow(Skill.TRADES, 2),
            refusal(taken.with("p2") { it.copy(skillMilliXp = it.skillMilliXp + (Skill.TRADES to xpAt(1))) }),
        )
        assertEquals(Rejection.NotHere(TERMINAL_PLACE), refusal(taken, spot = "Eatery"))
        assertEquals(
            Rejection.NotEnoughGoods(SPARE_PARTS, 0),
            refusal(taken.with("p2") { it.copy(inventory = it.inventory.take(SPARE_PARTS, 2).first) }),
        )
        assertIs<Rejection.TooTired>(refusal(taken.with("p2") { it.copy(stamina = 5) }))
        assertIs<Rejection.TooLate>(refusal(taken.with("p2") { it.copy(clock = Clock(Clock.DAY_LENGTH - 30)) }))
        // The owner fixed it meanwhile some other way: the request is gone.
        val runs = taken.with("p1") { it.copy(vehicles = mapOf(tri to Vehicle(tri, condition = 30))) }
        assertEquals(Rejection.RequestGone(request.id), refusal(runs))
    }

    @Test
    fun aBicycleOrKaritonNeedsOnlyTrades1() {
        listOf(VehicleKind.BICYCLE, VehicleKind.KARITON).forEach { kind ->
            val state = world(level = 1).with("p1") {
                it.copy(vehicles = mapOf(kind to Vehicle(kind, condition = 10, broken = true)))
            }.act("p1", Action.AskForMechanic(kind))
            val r = assertNotNull(state.mechanicAsked("p1", kind))
            assertEquals(1, state.tunables.repairLevel(r))
            val done = state.act("p2", Action.TakeRequest(r.id)).act("p2", Action.FinishRequest(r.id, TERMINAL_PLACE))
            assertEquals(Vehicle(kind, condition = 100), done.p("p1").vehicles.getValue(kind))
        }
    }

    @Test
    fun fixingPaysTheMechanicFromTheOwnerAndFixesTheVehicle() {
        val done = taken.act("p2", Action.FinishRequest(request.id, TERMINAL_PLACE))
        val t = done.tunables.requests
        val mechanic = done.p("p2")
        val owner = done.p("p1")
        assertTrue(done.requests.none { it.id == request.id })
        assertEquals(Vehicle(tri, condition = 100), owner.vehicles.getValue(tri))
        // The transfer.
        assertEquals(1_250L, mechanic.cash)
        assertEquals(250L, mechanic.flowsToday[MoneyFlow.PLAYER_TO_PLAYER])
        assertEquals(4_750L, owner.cash)
        assertEquals(-250L, owner.flowsToday[MoneyFlow.BOARD_PURCHASES])
        // The mechanic's work: a spare part, time, stamina, Trades XP (plain).
        assertEquals(1L, mechanic.inventory.count(SPARE_PARTS))
        assertEquals(taken.p("p2").clock + t.repairMinutes, mechanic.clock)
        assertEquals(taken.p("p2").stamina - t.repairStamina, mechanic.stamina)
        assertEquals(
            taken.p("p2").skillMilliXp.getValue(Skill.TRADES) + t.repairXp * 1_000,
            mechanic.skillMilliXp.getValue(Skill.TRADES),
        )
        // The owner's notice, dated today.
        assertEquals(
            Notice(5, NoticeFrom.VILLAGE_HALL, NoticeKind.VEHICLE_FIXED, listOf("TRICYCLE", "p2", "250")),
            owner.inbox.last(),
        )
        // The owner didn't spend time.
        assertEquals(taken.p("p1").clock, owner.clock)
    }

    @Test
    fun anOwnerShortOfCashGoesIntoDebt() {
        val poor = taken.with("p1") { it.copy(cash = 100, debt = 0) }
        val owner = poor.act("p2", Action.FinishRequest(request.id, TERMINAL_PLACE)).p("p1")
        assertEquals(0L, owner.cash)
        assertEquals(150L, owner.debt)
        assertEquals(poor.p("p1").unpaidRentDays, owner.unpaidRentDays, "not rent")
    }

    @Test
    fun theOwnersOwnRepairTakesTheRequestDown() {
        val called = taken.act("p1", Action.CallMechanic(tri))
        assertNull(called.mechanicAsked("p1", tri))
        assertEquals(
            Rejection.RequestGone(request.id),
            called.refused("p2", Action.FinishRequest(request.id, TERMINAL_PLACE)),
        )
        // At the Hardware Store too (08:00 on).
        val store = asked.with("p1") { it.copy(clock = Clock.at(10, 0)) }.act("p1", Action.RepairVehicle(tri))
        assertNull(store.mechanicAsked("p1", tri))
        // A refused repair leaves it up.
        val broke = asked.with("p1") { it.copy(cash = 0) }
        assertNotNull(broke.refused("p1", Action.CallMechanic(tri)))
        assertNotNull(broke.mechanicAsked("p1", tri))
    }

    @Test
    fun anUntakenRequestExpiresAfterTwoDays() {
        val night1 = asked.act("p1", Action.Sleep).act("p2", Action.Sleep)
        assertNotNull(night1.mechanicAsked("p1", tri), "still up on day 6")
        val night2 = night1.act("p1", Action.Sleep).act("p2", Action.Sleep)
        assertNull(night2.mechanicAsked("p1", tri), "down the night of day 6")
    }

    @Test
    fun aTakenRequestThatExpiresTellsTheTakerOnly() {
        val night1 = taken.act("p1", Action.Sleep).act("p2", Action.Sleep)
        val night2 = night1.act("p1", Action.Sleep).act("p2", Action.Sleep)
        assertNull(night2.mechanicAsked("p1", tri), "down the night of day 6")
        val notice = night2.p("p2").inbox.single { it.kind == NoticeKind.REQUEST_EXPIRED }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf("p1", vehicleRepairId(tri)), notice.args.take(2))
        assertTrue(night2.p("p1").inbox.none { it.kind == NoticeKind.REQUEST_EXPIRED }, "the owner gets none")
    }

    @Test
    fun villagersRepairsAreUnchanged() {
        val radio = Request(1, RequestKind.REPAIR, "mel", "radio", 0, 450, 5, 6, place = "Eatery")
        assertNull(radio.fromPlayer)
        assertEquals(1, world().tunables.repairLevel(radio))
        assertEquals(3, world().tunables.repairLevel(radio.copy(itemId = "wiring")))
    }

    @Test
    fun theRequestSurvivesTheSaveAndVersion82Loads() {
        assertEquals(92, SaveCodec.CURRENT_VERSION)
        assertEquals(DecodeResult.Ok(taken, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(taken)))
        val plain = world().copy(
            requests = listOf(Request(1, RequestKind.REPAIR, "mel", "radio", 0, 450, 5, 6, place = "Eatery")),
            nextRequestId = 2,
        )
        val json = Json.parseToJsonElement(SaveCodec.encode(plain)).jsonObject
        val saved = json.getValue("state").jsonObject
        val requests = saved.getValue("requests").jsonArray.map { JsonObject(it.jsonObject - "fromPlayer") }
        val old = JsonObject(
            mapOf(
                "version" to JsonPrimitive(82),
                "state" to JsonObject(saved + ("requests" to kotlinx.serialization.json.JsonArray(requests))),
            ),
        ).toString()
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old))
        assertEquals(82, result.fromVersion)
        assertEquals(plain, result.state)
        assertNull(result.state.requests.single().fromPlayer)
    }
}
