package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * CTL-1034: Health and Tech level unlocks, each one level below (not yet) and at its level. Health: healer fees 80%
 * (2), colds a night shorter (3), the Health desk's pay 120% (5), the healer's wake +10 (7). Tech: photo XP for 8 a day
 * (2), 2 more stickers (3), the reader photo's pay 150% (4), contest entries +5 (6). Save 92.
 */
class HealthTechUnlocksTest {
    private val fruitFair = GameDate(10) // Dry 10, the Summer Fruit Fair
    private val friday = GameDate(12)

    private fun GameState.p(id: String = "p1"): Player = players.first { it.id == id }

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == "p1") change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, PlayerAction("p1", action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(action: Action): Rejection? = reduce(this, PlayerAction("p1", action)).rejection

    /** The XP that reaches [level] exactly (Balance.XP_FOR_LEVEL). */
    private fun xpAt(level: Int): Long = Balance.XP_FOR_LEVEL[level - 1]

    /** [this] with p1 at [level] in [skill]. */
    private fun GameState.at(skill: Skill, level: Int): GameState =
        withPlayer { it.copy(skillMilliXp = it.skillMilliXp + (skill to xpAt(level) * 1_000)) }

    /** A calm farmer "p1" alone on [on] at [clock] with ₱5,000, a Fund of ₱10,000, no storms, rain, events or chief. */
    private fun world(on: GameDate = GameDate(20), clock: Clock = Clock.at(9, 0), sick: Int = 0): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        return farmer.copy(
            date = on,
            forecast = emptyList(),
            villageFund = 10_000,
            tunables = farmer.tunables.copy(
                stormTenthsPerSeason = emptyMap(),
                rainChancePercent = Season.entries.associateWith { 0 },
                economyEvents = EventFrequency.OFF,
                government = farmer.tunables.government.copy(aiChiefBuilds = false),
                drama = farmer.tunables.drama.copy(
                    theftChancePercent = 0,
                    fireChancePercent = 0,
                    fireDryPercent = 0,
                    fireCookedPercent = 0,
                    sickChancePercent = sick,
                    sickSkippedMealsPercent = sick,
                ),
            ),
        ).withPlayer { it.copy(clock = clock, cash = 5_000, reputation = 5, inventory = Inventory()) }
    }

    @Test
    fun theNumbers() {
        val d = Balance.DEFAULT.drama
        assertEquals(listOf(2, 80), listOf(d.healthFeeLevel, d.healthFeePercent))
        assertEquals(listOf(3, 1), listOf(d.healthColdLevel, d.healthColdDaysLess))
        assertEquals(listOf(5, 120), listOf(d.healthDeskLevel, d.healthDeskPayPercent))
        assertEquals(listOf(7, 10), listOf(d.healthWakeLevel, d.healthWakeBonus))
        val p = Balance.DEFAULT.photos
        assertEquals(listOf(2, 8), listOf(p.techPhotoXpLevel, p.techPhotoXpPerDay))
        assertEquals(listOf(3, 2), listOf(p.techStickerLevel, p.techStickerBonus))
        assertEquals(listOf(4, 150), listOf(p.techReaderPhotoLevel, p.techReaderPhotoPercent))
        assertEquals(listOf(6, 5), listOf(p.techContestLevel, p.techContestBonus))
    }

    // Health

    @Test
    fun healthTwoTakesTwentyPercentOffEveryHealerFee() {
        val start = world()
        val full = start.tunables.healerFee(start.netWorth("p1"))
        val one = start.at(Skill.HEALTH, 1)
        val two = start.at(Skill.HEALTH, 2)
        assertEquals(full, one.healerFeeFor("p1"))
        assertEquals((full * 80 + 50) / 100, two.healerFeeFor("p1"))

        // The cold's treatment.
        val sick = { s: GameState -> s.withPlayer { it.copy(sick = Sickness(since = 20, until = 21)) } }
        assertEquals(full, 5_000 - sick(one).act(Action.TreatSickness).p().cash)
        assertEquals(two.healerFeeFor("p1"), 5_000 - sick(two).act(Action.TreatSickness).p().cash)

        // The injury's.
        val hurt = { s: GameState -> s.withPlayer { it.copy(mining = it.mining.copy(injured = true)) } }
        assertEquals(full, 5_000 - hurt(one).act(Action.TreatInjury).p().cash)
        assertEquals(two.healerFeeFor("p1"), 5_000 - hurt(two).act(Action.TreatInjury).p().cash)

        // The pass-out healer.
        val out = { s: GameState -> s.withPlayer { it.copy(mustChooseWake = true, stamina = 0) } }
        assertEquals(full, 5_000 - out(one).act(Action.ChooseWake(WakeChoice.HEALER)).p().cash)
        assertEquals(
            two.healerFeeFor("p1"),
            5_000 - out(two).act(Action.ChooseWake(WakeChoice.HEALER)).p().cash,
        )
    }

    @Test
    fun healthThreeMakesAColdANightShorterButNeverUnderOne() {
        val two = world(sick = 100).at(Skill.HEALTH, 2).act(Action.Sleep)
        assertEquals(Sickness(since = 21, until = 22), two.p().sick)
        val three = world(sick = 100).at(Skill.HEALTH, 3).act(Action.Sleep)
        assertEquals(Sickness(since = 21, until = 21), three.p().sick)
        assertEquals(Sickness(since = 21, until = 21), assertNotNull(three.lastNight).players.single().sick)

        val short = world(sick = 100).let {
            it.copy(tunables = it.tunables.copy(drama = it.tunables.drama.copy(sickDays = 1)))
        }
        assertEquals(1, short.tunables.coldDays(short.at(Skill.HEALTH, 3).p()))
        assertEquals(1, short.tunables.coldDays(short.p()))
    }

    @Test
    fun healthFivePaysTheDeskTwentyPercentMoreAndTheFundStillPaysOnlyWhatItHolds() {
        fun deskShift(level: Int): GameState = world(clock = Clock.at(8, 0)).at(Skill.HEALTH, level)
            .act(Action.ApplyForPost(Post.HEALTH_WORKER)).act(Action.WorkShift(Job.HEALTH_DESK))
        assertEquals(300, deskShift(4).p().postPayDue)
        assertEquals(360, deskShift(5).p().postPayDue)
        // The Watch is Public Service: Health 5 doesn't change it.
        val five = world().at(Skill.HEALTH, 5)
        assertEquals(300, five.postShiftPay(five.p(), Post.WATCH))
        assertEquals(360, five.postShiftPay(five.p(), Post.HEALTH_WORKER))

        val owed = deskShift(5).copy(villageFund = 200)
        val (paid, pay) = owed.postPayPaid()
        assertEquals(mapOf("p1" to 200L), pay)
        assertEquals(0, paid.villageFund)
    }

    @Test
    fun healthSevenWakesYouWithTenMoreUpToTheMost() {
        fun woken(level: Int): Player = world().at(Skill.HEALTH, level)
            .withPlayer { it.copy(mustChooseWake = true, stamina = 0) }
            .act(Action.ChooseWake(WakeChoice.HEALER)).p()
        assertEquals(90, woken(6).stamina)
        assertEquals(100, woken(7).stamina)
        assertEquals(100, woken(7).maxStamina(Balance.DEFAULT), "never past the most")
        // With a cold the most is lower: the bonus stops there.
        val sick = world().at(Skill.HEALTH, 7).withPlayer {
            it.copy(mustChooseWake = true, stamina = 0, sick = Sickness(since = 20, until = 21))
        }.act(Action.ChooseWake(WakeChoice.HEALER)).p()
        assertEquals(sick.maxStamina(Balance.DEFAULT), sick.stamina)
        assertEquals(80, sick.stamina)
    }

    // Tech

    private val shot = Action.TakePhoto(map = VILLAGE_MAP, place = "Plaza", people = listOf("pilar"))

    @Test
    fun techTwoGivesPhotoXpForTheFirstEightADay() {
        fun nine(level: Int): Player =
            (1..9).fold(world(clock = Clock.at(13, 0)).at(Skill.TECH, level)) { s, _ -> s.act(shot) }.p()
        val one = nine(1)
        assertEquals(5, one.photoXpToday)
        assertEquals(xpAt(1) + 10, one.xp(Skill.TECH))
        val two = nine(2)
        assertEquals(8, two.photoXpToday)
        assertEquals(xpAt(2) + 16, two.xp(Skill.TECH))
    }

    @Test
    fun techThreeAllowsTwoMoreStickers() {
        val two = world(clock = Clock.at(13, 0)).at(Skill.TECH, 2)
        two.act(shot.copy(stickers = 8))
        assertEquals(Rejection.InvalidPhoto(PhotoProblem.STICKERS), two.refused(shot.copy(stickers = 9)))
        val three = world(clock = Clock.at(13, 0)).at(Skill.TECH, 3)
        assertEquals(10, three.act(shot.copy(stickers = 10)).p().album.single().stickers)
        assertEquals(Rejection.InvalidPhoto(PhotoProblem.STICKERS), three.refused(shot.copy(stickers = 11)))
    }

    @Test
    fun techFourPaysTheReaderPhotoFiftyPercentMore() {
        fun picked(level: Int): Pair<Long, Long> {
            val sent = world(friday, Clock.at(13, 0)).at(Skill.TECH, level).act(shot).act(Action.SendToDaily("photo-1"))
            val pay = sent.readerPhotoPay("p1")
            val (after, pick) = sent.readerPhotoPicked()
            assertEquals("p1", assertNotNull(pick).playerId)
            return pay to after.p().cash - sent.p().cash
        }
        assertEquals(200L to 200L, picked(3))
        assertEquals(300L to 300L, picked(4))
        // After inflation first, then the 150%, half up.
        val inflatedWorld = world(friday).at(Skill.TECH, 4).copy(priceIndexPermille = 1_013)
        assertEquals((203L * 150 + 50) / 100, inflatedWorld.readerPhotoPay("p1"))
    }

    @Test
    fun theReaderPhotoNoticeNamesThePayAtTheLevelBeforeThePick() {
        // 31 XP short of Tech 4: the photo's 2 XP and the pick's 30 cross into Tech 4, but the pay was made at Tech 3.
        val sent = world(friday, Clock.at(13, 0))
            .withPlayer { it.copy(skillMilliXp = mapOf(Skill.TECH to (xpAt(4) - 31) * 1_000)) }
            .act(shot).act(Action.SendToDaily("photo-1"))
        val night = sent.act(Action.Sleep)
        val notice = night.p().inbox.last { it.kind == NoticeKind.READER_PHOTO_PICKED }
        assertEquals("200", notice.args.last())
        assertEquals(4, night.p().level(Skill.TECH))
    }

    @Test
    fun techSixAddsFiveToYourContestEntries() {
        fun entered(level: Int): Pair<Int, Int> {
            // The festival needs economy events on (photoFestivalDay).
            val festive = world(fruitFair, Clock.at(13, 0)).let {
                it.copy(tunables = it.tunables.copy(economyEvents = Balance.DEFAULT.economyEvents))
            }
            val taken = festive.at(Skill.TECH, level).act(shot)
            val photo = taken.p().album.single()
            assertNotNull(photo.festival)
            val entry = taken.act(Action.EnterPhoto(photo.id)).photoEntries.single()
            return taken.photoScore("p1", photo) to entry.score
        }
        val (base5, score5) = entered(5)
        assertEquals(base5, score5)
        val (base6, score6) = entered(6)
        assertEquals(base6 + 5, score6)
    }

    @Test
    fun aVersion91SaveLoadsWithTheUnlockNumbersAtTheirDefaults() {
        assertEquals(92, SaveCodec.CURRENT_VERSION)
        val state = world().at(Skill.HEALTH, 3).at(Skill.TECH, 4)
        val json = Json.parseToJsonElement(SaveCodec.encode(state)) as JsonObject
        val saved = json["state"] as JsonObject
        val tunables = saved["tunables"] as JsonObject
        val drama = (tunables["drama"] as JsonObject).filterKeys { !it.startsWith("health") }
        val photos = (tunables["photos"] as JsonObject).filterKeys { !it.startsWith("tech") }
        val old = JsonObject(
            json + ("version" to JsonPrimitive(91)) + (
                "state" to JsonObject(
                    saved +
                        (
                            "tunables" to
                                JsonObject(tunables + ("drama" to JsonObject(drama)) + ("photos" to JsonObject(photos)))
                            ),
                )
                ),
        )
        val loaded = assertIs<DecodeResult.Ok>(SaveCodec.decode(old.toString()))
        assertEquals(91, loaded.fromVersion)
        assertEquals(state, loaded.state)
        assertEquals(3, loaded.state.p().level(Skill.HEALTH))
        assertEquals(4, loaded.state.p().level(Skill.TECH))
    }
}
