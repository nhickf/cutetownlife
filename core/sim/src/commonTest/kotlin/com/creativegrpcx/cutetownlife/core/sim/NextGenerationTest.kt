package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * CTL-973: the next generation: [Action.Retire] and its refusals, what carries over, the skills inherited, friendship
 * and reputation halved, the parents retired as [Player.elders], the siblings kept, references by player id intact, and
 * the save.
 */
class NextGenerationTest {
    private fun GameState.p(): Player = players.first { it.id == "p1" }

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == "p1") change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    private fun GameState.calm() = copy(
        forecast = emptyList(),
        tunables = tunables.copy(
            stormTenthsPerSeason = emptyMap(),
            rainChancePercent = Season.entries.associateWith { 0 },
        ),
    )

    /** A child of [age] years on day 1 (arrived then): 0 a baby, 1 a child, 2 a teen, 3 a young adult. */
    private fun kid(n: Int, age: Int, name: String, pronoun: Pronoun = Pronoun.SHE) =
        Child("child-$n", name, pronoun, GameDate(1), adopted = age > 0, ageAtArrival = age)

    private val teen = kid(2, 2, "Nico", Pronoun.HE).copy(chore = Chore.WATER_CROPS, choreEveryDay = true)
    private val grown = kid(3, 3, "Luz").copy(
        skills = mapOf(Skill.FARMING to 40, Skill.COOKING to 30),
        future = Future.HELPER,
        chore = Chore.FEED_ANIMALS,
    )

    /** A married farmer, Mara, on day 6 with a teen and a young adult at home and a full life behind her. */
    private fun home(): GameState = GameState.newFarmer(seed = 1).calm().copy(date = GameDate(6)).withPlayer {
        it.copy(
            name = "Mara",
            clock = Clock.at(9, 0),
            cash = 12_345,
            savings = 4_000,
            debt = 50,
            creditScore = 8,
            houseUpgrade1 = true,
            inventory = it.inventory.add(ItemIds.TOMATO, 7, GameDate(6)),
            storage = Inventory().add(ItemIds.TOMATO, 3, GameDate(6)),
            skillMilliXp = mapOf(Skill.FARMING to 1_000_500L, Skill.FISHING to 203_000L),
            reputation = 9,
            friendship = mapOf(
                "pilar" to Friendship(
                    points = 655,
                    met = true,
                    talkedOn = 6,
                    giftedOn = 6,
                    seen = mapOf(ItemIds.TOMATO to GiftReaction.LIKED),
                    heartEventsSeen = setOf(2, 4, 6),
                ),
                "ivy" to Friendship(points = 1_000, met = true, married = true, heartEventsSeen = setOf(2, 4)),
                "child-3" to Friendship(points = 200, met = true, talkedOn = 6),
            ),
            spouse = Spouse(
                "ivy",
                since = GameDate(1),
                ring = RingTier.FINE,
                movedIn = true,
                chore = Chore.WATER_CROPS,
                choreEveryDay = true,
            ),
            bandsOrder = 5,
            reporter = Reporter(credibility = 7),
            ribbons = listOf(Ribbon("Planting contest", year = 1, place = 1)),
            plaques = mapOf(Plaque.GOLD_CROPS to 4),
            pet = Pet(PetKind.CAT, "Mochi", caredOn = 6, lastCaredOn = 6),
            family = Family(listOf(teen, grown)),
        )
    }

    @Test
    fun theNewFamilyNumbers() {
        val family = Balance.DEFAULT.family
        assertEquals(25, family.inheritPercent)
        assertEquals(50, family.retireFriendshipPercent)
        assertEquals(50, family.retireReputationPercent)
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-980 took the last
        assertEquals(1, GameState.newFarmer(seed = 1).p().generation)
        assertNull(GameState.newFarmer(seed = 1).p().elders)
    }

    @Test
    fun retiringIsRefusedInOrder() {
        val state = home().withPlayer {
            it.copy(
                family = Family(
                    listOf(teen, grown, kid(4, 3, "Ana").copy(future = Future.OWN_LIFE, movedOutOn = 5)),
                ),
            )
        }
        assertEquals(Rejection.NoSuchChild("child-9"), state.refused(Action.Retire("child-9")))
        assertEquals(Rejection.MovedOut("child-4"), state.refused(Action.Retire("child-4")))
        assertEquals(Rejection.NotYoungAdult("child-2"), state.refused(Action.Retire("child-2")))
        // In office: a seat, or the Treasurer's.
        val councilor = state.withPlayer { it.copy(office = Office(Seat.COUNCILOR, termEnds = 112)) }
            .let { it.copy(offices = it.offices.copy(council = listOf(Holder.Player("p1")))) }
        assertEquals(Rejection.InOffice, councilor.refused(Action.Retire("child-3")))
        val treasurer = state.copy(offices = state.offices.copy(treasurer = Holder.Player("p1")))
        assertEquals(Rejection.InOffice, treasurer.refused(Action.Retire("child-3")))
        // A recall vote running.
        val recall = state.copy(recall = Recall(chief = "p2", opened = 5, closesOn = 12))
        assertEquals(Rejection.RecallOpen, recall.refused(Action.Retire("child-3")))
        assertNull(state.retireRefusal(state.p(), "child-3"))
    }

    @Test
    fun everythingOwnedCarriesOver() {
        val before = home()
        val after = before.act(Action.Retire("child-3"))
        val was = before.p()
        val now = after.p()
        assertEquals("p1", now.id)
        assertEquals("Luz", now.name)
        assertEquals(2, now.generation)
        // Kept as they are.
        assertEquals(was.cash, now.cash)
        assertEquals(was.savings, now.savings)
        assertEquals(was.loan, now.loan)
        assertEquals(was.debt, now.debt)
        assertEquals(was.creditScore, now.creditScore)
        assertEquals(was.houseUpgrade1, now.houseUpgrade1)
        assertEquals(was.furniture, now.furniture)
        assertEquals(was.plots, now.plots)
        assertEquals(was.animals, now.animals)
        assertEquals(was.tools, now.tools)
        assertEquals(was.stall, now.stall)
        assertEquals(was.inventory, now.inventory)
        assertEquals(was.storage, now.storage)
        assertEquals(was.book, now.book)
        assertEquals(was.plaques, now.plaques)
        assertEquals(was.ribbons, now.ribbons)
        assertEquals(was.album, now.album)
        assertEquals(was.pet, now.pet)
        assertEquals(was.role, now.role)
        // No clock, stamina or money.
        assertEquals(was.clock, now.clock)
        assertEquals(was.stamina, now.stamina)
        assertEquals(before.players.filter { it.id != "p1" }, after.players.filter { it.id != "p1" })
    }

    @Test
    fun skillsAreTheChildsPlusAQuarterOfTheParents() {
        val now = home().act(Action.Retire("child-3")).p()
        // Farming: 40 + 1,000 × 25% = 290; Fishing: 0 + 203 × 25% = 50 (50.75 rounded down); Cooking: the child's 30.
        assertEquals(290L, now.xp(Skill.FARMING))
        assertEquals(50L, now.xp(Skill.FISHING))
        assertEquals(30L, now.xp(Skill.COOKING))
        assertEquals(0L, now.xp(Skill.BUSINESS))
        assertEquals(setOf(Skill.FARMING, Skill.FISHING, Skill.COOKING), now.skillMilliXp.keys)
    }

    @Test
    fun friendshipAndReputationAreHalved() {
        val now = home().act(Action.Retire("child-3")).p()
        // 655 × 50% = 327; met and the reactions seen kept; heart events, talks and gifts reset.
        assertEquals(
            Friendship(points = 327, met = true, seen = mapOf(ItemIds.TOMATO to GiftReaction.LIKED)),
            now.friendship.getValue("pilar"),
        )
        // The parent's spouse: half the points, no longer married.
        assertEquals(Friendship(points = 500, met = true), now.friendship.getValue("ivy"))
        // Nobody is friends with themselves.
        assertTrue("child-3" !in now.friendship)
        assertEquals(4, now.reputation)
        // The reporter job ends.
        assertNull(now.reporter)
    }

    @Test
    fun theParentsRetire() {
        val now = home().act(Action.Retire("child-3")).p()
        assertEquals(Elders("Mara", spouseVillagerId = "ivy", since = GameDate(6)), now.elders)
        assertNull(now.spouse)
        assertNull(now.partner)
        assertNull(now.engaged)
        assertNull(now.bandsOrder)
        // Single parents retire without a spouse.
        val single = home().withPlayer { it.copy(spouse = null, partner = Partner("dante", GameDate(2))) }
            .act(Action.Retire("child-3")).p()
        assertEquals(Elders("Mara", spouseVillagerId = null, since = GameDate(6)), single.elders)
        assertNull(single.partner)
    }

    @Test
    fun theSiblingsStayHomeAsTheyAre() {
        val after = home().act(Action.Retire("child-3"))
        assertEquals(listOf(teen), after.p().family.children)
        // The teen's chore still runs the next morning (no spouse needed).
        val farm = home().withPlayer {
            it.copy(
                plots = List(4) {
                    Plot.Growing(
                        ItemIds.TOMATO,
                        0,
                        wateredToday = false,
                        daysNeeded = 100,
                        yieldUnits = 10,
                        regrowsLeft = 0,
                    )
                },
            )
        }.act(Action.Retire("child-3")).act(Action.Sleep).p()
        assertEquals(listOf(ChoreResult(Chore.WATER_CROPS, 2, childId = "child-2")), farm.morning!!.teenChores)
        // A child to come never takes the retired one's id.
        assertEquals("child-4", after.p().family.nextChildId())
        assertEquals(3, after.p().family.lastChildNumber)
        val onlyGrown = home().withPlayer { it.copy(family = Family(listOf(grown))) }.act(Action.Retire("child-3"))
        assertEquals("child-4", onlyGrown.p().family.nextChildId())
        // The eldest retiring with younger siblings: the next child comes after them all.
        val eldest = home().withPlayer {
            it.copy(family = Family(listOf(kid(1, 3, "Ana"), teen, kid(3, 1, "Mia"))))
        }.act(Action.Retire("child-1"))
        assertEquals("child-4", eldest.p().family.nextChildId())
    }

    @Test
    fun referencesByPlayerIdStayValid() {
        val book = home().let { s ->
            s.copy(
                fundBook = s.fundBook.copy(
                    entries = listOf(FundEntry(day = 5, line = FundLine.DONATIONS, pesos = 1_000, who = "p1")),
                ),
                stories = listOf(
                    Story(day = 7, leadKind = LeadKind.TIP, subject = "pilar", by = "p1", page = Page.ONE),
                ),
            )
        }
        val after = book.act(Action.Retire("child-3"))
        // The Fund book keeps the entry; the id is the same player, now named Luz.
        val entry = after.fundBook.entries.single()
        assertEquals("p1", entry.who)
        assertEquals("Luz", after.players.first { it.id == entry.who }.name)
        // The Hall of Fame names the new generation under the same plaque.
        assertEquals(listOf("Luz" to 4), after.plaqueHolders(Plaque.GOLD_CROPS).map { it.first.name to it.second })
        // A story filed before still pays tonight.
        val night = after.act(Action.Sleep)
        assertTrue(night.stories.single().pesos > 0)
        assertTrue((night.p().flowsSeason[MoneyFlow.STORY_PAY] ?: 0L) > 0)
    }

    @Test
    fun aSavedWorldKeepsTheGenerationAndAnOlderOneStartsAtTheFirst() {
        val played = home().act(Action.Retire("child-3"))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
        assertEquals(90, SaveCodec.CURRENT_VERSION)
        // A version 59 save: no generation or elders, family tunables without the new numbers.
        val root = Json.parseToJsonElement(SaveCodec.encode(home())).jsonObject
        val state = root.getValue("state").jsonObject
        val tunables = state.getValue("tunables").jsonObject
        val family = JsonObject(
            tunables.getValue("family").jsonObject -
                setOf("inheritPercent", "retireFriendshipPercent", "retireReputationPercent"),
        )
        val players = JsonArray(
            state.getValue("players").jsonArray.map { player ->
                val p = player.jsonObject - setOf("generation", "elders")
                val fam = p["family"]?.jsonObject ?: return@map JsonObject(p)
                JsonObject(p + ("family" to JsonObject(fam - "lastChildNumber")))
            },
        )
        val v59 = JsonObject(
            root + ("version" to JsonPrimitive(59)) +
                (
                    "state" to JsonObject(
                        state + ("tunables" to JsonObject(tunables + ("family" to family))) + ("players" to players),
                    )
                    ),
        )
        val decoded = SaveCodec.decode(v59.toString()) as DecodeResult.Ok
        assertEquals(59, decoded.fromVersion)
        val p = decoded.state.p()
        assertEquals(1, p.generation)
        assertNull(p.elders)
        assertEquals(0, p.family.lastChildNumber)
        assertEquals(Balance.DEFAULT.family, decoded.state.tunables.family)
        assertNull(decoded.state.retireRefusal(p, "child-3"))
    }
}
