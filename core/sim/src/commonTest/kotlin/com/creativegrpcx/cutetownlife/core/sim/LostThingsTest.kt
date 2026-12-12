package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

/** CTL-957: lost things (D-1404): FIND requests posted some mornings, found at a place, expired, a reporter's tip; saved. */
class LostThingsTest {
    private val GameState.player: Player get() = players.first()

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == SOLO_PLAYER_ID) change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, action).rejection

    private fun GameState.withDrama(change: (DramaTunables) -> DramaTunables) =
        copy(tunables = tunables.copy(drama = change(tunables.drama)))

    private fun farmerOn(day: Int = 3): GameState {
        val farmer = GameState.newFarmer(seed = 1).noTownProjects()
        return farmer.copy(date = GameDate(day), tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()))
    }

    private fun GameState.withRequests(t: RequestTunables) = copy(tunables = tunables.copy(requests = t))

    private fun GameState.sleep(): GameState = act(Action.Sleep)

    private fun GameState.finds(): List<Request> = requests.filter { it.kind == RequestKind.FIND }

    private fun find(id: Int = 1, place: String = "Plaza", takenBy: String? = SOLO_PLAYER_ID, dueDay: Int = 5) =
        Request(
            id = id,
            kind = RequestKind.FIND,
            requester = "mel",
            itemId = "camera",
            count = 0,
            pay = 300,
            postedOn = 3,
            dueDay = dueDay,
            takenBy = takenBy,
            place = place,
        )

    /** A farmer on day 3 with the FIND request 1 (Mel's camera at the plaza), taken. */
    private fun taken(): GameState = farmerOn().copy(requests = listOf(find()), nextRequestId = 2)

    @Test
    fun theTunablesAreTheTickets() {
        val d = DramaTunables()
        assertEquals(10, d.lostChancePercent)
        assertEquals(200L to 400L, d.findPayMin to d.findPayMax)
        assertEquals(2 to 3, d.findDueDaysMin to d.findDueDaysMax)
        assertEquals(30 to 5, d.findMinutes to d.findStamina)
        assertEquals(10L, d.findXp)
        assertEquals(listOf("camera", "keys", "hat", "scarf", "notebook", "ball"), LOST_THINGS)
        assertEquals(listOf("Plaza", "Playground", "River", "Fishing dock"), FIND_PLACES)
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT, "the numbers live in Tunables.drama") // CTL-980 took the last
    }

    // Posting

    private fun postedOver(mornings: Int, change: (DramaTunables) -> DramaTunables = { it }): Int =
        (1..mornings).sumOf { day -> farmerOn(day).withDrama(change).sleep().finds().size }

    @Test
    fun aLostThingTenPercentOfMorningsHalfOnLowNoneOff() {
        val normal = postedOver(400)
        assertTrue(normal in 20..65, "$normal of 400")
        val low = postedOver(400) { it.copy(incidents = IncidentLevel.LOW) }
        assertTrue(low in 6..35, "$low of 400")
        assertTrue(low < normal)
        assertEquals(0, postedOver(400) { it.copy(incidents = IncidentLevel.OFF) })
        assertEquals(10, farmerOn().tunables.lostChancePercent())
        assertEquals(5, farmerOn().withDrama { it.copy(incidents = IncidentLevel.LOW) }.tunables.lostChancePercent())
        assertEquals(0, farmerOn().withDrama { it.copy(incidents = IncidentLevel.OFF) }.tunables.lostChancePercent())
    }

    @Test
    fun eachFindNamesAPresentVillagerAThingAPlaceThePayAndTheDueDay() {
        val always: (DramaTunables) -> DramaTunables = { it.copy(lostChancePercent = 100) }
        val places = mutableSetOf<String>()
        val things = mutableSetOf<String>()
        val present = Villagers.ALL.filter { it.present }.map { it.id }.toSet()
        (5..120).forEach { day ->
            val find = farmerOn(day).withDrama(always).sleep().finds().single()
            assertEquals(day + 1, find.postedOn)
            assertTrue(find.requester in present, find.requester)
            assertTrue(find.itemId in LOST_THINGS, find.itemId)
            assertTrue(find.place in FIND_PLACES, "${find.place}")
            assertEquals(0, find.count)
            assertTrue(find.pay in 200L..400L && find.pay % 10 == 0L, "${find.pay}")
            assertTrue(find.dueDay - find.postedOn + 1 in 2..3, "$find")
            assertNull(find.takenBy)
            places += find.place!!
            things += find.itemId
        }
        assertEquals(FIND_PLACES.toSet(), places)
        assertEquals(LOST_THINGS.toSet(), things)
    }

    @Test
    fun oneFindOpenAtATimeAndTheBoardsRoomCounts() {
        val always = farmerOn(10).withDrama { it.copy(lostChancePercent = 100) }
        assertEquals(1, always.sleep().finds().size)
        // One already on the board (taken or not): no second.
        val one = always.copy(requests = listOf(find(dueDay = 30, takenBy = null)), nextRequestId = 2)
        assertEquals(listOf(1), one.sleep().finds().map { it.id })
        // A full board posts none.
        val full = always.withRequests(RequestTunables(maxOpen = 0))
        assertTrue(full.sleep().requests.isEmpty())
    }

    @Test
    fun noFindWithoutAHuman() {
        val brains = farmerOn(10).withDrama { it.copy(lostChancePercent = 100) }
            .withPlayer { it.copy(human = false, difficulty = Difficulty.NORMAL) }
        assertTrue(brains.sleep().requests.isEmpty())
    }

    @Test
    fun findRollsAreTheirOwnAndLeaveTheOtherRequestsAlone() {
        val roomy = RequestTunables(maxOpen = 20)
        fun on(chance: Int) = farmerOn(10).withRequests(roomy).withDrama { it.copy(lostChancePercent = chance) }
        val with = on(100).sleep()
        val without = on(0).sleep()
        fun List<Request>.others() = filter {
            it.kind != RequestKind.FIND
        }.map { Triple(it.requester, it.itemId, it.place) }
        assertEquals(1, with.finds().size)
        assertEquals(without.requests.others(), with.requests.others())
        assertEquals(without.rngState, with.rngState, "the shared stream doesn't move")
        val again = on(100).copy(rngState = 999).sleep()
        assertEquals(with.finds().map { it.place to it.pay }, again.finds().map { it.place to it.pay })
    }

    // Finishing

    @Test
    fun findingAtThePlaceTakesHalfAnHourAndStaminaAndPays() {
        val state = taken()
        val before = state.player
        val done = state.act(Action.FinishRequest(1, spot = "Plaza"))
        val after = done.player
        assertTrue(done.requests.isEmpty())
        assertEquals(before.clock + 30, after.clock)
        assertEquals(before.stamina - 5, after.stamina)
        assertEquals(before.cash + 300, after.cash)
        assertEquals(300, after.flowsToday[MoneyFlow.REQUEST_PAY])
        assertEquals(100, after.friendshipWith("mel").points)
        assertTrue(after.friendshipWith("mel").met)
        assertEquals(1, after.reputation)
        // 10 XP in the core skill, +25% as for a BRING.
        val farming = (after.skillMilliXp[Skill.FARMING] ?: 0) - (before.skillMilliXp[Skill.FARMING] ?: 0)
        assertEquals(12_500, farming)
        assertEquals(before.skillMilliXp[Skill.LABOR], after.skillMilliXp[Skill.LABOR])
    }

    @Test
    fun refusals() {
        val state = taken()
        assertEquals(Rejection.NotHere("Plaza"), state.refused(Action.FinishRequest(1, spot = "River")))
        assertEquals(Rejection.NotHere("Plaza"), state.refused(Action.FinishRequest(1)))
        val tired = state.withPlayer { it.copy(stamina = 4) }
        assertEquals(Rejection.TooTired(5, 4), tired.refused(Action.FinishRequest(1, spot = "Plaza")))
        val late = state.withPlayer { it.copy(clock = Clock(Clock.DAY_LENGTH - 20)) }
        assertEquals(Rejection.TooLate(Clock.DAY_LENGTH + 10), late.refused(Action.FinishRequest(1, spot = "Plaza")))
        val open = farmerOn().copy(requests = listOf(find(takenBy = null)), nextRequestId = 2)
        assertEquals(Rejection.NotYourRequest(1), open.refused(Action.FinishRequest(1, spot = "Plaza")))
        // The screen's check reads the same, with the FIND's own cost.
        assertEquals(Rejection.TooTired(5, 4), tired.tunables.fixRefusal(tired.player, find(), "Plaza"))
        assertNull(state.tunables.fixRefusal(state.player, find(), "Plaza"))
        assertEquals(Cost(30, 5), state.tunables.placeCost(find()))
    }

    @Test
    fun aTakenFindLeavesTheNightOfItsDueDayWithANoticeNamingThePlace() {
        val state = farmerOn(5).copy(requests = listOf(find(dueDay = 5)), nextRequestId = 2)
            .withRequests(RequestTunables(perDayMin = 0, perDayMax = 0, fixChancePercent = 0, haulChancePercent = 0))
            .withDrama { it.copy(lostChancePercent = 0) }
        val next = state.sleep()
        assertTrue(next.requests.isEmpty())
        assertEquals(
            listOf(Notice(6, NoticeFrom.VILLAGE_HALL, NoticeKind.REQUEST_EXPIRED, listOf("mel", "camera", "Plaza"))),
            next.player.inbox,
        )
        assertEquals(0, next.player.friendshipWith("mel").points, "no hearts lost")
    }

    // The reporter's tip

    @Test
    fun aFoundThingIsATipForEveryReporter() {
        val base = taken().withPlayer { it.copy(reporter = Reporter(5)) }
        val other = base.player.copy(id = "p2", human = true, reporter = Reporter(5))
        val bystander = base.player.copy(id = "p3", human = true, reporter = null)
        val state = base.copy(players = base.players + other + bystander)
        val done = state.act(Action.FinishRequest(1, spot = "Plaza"))
        listOf(SOLO_PLAYER_ID, "p2").forEach { id ->
            val lead = done.players.first { it.id == id }.reporter!!.leads.single()
            assertEquals(LeadKind.TIP, lead.kind)
            assertEquals("mel", lead.subject)
            assertEquals("mel", lead.witness)
            assertEquals(3, lead.day)
            assertEquals(3 + NewsTunables().leadDays, lead.expires)
        }
        assertNull(done.players.first { it.id == "p3" }.reporter)
        // Nobody a reporter: no leads, nothing else changes.
        val plain = taken().act(Action.FinishRequest(1, spot = "Plaza"))
        assertNull(plain.player.reporter)
        // A refused find writes no lead.
        val tired = base.withPlayer { it.copy(stamina = 0) }
        assertEquals(base.player.reporter, reduce(tired, Action.FinishRequest(1, spot = "Plaza")).state.player.reporter)
    }

    // Save

    @Test
    fun findsSurviveASave() {
        val state = taken().copy(requests = listOf(find(), find(2, "River", takenBy = null)), nextRequestId = 3)
            .withDrama { it.copy(findPayMax = 500) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion52SaveLoadsWithTheLostThingDefaults() {
        assertEquals(85, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(1)
        val root = Json.parseToJsonElement(SaveCodec.encode(state)).jsonObject
        val saved = root.getValue("state").jsonObject
        val tunables = saved.getValue("tunables").jsonObject
        val newNumbers = setOf(
            "lostChancePercent",
            "findPayMin",
            "findPayMax",
            "findDueDaysMin",
            "findDueDaysMax",
            "findMinutes",
            "findStamina",
            "findXp",
        )
        val oldTunables = tunables["drama"]?.let { d ->
            JsonObject(tunables + ("drama" to JsonObject(d.jsonObject.filterKeys { it !in newNumbers })))
        } ?: tunables
        val old = JsonObject(
            root + ("version" to JsonPrimitive(52)) + ("state" to JsonObject(saved + ("tunables" to oldTunables))),
        )
        val result = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(52, result.fromVersion)
        assertEquals(DramaTunables(), result.state.tunables.drama)
        assertTrue(result.state.requests.none { it.kind == RequestKind.FIND })
        assertEquals(state, result.state)
    }
}
