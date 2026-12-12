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

/** CTL-949: the Hall of Fame's plaques in the engine. */
class HallOfFameTest {
    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(id: String = "p1", change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.night(): GameState = players.fold(this) { s, p ->
        val outcome = reduce(s, PlayerAction(p.id, Action.Sleep))
        assertNull(outcome.rejection)
        outcome.state
    }

    private fun world(day: Int = 40, chief: Holder = Holder.Villager("rosa"), termEnds: Int = 112): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = GameDate(day),
            economyEvents = emptyList(),
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
                haggling = HaggleTunables(chancePercent = 0),
            ),
            offices = farmer.offices.copy(chief = chief, council = emptyList(), termEnds = termEnds),
        ).withPlayer { it.copy(plots = emptyList(), clock = Clock.at(9, 0)) }
    }

    private fun Player.allGold(set: CollectionSet): Player =
        copy(book = book + collectionEntries(set).associateWith { BookEntry(1, Quality.GOLD, 1) })

    private fun Player.friendsWithAll(hearts: Int = 10): Player = copy(
        friendship = Villagers.ALL.filter { it.present }
            .associate { it.id to Friendship(points = hearts * 100, met = true) },
    )

    private fun GameState.plaquesOf(id: String = "p1") = p(id).plaques

    @Test
    fun onlyTheMuseumIsComingLater() {
        // The tycoon came alive with the ranks (CTL-994), the regional fair with the fair (CTL-998, RegionalFairTest).
        assertEquals(listOf(Plaque.COMPLETE_MUSEUM), Plaque.entries.filter { it.comingLater })
    }

    @Test
    fun anEmptyPlayerEarnsNothing() {
        val after = world().night()
        assertTrue(after.plaquesOf().isEmpty())
        assertTrue(after.lastNight!!.players.all { it.plaques.isEmpty() })
    }

    @Test
    fun aGoldSetOfCropsFishAndDishesEarnsItsPlaqueWithTheDay() {
        val after = world(day = 40).withPlayer {
            it.allGold(CollectionSet.CROPS).allGold(CollectionSet.FISH).allGold(CollectionSet.DISHES)
        }.night()
        val plaques = after.plaquesOf()
        assertEquals(40, plaques[Plaque.GOLD_CROPS])
        assertEquals(40, plaques[Plaque.GOLD_FISH])
        assertEquals(40, plaques[Plaque.GOLD_DISHES])
    }

    @Test
    fun aSetWithOneEntryNotGoldEarnsNoGoldPlaque() {
        val crops = collectionEntries(CollectionSet.CROPS)
        val after = world().withPlayer {
            it.allGold(CollectionSet.CROPS).let { p ->
                p.copy(book = p.book + (crops.first() to BookEntry(1, Quality.SILVER, 1)))
            }
        }.night()
        assertNull(after.plaquesOf()[Plaque.GOLD_CROPS])
        // And a missing entry too.
        val missing = world().withPlayer {
            it.allGold(CollectionSet.CROPS).copy(
                book =
                    it.allGold(CollectionSet.CROPS).book - crops.first(),
            )
        }
        assertNull(missing.night().plaquesOf()[Plaque.GOLD_CROPS])
    }

    @Test
    fun aCompleteFishSetEarnsEveryFish() {
        val done = world().withPlayer { it.copy(setsComplete = mapOf(CollectionSet.FISH to 30)) }.night()
        assertEquals(40, done.plaquesOf()[Plaque.EVERY_FISH])
        assertNull(world().night().plaquesOf()[Plaque.EVERY_FISH])
    }

    @Test
    fun tenHeartsWithEveryPresentVillagerEarnsFriendOfAll() {
        val all = world().withPlayer { it.friendsWithAll() }.night()
        assertEquals(40, all.plaquesOf()[Plaque.FRIEND_OF_ALL])
        // Nine hearts with one of them is not enough; a villager who isn't there is not asked.
        val short = world().withPlayer {
            val one = Villagers.ALL.first { v -> v.present }.id
            it.friendsWithAll().let { p -> p.copy(friendship = p.friendship + (one to Friendship(points = 900))) }
        }.night()
        assertNull(short.plaquesOf()[Plaque.FRIEND_OF_ALL])
        val absent = Villagers.ALL.filter { !it.present }
        val withoutAbsent = world().withPlayer { it.friendsWithAll() }.night()
        assertTrue(absent.none { it.id in withoutAbsent.p().friendship })
        assertEquals(40, withoutAbsent.plaquesOf()[Plaque.FRIEND_OF_ALL])
    }

    @Test
    fun theChiefOnTheTermsLastNightEarnsTheTermPlaque() {
        val ending = world(day = 112, chief = Holder.Player("p1"), termEnds = 112).night()
        assertEquals(112, ending.plaquesOf()[Plaque.TERM_AS_CHIEF])
        // Mid-term, the same chief has nothing yet.
        assertNull(
            world(day = 100, chief = Holder.Player("p1"), termEnds = 112).night().plaquesOf()[Plaque.TERM_AS_CHIEF],
        )
    }

    @Test
    fun aRecalledChiefNeverEarnsTheTermPlaqueAndTheSuccessorWhoSitsToTheEndDoes() {
        // The recall put a villager in the seat before the term ended: the old chief gets nothing.
        val recalled = world(day = 112, chief = Holder.Villager("ben"), termEnds = 112).night()
        assertNull(recalled.plaquesOf()[Plaque.TERM_AS_CHIEF])
        // A player who took the seat (a recall's successor) and holds it on the last night earns it.
        val two = world(day = 112, chief = Holder.Player("p2"), termEnds = 112)
        val s = two.copy(players = two.players + two.p().copy(id = "p2", name = "Player 2")).night()
        assertNull(s.plaquesOf("p1")[Plaque.TERM_AS_CHIEF])
        assertEquals(112, s.plaquesOf("p2")[Plaque.TERM_AS_CHIEF])
    }

    @Test
    fun aPlaqueIsEarnedOnceAndNeverTakenBack() {
        val first = world().withPlayer { it.copy(setsComplete = mapOf(CollectionSet.FISH to 30)) }.night()
        assertEquals(40, first.plaquesOf()[Plaque.EVERY_FISH])
        assertEquals(1, first.p().inbox.count { it.kind == NoticeKind.PLAQUE_EARNED })
        // The rule stops being met; a second night keeps the plaque, its day and the one notice.
        val second = first.withPlayer { it.copy(setsComplete = emptyMap()) }.night()
        assertEquals(40, second.plaquesOf()[Plaque.EVERY_FISH])
        assertEquals(1, second.p().inbox.count { it.kind == NoticeKind.PLAQUE_EARNED })
        assertTrue(second.lastNight!!.players.single().plaques.isEmpty())
        // The same with the Chief's seat lost later.
        val chief = world(day = 112, chief = Holder.Player("p1")).night()
        val lost = chief.copy(offices = chief.offices.copy(chief = Holder.Villager("rosa"))).night()
        assertEquals(112, lost.plaquesOf()[Plaque.TERM_AS_CHIEF])
    }

    @Test
    fun theComingLaterPlaquesAreNeverAwarded() {
        val rich = world().withPlayer {
            it.allGold(CollectionSet.CROPS).allGold(CollectionSet.FISH).allGold(CollectionSet.DISHES).friendsWithAll()
                .copy(setsComplete = CollectionSet.entries.associateWith { 1 })
        }.night()
        assertTrue(Plaque.entries.filter { it.comingLater }.none { it in rich.plaquesOf() })
        assertEquals(
            setOf(Plaque.GOLD_CROPS, Plaque.GOLD_FISH, Plaque.GOLD_DISHES, Plaque.EVERY_FISH, Plaque.FRIEND_OF_ALL),
            rich.plaquesOf().keys,
        )
    }

    @Test
    fun anEarnedPlaqueWritesANoticeFromTheHallAndTheNightsList() {
        val after = world().withPlayer { it.copy(setsComplete = mapOf(CollectionSet.FISH to 30)) }.night()
        val notice = after.p().inbox.single { it.kind == NoticeKind.PLAQUE_EARNED }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf("EVERY_FISH"), notice.args)
        assertEquals(41, notice.day)
        assertEquals(listOf(Plaque.EVERY_FISH), after.lastNight!!.players.single().plaques)
    }

    @Test
    fun holdersAreListedEarliestDayFirstThenById() {
        val base = world()
        val players = listOf(
            base.p().copy(id = "p3", plaques = mapOf(Plaque.TYCOON to 5)),
            base.p().copy(id = "p2", plaques = mapOf(Plaque.TYCOON to 9)),
            base.p().copy(id = "p1", plaques = mapOf(Plaque.TYCOON to 5)),
            base.p().copy(id = "p4"),
        )
        val holders = base.copy(players = players).plaqueHolders(Plaque.TYCOON)
        assertEquals(listOf("p1" to 5, "p3" to 5, "p2" to 9), holders.map { it.first.id to it.second })
    }

    @Test
    fun theNewStateIsSavedAndAVersion48SaveMigratesThenAwardsWhatIsMet() {
        assertEquals(89, SaveCodec.CURRENT_VERSION)
        val s = world().withPlayer { it.copy(plaques = mapOf(Plaque.GOLD_FISH to 12, Plaque.TERM_AS_CHIEF to 112)) }
        assertEquals(DecodeResult.Ok(s, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(s)))
        // A version 48 save: no plaques field at all.
        val met = world().withPlayer { it.copy(setsComplete = mapOf(CollectionSet.FISH to 30)) }
        val root = Json.parseToJsonElement(SaveCodec.encode(met)).jsonObject
        val state = root.getValue("state").jsonObject
        val players = state.getValue("players")
        val oldPlayers = kotlinx.serialization.json.JsonArray(
            (players as kotlinx.serialization.json.JsonArray).map { JsonObject(it.jsonObject - "plaques") },
        )
        val old = JsonObject(
            root + ("version" to JsonPrimitive(48)) + ("state" to JsonObject(state + ("players" to oldPlayers))),
        )
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(48, loaded.fromVersion)
        assertTrue(loaded.state.p().plaques.isEmpty())
        assertEquals(40, loaded.state.night().plaquesOf()[Plaque.EVERY_FISH])
    }
}
