package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-1014: hauling deliveries (D-1503): HAUL requests rolled, loaded on a vehicle, delivered, expired; saved. */
class HaulingTest {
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

    private fun GameState.hauls(): List<Request> = requests.filter { it.kind == RequestKind.HAUL }

    /** A licensed farmer on [day], 09:00, clear, no storms, with a tricycle and a bicycle, riding [riding]. */
    private fun farmerOn(day: Int = 5, riding: VehicleKind? = VehicleKind.TRICYCLE): GameState {
        val farmer = GameState.newFarmer(seed = 1).noTownProjects()
        return farmer.copy(
            date = GameDate(day),
            weather = Weather.CLEAR,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        ).withPlayer {
            it.copy(
                clock = Clock.at(9, 0),
                license = License(sinceDay = 1),
                vehicles = mapOf(
                    VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE),
                    VehicleKind.BICYCLE to Vehicle(VehicleKind.BICYCLE),
                    VehicleKind.KARITON to Vehicle(VehicleKind.KARITON),
                ),
                riding = riding,
            )
        }
    }

    private fun haul(
        id: Int = 1,
        kg: Long = 120,
        from: String = "Market",
        to: String = "Eatery",
        takenBy: String? = SOLO_PLAYER_ID,
        dueDay: Int = 6,
        pickedUp: Boolean = false,
    ) = Request(
        id = id,
        kind = RequestKind.HAUL,
        requester = "rosa",
        itemId = "rice",
        count = kg,
        pay = 180,
        postedOn = 5,
        dueDay = dueDay,
        takenBy = takenBy,
        place = from,
        to = to,
        pickedUp = pickedUp,
    )

    private fun GameState.withHaul(request: Request = haul()) = copy(requests = listOf(request), nextRequestId = 2)

    /** No other requests roll at night, so a test sees only its own. */
    private fun GameState.quiet(): GameState = withRequests {
        it.copy(perDayMin = 0, perDayMax = 0, fixChancePercent = 0, haulChancePercent = 0)
    }.let { s -> s.copy(tunables = s.tunables.copy(drama = s.tunables.drama.copy(lostChancePercent = 0))) }

    @Test
    fun theTunablesAreTheTickets() {
        val t = RequestTunables()
        assertEquals(40, t.haulChancePercent)
        assertEquals(40 to 300, t.haulKgMin to t.haulKgMax)
        assertEquals(150L to 300L, t.haulCentavosPerKg to t.haulAreaCentavosPerKg)
        assertEquals(20L, t.haulMinPesos)
        assertEquals(1 to 2, t.haulDueDaysMin to t.haulDueDaysMax)
        assertEquals(10, t.haulLoadMinutes)
        assertEquals(10L, t.haulXp)
        assertEquals(RIDE_PLACES, HAUL_TO)
        assertEquals(RIDE_PLACES + "quarry", HAUL_FROM)
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT, "the numbers live in Tunables.requests")
    }

    // The roll

    private fun GameState.night(): GameState = act(Action.Sleep)

    @Test
    fun aHaulFortyPercentOfMornings() {
        val posted = (1..400).count { day -> farmerOn(day).night().hauls().isNotEmpty() }
        assertTrue(posted in 120..200, "$posted of 400")
        assertTrue(
            (1..50).none { day ->
                farmerOn(day).withRequests { it.copy(haulChancePercent = 0) }.night().hauls().isNotEmpty()
            },
        )
    }

    @Test
    fun eachHaulNamesAVillagerAGoodTheKgThePlacesThePayAndTheDueDay() {
        val present = Villagers.ALL.filter { it.present }.map { it.id }.toSet()
        val froms = mutableSetOf<String>()
        val kgs = mutableSetOf<Long>()
        (5..200).forEach { day ->
            val state = farmerOn(day).withRequests { it.copy(haulChancePercent = 100) }.night()
            val h = state.hauls().single()
            assertEquals(day + 1, h.postedOn)
            assertTrue(h.requester in present, h.requester)
            assertTrue(h.itemId in Wholesale.goods(state.tunables), h.itemId)
            assertEquals(ItemUnit.KG, Catalog.item(h.itemId).unit)
            assertTrue(h.count in 40L..300L && h.count % 10 == 0L, "${h.count}")
            assertTrue(h.place in HAUL_FROM, "${h.place}")
            assertTrue(h.to in HAUL_TO && h.to != h.place, "${h.to}")
            assertEquals(state.tunables.haulPay(h.place!!, h.count), h.pay)
            assertTrue(h.dueDay - h.postedOn + 1 in 1..2, "$h")
            assertNull(h.takenBy)
            assertFalse(h.pickedUp)
            froms += h.place!!
            kgs += h.count
        }
        assertEquals(HAUL_FROM.toSet(), froms)
        assertTrue(40L in kgs || 300L in kgs, "the range's ends come up")
    }

    @Test
    fun oneHaulAtATimeAndTheBoardsRoomCounts() {
        val always = farmerOn(10).withRequests { it.copy(haulChancePercent = 100) }
        assertEquals(1, always.night().hauls().size)
        val one = always.withHaul(haul(dueDay = 30, takenBy = null))
        assertEquals(listOf(1), one.night().hauls().map { it.id })
        val full = always.withRequests { it.copy(maxOpen = 0) }
        assertTrue(full.night().requests.isEmpty())
    }

    @Test
    fun noHaulWithoutAHuman() {
        val brains = farmerOn(10).withRequests { it.copy(haulChancePercent = 100) }
            .withPlayer { it.copy(human = false, difficulty = Difficulty.NORMAL) }
        assertTrue(brains.night().requests.isEmpty())
    }

    @Test
    fun haulRollsAreTheirOwnAndLeaveTheOtherRequestsAlone() {
        fun on(chance: Int) = farmerOn(10).withRequests { it.copy(maxOpen = 20, haulChancePercent = chance) }
        val with = on(100).night()
        val without = on(0).night()
        fun List<Request>.others() = filter { it.kind != RequestKind.HAUL }
            .map { listOf(it.kind, it.requester, it.itemId, it.count, it.place) }
        assertEquals(1, with.hauls().size)
        assertEquals(without.requests.others(), with.requests.others())
        assertEquals(without.rngState, with.rngState, "the shared stream doesn't move")
        val again = on(100).copy(rngState = 999).night()
        assertEquals(with.hauls().map { it.copy(id = 0) }, again.hauls().map { it.copy(id = 0) })
    }

    @Test
    fun payIsByTheKgRoundedToTenPesosWithAFloorAndTheQuarryRate() {
        val t = Balance.DEFAULT
        assertEquals(60L, t.haulPay("Market", 40)) // 40 × ₱1.50
        assertEquals(200L, t.haulPay("Market", 130)) // ₱195 rounds half up
        assertEquals(450L, t.haulPay("Plaza", 300))
        assertEquals(390L, t.haulPay("quarry", 130)) // ₱3 a kg from the quarry
        assertEquals(900L, t.haulPay("quarry", 300))
        assertEquals(20L, t.haulPay("Market", 5)) // ₱7.50 is under the floor
        assertEquals(20L, t.haulPay("Market", 10))
    }

    // Loading

    @Test
    fun loadingAtTheFromPlaceTakesTenMinutesAndKeepsTheGoodsOffTheBag() {
        val state = farmerOn().withHaul()
        val before = state.player
        val loaded = state.act(Action.PickUpHaul(1, spot = "Market"))
        assertTrue(loaded.requests.single().pickedUp)
        assertEquals(before.clock + 10, loaded.player.clock)
        assertEquals(before.stamina, loaded.player.stamina)
        assertEquals(before.inventory, loaded.player.inventory)
        assertEquals(before.cash, loaded.player.cash)
    }

    @Test
    fun pickUpRefusals() {
        val state = farmerOn().withHaul()
        assertEquals(Rejection.NotHere("Market"), state.refused(Action.PickUpHaul(1, spot = "Eatery")))
        assertEquals(Rejection.NotHere("Market"), state.refused(Action.PickUpHaul(1)))
        val walking = farmerOn(riding = null).withHaul()
        assertEquals(Rejection.NotRiding, walking.refused(Action.PickUpHaul(1, spot = "Market")))
        val bike = farmerOn(riding = VehicleKind.BICYCLE).withHaul()
        assertEquals(Rejection.CargoTooSmall(120, 30), bike.refused(Action.PickUpHaul(1, spot = "Market")))
        val kariton = farmerOn(riding = VehicleKind.KARITON).withHaul()
        assertEquals(Rejection.CargoTooSmall(120, 60), kariton.refused(Action.PickUpHaul(1, spot = "Market")))
        // 150 kg on the tricycle: exactly full is fine, a kg more isn't.
        assertNull(farmerOn().withHaul(haul(kg = 150)).refused(Action.PickUpHaul(1, spot = "Market")))
        assertEquals(
            Rejection.CargoTooSmall(160, 150),
            farmerOn().withHaul(haul(kg = 160)).refused(Action.PickUpHaul(1, spot = "Market")),
        )
        val open = farmerOn().withHaul(haul(takenBy = null))
        assertEquals(Rejection.NotYourRequest(1), open.refused(Action.PickUpHaul(1, spot = "Market")))
        assertEquals(Rejection.RequestGone(9), state.refused(Action.PickUpHaul(9, spot = "Market")))
        val bring = farmerOn().withHaul(haul().copy(kind = RequestKind.BRING, place = null, to = null))
        assertEquals(Rejection.NotAHaul(1), bring.refused(Action.PickUpHaul(1, spot = "Market")))
        val loaded = state.act(Action.PickUpHaul(1, spot = "Market"))
        assertEquals(Rejection.HaulLoaded(1), loaded.refused(Action.PickUpHaul(1, spot = "Market")))
        assertEquals(Rejection.HaulLoaded(1), loaded.refused(Action.DropRequest(1)))
        val late = state.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 5)) }
        assertEquals(Rejection.TooLate(Clock.DAY_LENGTH + 5), late.refused(Action.PickUpHaul(1, spot = "Market")))
        // The screen's check reads the same.
        assertEquals(Rejection.NotRiding, state.tunables.pickUpRefusal(walking.player, haul(), "Market"))
        assertNull(state.tunables.pickUpRefusal(state.player, haul(), "Market"))
    }

    @Test
    fun aQuarryHaulLoadsOnlyAtTheQuarry() {
        val inVillage = farmerOn().withHaul(haul(from = "quarry"))
        assertEquals(Rejection.NotHere("quarry"), inVillage.refused(Action.PickUpHaul(1, spot = "quarry")))
        val atQuarry = inVillage.withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }
        assertEquals(Rejection.NotHere("quarry"), atQuarry.refused(Action.PickUpHaul(1, spot = "Market")))
        val loaded = atQuarry.act(Action.PickUpHaul(1, spot = "quarry"))
        assertTrue(loaded.requests.single().pickedUp)
        // Delivered in the village only: back from the quarry first.
        assertEquals(Rejection.NotHere("Eatery"), loaded.refused(Action.FinishRequest(1, spot = "Eatery")))
        // A village pick-up isn't made from the quarry either.
        val villageHaul = farmerOn().withHaul().withPlayer { it.copy(mining = it.mining.copy(atQuarry = true)) }
        assertEquals(Rejection.NotHere("Market"), villageHaul.refused(Action.PickUpHaul(1, spot = "Market")))
    }

    // Delivering

    private fun loaded(riding: VehicleKind = VehicleKind.TRICYCLE, kg: Long = 50): GameState =
        farmerOn(riding = riding).withHaul(haul(kg = kg, pickedUp = true))

    @Test
    fun deliveringPaysAndTakesHalfTheVehiclesCrossing() {
        val state = loaded()
        val before = state.player
        val done = state.act(Action.FinishRequest(1, spot = "Eatery"))
        val after = done.player
        assertTrue(done.requests.isEmpty())
        assertEquals(before.clock + 4, after.clock, "the tricycle crosses in 8 min")
        assertEquals(before.stamina, after.stamina)
        assertEquals(before.cash + 180, after.cash)
        assertEquals(180, after.flowsToday[MoneyFlow.REQUEST_PAY])
        assertEquals(100, after.friendshipWith("rosa").points)
        assertTrue(after.friendshipWith("rosa").met)
        assertEquals(1, after.reputation)
        val labor = (after.skillMilliXp[Skill.LABOR] ?: 0) - (before.skillMilliXp[Skill.LABOR] ?: 0)
        assertEquals(10_000, labor, "10 Labor XP (a farmer's core skill is Farming)")
        assertEquals(before.skillMilliXp[Skill.FARMING], after.skillMilliXp[Skill.FARMING])
        assertEquals(before.inventory, after.inventory)
    }

    @Test
    fun deliveryTimeByVehicle() {
        fun minutes(state: GameState) = state.act(Action.FinishRequest(1, spot = "Eatery")).player.clock.minutes -
            state.player.clock.minutes
        assertEquals(10, minutes(loaded(VehicleKind.KARITON)), "the kariton crosses in 20")
        assertEquals(6, minutes(loaded(VehicleKind.BICYCLE, kg = 30)), "the bicycle in 12")
        assertEquals(4, minutes(loaded(VehicleKind.TRICYCLE)))
        val worn = loaded().withPlayer {
            it.copy(vehicles = it.vehicles + (VehicleKind.TRICYCLE to Vehicle(VehicleKind.TRICYCLE, condition = 40)))
        }
        assertEquals(10, minutes(worn), "a worn one goes at walking pace (20 min across)")
        assertEquals(10, worn.tunables.haulMinutes(worn.player))
        assertEquals(0, farmerOn(riding = null).tunables.haulMinutes(farmerOn(riding = null).player))
    }

    @Test
    fun deliveryRefusals() {
        val state = loaded()
        assertEquals(Rejection.NotHere("Eatery"), state.refused(Action.FinishRequest(1, spot = "Market")))
        assertEquals(Rejection.NotHere("Eatery"), state.refused(Action.FinishRequest(1)))
        val notLoaded = farmerOn().withHaul()
        assertEquals(Rejection.HaulNotLoaded(1), notLoaded.refused(Action.FinishRequest(1, spot = "Eatery")))
        val walked = state.withPlayer { it.copy(riding = null) }
        assertEquals(Rejection.NotRiding, walked.refused(Action.FinishRequest(1, spot = "Eatery")))
        val bike = state.withPlayer { it.copy(riding = VehicleKind.BICYCLE) }
        assertEquals(Rejection.CargoTooSmall(50, 30), bike.refused(Action.FinishRequest(1, spot = "Eatery")))
        val late = state.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 2)) }
        assertEquals(Rejection.TooLate(Clock.DAY_LENGTH + 2), late.refused(Action.FinishRequest(1, spot = "Eatery")))
        assertNull(state.tunables.deliverRefusal(state.player, state.requests.single(), "Eatery"))
    }

    // Expiry

    @Test
    fun anUnloadedHaulExpiresWithANoticeNamingBothPlaces() {
        val state = farmerOn().quiet().withHaul(haul(dueDay = 5))
        val next = state.night()
        assertTrue(next.requests.isEmpty())
        assertEquals(
            listOf(
                Notice(
                    6,
                    NoticeFrom.VILLAGE_HALL,
                    NoticeKind.REQUEST_EXPIRED,
                    listOf("rosa", "rice", "Market", "Eatery"),
                ),
            ),
            next.player.inbox,
        )
        assertEquals(0, next.player.friendshipWith("rosa").points, "no hearts lost")
    }

    @Test
    fun aLoadedHaulThatExpiresTakesTheGoodsBackToNobody() {
        val state = farmerOn().quiet().withHaul(haul(dueDay = 5)).act(Action.PickUpHaul(1, spot = "Market"))
        val before = state.player
        val next = state.night()
        assertTrue(next.requests.isEmpty())
        assertEquals(listOf("rosa", "rice", "Market", "Eatery"), next.player.inbox.single().args)
        assertEquals(before.inventory.count("rice"), next.player.inventory.count("rice"), "never the player's")
        assertEquals(0L, next.lastNight!!.players.single().flows[MoneyFlow.REQUEST_PAY] ?: 0L)
        // Not due yet: it stays loaded overnight.
        val kept = farmerOn().quiet().withHaul(haul(dueDay = 6)).act(Action.PickUpHaul(1, spot = "Market")).night()
        assertTrue(kept.requests.single().pickedUp)
    }

    // Save

    @Test
    fun haulsSurviveASave() {
        val state = farmerOn().withHaul(haul(pickedUp = true)).withRequests { it.copy(haulXp = 12) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion79SaveLoadsWithTheHaulDefaults() {
        assertEquals(83, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(1).copy(
            requests = listOf(haul().copy(kind = RequestKind.BRING, place = null, to = null)),
            nextRequestId = 2,
        )
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val saved = root.getValue("state").jsonObject
        val tunables = saved.getValue("tunables").jsonObject
        val oldRequests = JsonObject(tunables.getValue("requests").jsonObject.filterKeys { !it.startsWith("haul") })
        val oldList = kotlinx.serialization.json.JsonArray(
            saved.getValue("requests").let { it as kotlinx.serialization.json.JsonArray }.map { r ->
                JsonObject(r.jsonObject.filterKeys { it != "to" && it != "pickedUp" })
            },
        )
        val old = JsonObject(
            root + ("version" to JsonPrimitive(79)) + (
                "state" to JsonObject(
                    saved + ("requests" to oldList) + (
                        "tunables" to JsonObject(
                            tunables + ("requests" to oldRequests),
                        )
                        ),
                )
                ),
        )
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(79, result.fromVersion)
        assertEquals(RequestTunables(), result.state.tunables.requests)
        assertTrue(result.state.requests.none { it.kind == RequestKind.HAUL || it.pickedUp || it.to != null })
        assertEquals(state, result.state)
    }
}
