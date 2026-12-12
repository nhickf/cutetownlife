package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * CTL-1023: Tech XP from photos (the first five a day), the Daily's reader photo and the photo contest's places, all
 * plain; healing your own cold gives no XP; save 85. (The Health desk's XP is in [PostsTest].)
 */
class HealthTechXpTest {
    private val fruitFair = GameDate(10) // Dry 10, the Summer Fruit Fair
    private val friday = GameDate(12)

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.act(action: Action, id: String = "p1"): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.sleepAll(): GameState =
        players.fold(this) { s, p -> if (s.date == date) s.act(Action.Sleep, p.id) else s }

    /** Humans "p1".."p[humans]" (farmers: Tech isn't their core skill) on [on] at 13:00, no storms. */
    private fun world(on: GameDate, humans: Int = 1): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val first = farmer.players.single().copy(clock = Clock.at(13, 0), cash = 5_000)
        return farmer.copy(
            date = on,
            players = (1..humans).map { first.copy(id = "p$it", name = "Player $it") },
            villageFund = 10_000,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        )
    }

    private val shot = Action.TakePhoto(map = VILLAGE_MAP, place = "Plaza", people = listOf("pilar"))

    @Test
    fun theNumbers() {
        val t = Balance.DEFAULT.photos
        assertEquals(2L, t.photoXp)
        assertEquals(5, t.photoXpPerDay)
        assertEquals(30L, t.readerPhotoXp)
        assertEquals(listOf(30L, 20L, 10L), t.contestXp)
    }

    @Test
    fun theFirstFivePhotosADayGiveTechXp() {
        val start = world(GameDate(5))
        val five = (1..5).fold(start) { s, _ -> s.act(shot) }
        assertEquals(10L, five.p().xp(Skill.TECH))
        assertEquals(5, five.p().photoXpToday)
        val seven = five.act(shot).act(shot)
        assertEquals(10L, seven.p().xp(Skill.TECH), "past five a day, none")
        assertEquals(7, seven.p().album.size)
        // A delete doesn't give the day's XP back.
        val deleted = seven.act(Action.DeletePhoto("photo-1")).act(shot)
        assertEquals(10L, deleted.p().xp(Skill.TECH))
        // The next day counts again.
        val tomorrow = seven.sleepAll()
        assertEquals(0, tomorrow.p().photoXpToday)
        assertEquals(12L, tomorrow.act(shot).p().xp(Skill.TECH))
    }

    @Test
    fun aTechCoreBonusNeverApplies() {
        // Plain XP: no role has Tech as its core skill today, and photo XP adds nothing even if one did.
        val p = world(GameDate(5)).p().gainPlainXp(Skill.TECH, 2)
        assertEquals(2L, p.xp(Skill.TECH))
    }

    @Test
    fun theReaderPhotoGivesThirty() {
        val sent = world(friday).act(shot).act(Action.SendToDaily("photo-1"))
        val before = sent.p().xp(Skill.TECH)
        val (picked, pick) = sent.readerPhotoPicked()
        assertEquals("p1", pick!!.playerId)
        assertEquals(before + 30, picked.p().xp(Skill.TECH))
    }

    @Test
    fun theContestsPlacesGiveThirtyTwentyTen() {
        val start = world(fruitFair, humans = 4).copy(
            photoEntries = listOf(
                PhotoEntry("p1", "photo-1", 300, Clock.at(13, 0)),
                PhotoEntry("p2", "photo-1", 200, Clock.at(13, 0)),
                PhotoEntry("p3", "photo-1", 150, Clock.at(13, 0)),
                PhotoEntry("p4", "photo-1", 0, Clock.at(13, 0)),
            ),
        )
        val (judged, result) = start.photoContestResults(10_000)
        assertEquals(listOf(1, 2, 3), listOf("p1", "p2", "p3").map { result!!.placeOf(it)!!.place })
        assertEquals(30L, judged.p("p1").xp(Skill.TECH))
        assertEquals(20L, judged.p("p2").xp(Skill.TECH))
        assertEquals(10L, judged.p("p3").xp(Skill.TECH))
        assertEquals(0L, judged.p("p4").xp(Skill.TECH), "below Mika: no place, no XP")
    }

    @Test
    fun treatingYourOwnColdGivesNoXp() {
        val sick = world(GameDate(5)).let { s ->
            s.copy(players = s.players.map { it.copy(clock = Clock.at(9, 0), sick = Sickness(since = 4, until = 6)) })
        }
        val treated = sick.act(Action.TreatSickness)
        assertNull(treated.p().sick)
        assertEquals(sick.p().skillMilliXp, treated.p().skillMilliXp)
    }

    @Test
    fun aVersion84SaveLoadsWithNoPhotoXpTodayAndItsXpKept() {
        assertEquals(92, SaveCodec.CURRENT_VERSION)
        val state = world(GameDate(5)).act(shot)
        val json = Json.parseToJsonElement(SaveCodec.encode(state)) as JsonObject
        val saved = json["state"] as JsonObject
        val tunables = saved["tunables"] as JsonObject
        val photos = (tunables["photos"] as JsonObject).filterKeys {
            it !in setOf("photoXp", "photoXpPerDay", "readerPhotoXp", "contestXp")
        }
        val players = (saved["players"] as JsonArray).map {
            JsonObject(
                (it as JsonObject).filterKeys { k ->
                    k !=
                        "photoXpToday"
                },
            )
        }
        val old = JsonObject(
            json + ("version" to JsonPrimitive(84)) + (
                "state" to JsonObject(
                    saved + ("players" to JsonArray(players)) +
                        ("tunables" to JsonObject(tunables + ("photos" to JsonObject(photos)))),
                )
                ),
        )
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString())).state
        assertEquals(Balance.DEFAULT.photos, loaded.tunables.photos)
        assertEquals(0, loaded.p().photoXpToday)
        assertEquals(2L, loaded.p().xp(Skill.TECH))
        assertEquals(state.copy(players = state.players.map { it.copy(photoXpToday = 0) }), loaded)
    }
}
