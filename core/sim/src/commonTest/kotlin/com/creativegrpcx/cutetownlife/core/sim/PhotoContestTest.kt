package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Weekday
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** CTL-951 (D-1204): the photo contest at every festival and the Village Daily's reader photo, in the engine. */
class PhotoContestTest {
    private val fruitFair = GameDate(10) // Dry 10, a Wednesday, Summer Fruit Fair
    private val fiesta = GameDate(22) // Dry 22, Village Fiesta, prizes × 2
    private val monday = GameDate(8)
    private val friday = GameDate(12)

    private fun GameState.p(id: String): Player = players.first { it.id == id }

    private fun GameState.with(id: String, change: (Player) -> Player) =
        copy(players = players.map { if (it.id == id) change(it) else it })

    private fun GameState.act(id: String, action: Action): GameState {
        val outcome = reduce(this, PlayerAction(id, action))
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refused(id: String, action: Action): Rejection? =
        reduce(this, PlayerAction(id, action)).rejection

    private fun GameState.sleepAll(): GameState =
        players.fold(this) { s, p -> if (s.date == date) s.act(p.id, Action.Sleep) else s }

    /** Humans "p1".."p[humans]" on [on] at 13:00, the fund at [fund], no storms. */
    private fun world(on: GameDate, fund: Long = 10_000, humans: Int = 1): GameState {
        val farmer = GameState.newFarmer(seed = 1)
        val first = farmer.players.single().copy(clock = Clock.at(13, 0), name = "Juan", cash = 5_000)
        val all = (1..humans).map { first.copy(id = "p$it", name = if (it == 1) "Juan" else "Player $it") }
        return farmer.copy(
            date = on,
            players = all,
            villageFund = fund,
            tunables = farmer.tunables.copy(stormTenthsPerSeason = emptyMap()),
        )
    }

    private val festivalShot = Action.TakePhoto(map = VILLAGE_MAP, place = "Plaza", people = listOf("pilar"))

    private fun photo(id: String, festival: String? = null, people: Int = 0, frame: PhotoFrame = PhotoFrame.NONE) =
        Photo(
            id,
            10,
            Clock.at(13, 0),
            VILLAGE_MAP,
            festival = festival,
            people = List(people) {
                "p$it"
            },
            frame = frame,
        )

    @Test
    fun thePhotoContestNumbers() {
        val t = Balance.DEFAULT.photos
        assertEquals(listOf(500L, 250L, 100L), t.contestPrizes)
        assertEquals(200, t.fiestaPrizePercent)
        assertEquals(listOf(3, 2, 1), t.contestReputation)
        assertEquals(30, t.festivalPoints)
        assertEquals(6, t.personPoints)
        assertEquals(5, t.maxPeople)
        assertEquals(mapOf(PhotoFrame.FESTIVAL to 20, PhotoFrame.BUNTING to 14, PhotoFrame.PLAIN to 6), t.framePoints)
        assertEquals(mapOf(PhotoFilter.SEASON to 6, PhotoFilter.OLD to 4), t.filterPoints)
        assertEquals(10, t.rollMax)
        assertEquals(40, t.mikaScoreMin)
        assertEquals(80, t.mikaScoreMax)
        assertEquals(200L, t.readerPhotoPesos)
        assertEquals(10, t.readerWeightBonus)
        assertEquals(1, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-956 took one more
        assertEquals(FlowClass.FAUCET, MoneyFlow.READER_PHOTO.flowClass)
    }

    // Entering

    @Test
    fun enteringTodaysFestivalPhotoIsFreeAndOnceAFestival() {
        val shot = world(fruitFair).act("p1", festivalShot)
        assertEquals("Summer Fruit Fair", shot.p("p1").album.single().festival)
        val entered = shot.act("p1", Action.EnterPhoto("photo-1"))
        val entry = entered.photoEntries.single()
        assertEquals(
            PhotoEntry("p1", "photo-1", entered.photoScore("p1", shot.p("p1").album.single()), Clock.at(13, 0)),
            entry,
        )
        assertEquals(shot.p("p1").clock, entered.p("p1").clock)
        assertEquals(shot.p("p1").stamina, entered.p("p1").stamina)
        assertEquals(shot.p("p1").cash, entered.p("p1").cash)
        assertEquals(entry, entered.photoEntryOf("p1"))

        val second = entered.act("p1", festivalShot)
        assertEquals(Rejection.AlreadyEntered, second.refused("p1", Action.EnterPhoto("photo-2")))
    }

    @Test
    fun everyRefusal() {
        // No festival today, or economy events off.
        val ordinary = world(GameDate(9)).act("p1", festivalShot)
        assertEquals(Rejection.NoContestToday, ordinary.refused("p1", Action.EnterPhoto("photo-1")))
        val off = world(fruitFair).let { it.copy(tunables = it.tunables.copy(economyEvents = EventFrequency.OFF)) }
        assertEquals(Rejection.NoContestToday, off.refused("p1", Action.EnterPhoto("photo-1")))

        // A landed typhoon cancels it.
        val shot = world(fruitFair).act("p1", festivalShot)
        val typhoon = Storm(StormStrength.TYPHOON, fruitFair, GameDate(8), 40)
        assertEquals(
            Rejection.ContestCancelled,
            shot.copy(stormToday = typhoon).refused("p1", Action.EnterPhoto("photo-1")),
        )

        // 12:00 to 18:00 only.
        val closed = Rejection.ContestClosed(Clock.at(12, 0), Clock.at(18, 0))
        assertEquals(
            closed,
            shot.with("p1") {
                it.copy(clock = Clock.at(18, 0))
            }.refused("p1", Action.EnterPhoto("photo-1")),
        )
        assertEquals(
            closed,
            shot.with("p1") {
                it.copy(clock = Clock.at(11, 59))
            }.refused("p1", Action.EnterPhoto("photo-1")),
        )

        // No such photo; a photo not from today's festival (the morning's, before the carts, or another day's).
        assertEquals(Rejection.NoSuchPhoto("photo-9"), shot.refused("p1", Action.EnterPhoto("photo-9")))
        val morning = world(fruitFair).with("p1") { it.copy(clock = Clock.at(9, 0)) }.act("p1", festivalShot)
            .with("p1") { it.copy(clock = Clock.at(13, 0)) }
        assertNull(morning.p("p1").album.single().festival)
        assertEquals(Rejection.NotTodaysFestival("photo-1"), morning.refused("p1", Action.EnterPhoto("photo-1")))
        val lastYear = shot.copy(date = GameDate(10 + 112))
        assertEquals(Rejection.NotTodaysFestival("photo-1"), lastYear.refused("p1", Action.EnterPhoto("photo-1")))
    }

    // The score

    @Test
    fun aScoreIsFestivalPeopleFrameFilterAndARoll() {
        val state = world(fruitFair, humans = 6)
        val bare = photo("photo-1")
        val base = state.photoScore("p1", bare)
        assertTrue(base in 0..10, "only the roll: $base")
        assertEquals(base + 30, state.photoScore("p1", bare.copy(festival = "Summer Fruit Fair")))
        assertEquals(base + 12, state.photoScore("p1", bare.copy(people = listOf("p2", "pilar"))))
        assertEquals(
            base + 30,
            state.photoScore("p1", bare.copy(people = listOf("p2", "p3", "p4", "p5", "p6", "pilar"))),
        )
        assertEquals(
            base + 6,
            state.photoScore("p1", bare.copy(people = listOf("pilar", Photo.PET))),
            "a pet isn't a person",
        )
        assertEquals(base + 20, state.photoScore("p1", bare.copy(frame = PhotoFrame.FESTIVAL)))
        assertEquals(base + 14, state.photoScore("p1", bare.copy(frame = PhotoFrame.BUNTING)))
        assertEquals(base + 6, state.photoScore("p1", bare.copy(frame = PhotoFrame.PLAIN)))
        assertEquals(base + 6, state.photoScore("p1", bare.copy(filter = PhotoFilter.SEASON)))
        assertEquals(base + 4, state.photoScore("p1", bare.copy(filter = PhotoFilter.OLD)))
        val best = bare.copy(
            festival = "Summer Fruit Fair",
            people = listOf("p2", "p3", "p4", "p5", "p6"),
            frame = PhotoFrame.FESTIVAL,
            filter = PhotoFilter.SEASON,
        )
        assertEquals(86 + base, state.photoScore("p1", best))
    }

    @Test
    fun theRollIsItsOwnStream() {
        val state = world(fruitFair, humans = 2)
        val bare = photo("photo-1")
        // The same all day and unmoved by the game's stream; every value in 0..10 turns up across ids, days and players.
        assertEquals(state.photoScore("p1", bare), state.copy(rngState = 99).photoScore("p1", bare))
        val rolls = (1..200).flatMap { n ->
            listOf(
                state.photoScore("p1", bare.copy(id = "photo-$n")),
                state.copy(date = GameDate(n)).photoScore("p1", bare),
                state.photoScore("p2", bare.copy(id = "photo-$n")),
            )
        }
        assertEquals((0..10).toSet(), rolls.toSet())
        val other = state.copy(worldSeed = state.worldSeed + 1)
        assertNotEquals(
            (1..50).map { state.photoScore("p1", bare.copy(id = "photo-$it")) },
            (1..50).map { other.photoScore("p1", bare.copy(id = "photo-$it")) },
        )
    }

    // Judging

    @Test
    fun judgedOnlyWithAHumanEntrant() {
        val idle = world(fruitFair)
        val (state, result) = idle.photoContestResults(idle.villageFund)
        assertNull(result)
        assertEquals(idle, state)
        assertNull(idle.sleepAll().lastNight!!.photoContest)

        // Only an AI neighbour's entry (brains never enter; a world without humans): nothing, the entries cleared.
        val noHumans = world(fruitFair).let { s -> s.copy(players = s.players.map { it.copy(human = false) }) }
            .copy(photoEntries = listOf(PhotoEntry("p1", "photo-1", 50, Clock.at(13, 0))))
        val (cleared, none) = noHumans.photoContestResults(10_000)
        assertNull(none)
        assertTrue(cleared.photoEntries.isEmpty())
        assertNull(cleared.hallPhoto)
    }

    @Test
    fun mikaEntersFromTheWorldSeedAndTheDay() {
        val start = world(fruitFair).copy(photoEntries = listOf(PhotoEntry("p1", "photo-1", 0, Clock.at(13, 0))))
        val (_, result) = start.photoContestResults(10_000)
        val mika = assertNotNull(result).ranking.single { it.playerId == MIKA }
        assertEquals("Mika", mika.name)
        assertEquals(1, mika.place)
        assertEquals(0L, mika.prize)
        assertEquals(0, mika.reputation)
        assertEquals(mika.score, start.copy(rngState = 5).photoContestResults(10_000).second!!.placeOf(MIKA)!!.score)
        val scores = (1..300).map { day ->
            start.copy(date = GameDate(day))
        }.filter { it.photoContestToday() }.map { it.photoContestResults(10_000).second!!.placeOf(MIKA)!!.score }
        assertTrue(scores.isNotEmpty())
        assertTrue(scores.all { it in 40..80 }, "$scores")
        val other = start.copy(worldSeed = 1234).photoContestResults(10_000).second!!.placeOf(MIKA)!!.score
        assertTrue(other in 40..80)
    }

    @Test
    fun rankingTiesGoToTheEarlierEntryAndMikaEntersAtClose() {
        val mikaScore = world(fruitFair).copy(photoEntries = listOf(PhotoEntry("p1", "x", 0, Clock.at(13, 0))))
            .photoContestResults(10_000).second!!.placeOf(MIKA)!!.score
        val start = world(fruitFair, humans = 2).copy(
            photoEntries = listOf(
                PhotoEntry("p2", "photo-1", mikaScore, Clock.at(15, 0)),
                PhotoEntry("p1", "photo-1", mikaScore, Clock.at(14, 0)),
            ),
        )
        val ranking = start.photoContestResults(10_000).second!!.ranking
        assertEquals(listOf("p1", "p2", MIKA), ranking.map { it.playerId })
    }

    @Test
    fun prizesComeOutOfTheFundBestFirstDoubledAtTheFiestaAndMikaTakesNone() {
        fun prizes(on: GameDate, fund: Long, scores: List<Int>): Pair<List<Pair<String, Long>>, GameState> {
            val start = world(on, humans = scores.size).copy(
                photoEntries = scores.mapIndexed { i, score ->
                    PhotoEntry("p${i + 1}", "photo-1", score, Clock.at(13, 0))
                },
            )
            val (judged, result) = start.photoContestResults(fund)
            return result!!.ranking.map { it.playerId to it.prize } to judged.copy(villageFund = fund)
                .contestPrizesPaid(result)
        }
        val (normal, paid) = prizes(fruitFair, 10_000, listOf(99, 98, 97))
        assertEquals(listOf("p1" to 500L, "p2" to 250L, "p3" to 100L, MIKA to 0L), normal)
        assertEquals(10_000L - 850, paid.villageFund)
        assertEquals(500L, paid.p("p1").flowsToday[MoneyFlow.CONTEST_PRIZE])
        assertEquals(5_500L, paid.p("p1").cash)
        assertEquals(
            listOf(1_000L, 500L, 200L),
            prizes(fiesta, 10_000, listOf(99, 98, 97)).first.take(3).map {
                it.second
            },
        )

        // A short fund pays best first.
        val (short, emptied) = prizes(fruitFair, 600, listOf(99, 98, 97))
        assertEquals(listOf(500L, 100L, 0L), short.take(3).map { it.second })
        assertEquals(0L, emptied.villageFund)

        // Mika first: no prize for her; the players placed second and third get theirs.
        val (behindMika, _) = prizes(fruitFair, 10_000, listOf(0, 0))
        assertEquals(listOf(MIKA to 0L, "p1" to 250L, "p2" to 100L), behindMika)
    }

    @Test
    fun theNightPaysAfterTheMainContestGivesRibbonsHangsTheWinnerAndSendsANotice() {
        val start = world(fruitFair, fund = 10_000).act(
            "p1",
            festivalShot.copy(people = listOf("pilar", "mel", "rudy", "teddy", "carmen"), frame = PhotoFrame.FESTIVAL),
        )
        val entered = start.act("p1", Action.EnterPhoto("photo-1"))
        assertEquals(Rejection.PhotoInUse("photo-1"), entered.refused("p1", Action.DeletePhoto("photo-1")))
        val morning = entered.sleepAll()

        val result = assertNotNull(morning.lastNight?.photoContest)
        assertEquals(PHOTO_CONTEST, result.contest)
        assertEquals("Summer Fruit Fair", result.festival)
        assertEquals(setOf("p1", MIKA), result.ranking.map { it.playerId }.toSet())
        val mine = result.placeOf("p1")!!
        assertTrue(mine.score >= 80, "festival 30, five people 30, festival frame 20: ${mine.score}")
        assertEquals(1, mine.place, "Mika scores at most 80, the roll lifts p1")
        assertEquals(500L, mine.prize)

        val p1 = morning.p("p1")
        assertEquals(listOf(Ribbon("Summer Fruit Fair", 1, 1, photo = true)), p1.ribbons)
        assertEquals(entered.p("p1").reputation + 3, p1.reputation)
        val flows = morning.lastNight!!.players.single().flows
        assertEquals(500L, flows[MoneyFlow.CONTEST_PRIZE])
        assertEquals(HallPhoto("p1", "photo-1", "Summer Fruit Fair", 10), morning.hallPhoto)
        assertTrue(morning.photoEntries.isEmpty())

        val notice = p1.inbox.single { it.kind == NoticeKind.PHOTO_CONTEST_RESULTS }
        assertEquals(NoticeFrom.VILLAGE_HALL, notice.from)
        assertEquals(listOf(PHOTO_CONTEST, "Juan", "${mine.score}", "1", "${mine.score}", "500"), notice.args)

        // The fund paid the prize as a contest prize line.
        assertTrue(
            morning.fundBook.entries.any {
                it.line == FundLine.CONTEST_PRIZES && it.pesos == 500L &&
                    it.who == "p1"
            },
        )

        // It hangs at the Hall: the photo can't be deleted.
        assertEquals(Rejection.PhotoInUse("photo-1"), morning.refused("p1", Action.DeletePhoto("photo-1")))
    }

    @Test
    fun theMainContestsPrizesComeFirst() {
        // A fund of 900: the main contest's first prize (800) leaves 100 for the photo contest's winner.
        val bag = Inventory.of(ItemIds.TOMATO to 1L, on = fruitFair)
        val start = world(fruitFair, fund = 900).with("p1") { it.copy(inventory = bag) }
            .act("p1", Action.EnterContest(ItemIds.TOMATO))
            .act(
                "p1",
                festivalShot.copy(
                    people = listOf("pilar", "mel", "rudy", "teddy", "carmen"),
                    frame = PhotoFrame.FESTIVAL,
                ),
            )
            .act("p1", Action.EnterPhoto("photo-1"))
        val (main, mainResult) = start.contestResults()
        val (_, photos) = main.photoContestResults(main.villageFund - mainResult!!.ranking.sumOf { it.prize })
        assertEquals(800L, mainResult.placeOf("p1")!!.prize)
        assertEquals(100L, photos!!.placeOf("p1")!!.prize)
        val morning = start.sleepAll()
        assertEquals(800L, morning.lastNight!!.contest!!.placeOf("p1")!!.prize)
        assertEquals(100L, morning.lastNight!!.photoContest!!.placeOf("p1")!!.prize)
    }

    @Test
    fun theHallPhotoIsReplacedAtTheNextFestivalsResults() {
        val hung = HallPhoto("p1", "photo-1", "Summer Fruit Fair", 10)
        val next = world(fiesta, humans = 2).copy(
            hallPhoto = hung,
            photoEntries = listOf(PhotoEntry("p2", "photo-1", 99, Clock.at(13, 0))),
        )
        assertEquals(HallPhoto("p2", "photo-1", "Village Fiesta", 22), next.photoContestResults(10_000).first.hallPhoto)

        // Mika wins: her photo hangs (no photo id) and p1's may be deleted again.
        val mikaWins = world(fiesta).copy(
            hallPhoto = hung,
            photoEntries = listOf(PhotoEntry("p1", "photo-2", 0, Clock.at(13, 0))),
        ).photoContestResults(10_000).first
        assertEquals(HallPhoto(MIKA, null, "Village Fiesta", 22), mikaWins.hallPhoto)

        // No judged contest (nobody entered): the photo keeps hanging.
        val quiet = world(fiesta).copy(hallPhoto = hung)
        assertEquals(hung, quiet.photoContestResults(10_000).first.hallPhoto)

        // While it hangs, its owner can't delete it; another photo goes.
        val album = world(GameDate(15)).act("p1", festivalShot).act("p1", festivalShot).copy(hallPhoto = hung)
        assertEquals(Rejection.PhotoInUse("photo-1"), album.refused("p1", Action.DeletePhoto("photo-1")))
        assertEquals(1, album.act("p1", Action.DeletePhoto("photo-2")).p("p1").album.size)
    }

    // The reader's photo

    @Test
    fun theDailyTakesOneEntryAPlayerAWeekMondayToFriday() {
        assertEquals(Weekday.MONDAY, monday.weekday)
        assertEquals(Weekday.FRIDAY, friday.weekday)
        val two = world(monday).act("p1", festivalShot).act("p1", festivalShot)
        assertEquals(Rejection.NoSuchPhoto("photo-9"), two.refused("p1", Action.SendToDaily("photo-9")))
        val sent = two.act("p1", Action.SendToDaily("photo-1"))
        assertEquals(listOf(DailyEntry("p1", "photo-1", 8)), sent.dailyEntries)
        assertEquals(two.p("p1").clock, sent.p("p1").clock)
        assertEquals(Rejection.PhotoInUse("photo-1"), sent.refused("p1", Action.DeletePhoto("photo-1")))

        // Replaced, not added, until Friday.
        val replaced = sent.copy(date = friday).act("p1", Action.SendToDaily("photo-2"))
        assertEquals(listOf(DailyEntry("p1", "photo-2", 12)), replaced.dailyEntries)
        assertEquals("photo-2", replaced.dailyEntryOf("p1")!!.photoId)

        // Saturday and Sunday the Daily is closed.
        assertEquals(Rejection.DailyClosed, sent.copy(date = GameDate(13)).refused("p1", Action.SendToDaily("photo-1")))
        assertEquals(Rejection.DailyClosed, sent.copy(date = GameDate(14)).refused("p1", Action.SendToDaily("photo-1")))
    }

    @Test
    fun fridayNightPicksOnePaysTwoHundredAfterInflationAndSendsANotice() {
        val inflated = world(friday).copy(priceIndexPermille = 1_100).act("p1", festivalShot)
            .act("p1", Action.SendToDaily("photo-1"))
        val morning = inflated.sleepAll()
        val pick = ReaderPhoto("p1", "photo-1", 13)
        assertEquals(pick, morning.readerPhoto)
        assertEquals(pick, morning.lastNight!!.readerPhoto)
        assertTrue(morning.dailyEntries.isEmpty())
        val flows = morning.lastNight!!.players.single().flows
        assertEquals(220L, flows[MoneyFlow.READER_PHOTO])
        val notice = morning.p("p1").inbox.single { it.kind == NoticeKind.READER_PHOTO_PICKED }
        assertEquals(NoticeFrom.DAILY, notice.from)
        assertEquals(listOf("photo-1", "220"), notice.args)

        // Printed this week, it can't be deleted; the next week it can.
        assertEquals(Rejection.PhotoInUse("photo-1"), morning.refused("p1", Action.DeletePhoto("photo-1")))
        assertNull(morning.copy(date = GameDate(15)).refused("p1", Action.DeletePhoto("photo-1")))
    }

    @Test
    fun noPickBeforeFridayOrWithoutEntries() {
        val thursday = world(GameDate(11)).act("p1", festivalShot).act("p1", Action.SendToDaily("photo-1"))
        val (same, none) = thursday.readerPhotoPicked()
        assertNull(none)
        assertEquals(thursday, same)
        val night = thursday.sleepAll()
        assertNull(night.readerPhoto)
        assertEquals(1, night.dailyEntries.size, "the week's entry waits for Friday")
        assertNull(world(friday).readerPhotoPicked().second)
    }

    @Test
    fun thePickIsWeightedByScorePlusTenFromItsOwnStream() {
        val start = world(friday, humans = 2)
            .act("p1", festivalShot.copy(people = emptyList()))
            .act(
                "p2",
                festivalShot.copy(
                    people = listOf("pilar", "mel", "rudy", "teddy", "carmen"),
                    frame = PhotoFrame.BUNTING,
                ),
            )
            .act("p1", Action.SendToDaily("photo-1"))
            .act("p2", Action.SendToDaily("photo-1"))
        // The same pick whatever the game's stream; the losers get nothing.
        val (picked, pick) = start.readerPhotoPicked()
        assertEquals(pick, start.copy(rngState = 77).readerPhotoPicked().second)
        val loser = if (pick!!.playerId == "p1") "p2" else "p1"
        assertNull(picked.p(loser).flowsToday[MoneyFlow.READER_PHOTO])
        assertEquals(200L, picked.p(pick.playerId).flowsToday[MoneyFlow.READER_PHOTO])

        // Over many worlds, p2's heavier photo (score + 10) wins more often, and p1's still wins some.
        val wins = (1..400).map { seed -> start.copy(worldSeed = seed).readerPhotoPicked().second!!.playerId }
        val p2 = wins.count { it == "p2" }
        assertTrue(p2 in 240..380, "p2 won $p2 of 400")
    }

    // Saves

    @Test
    fun entriesAndPhotosSurviveASave() {
        val state = world(fruitFair).act("p1", festivalShot).act("p1", Action.EnterPhoto("photo-1"))
            .act("p1", Action.SendToDaily("photo-1"))
            .copy(
                hallPhoto = HallPhoto(MIKA, null, "Village Fiesta", 22),
                readerPhoto = ReaderPhoto("p1", "photo-1", 6),
            )
            .with("p1") { it.copy(ribbons = listOf(Ribbon("Harvest Fair", 1, 2, photo = true))) }
        assertEquals(DecodeResult.Ok(state, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(state)))
    }

    @Test
    fun aVersion50SaveHasNoEntriesOrPhotosAndDefaultNumbers() {
        assertEquals(53, SaveCodec.CURRENT_VERSION)
        val state = GameState.newFarmer(seed = 1)
        val json = SaveCodec.encode(state).replace("\"version\":${SaveCodec.CURRENT_VERSION}", "\"version\":50")
        val result = SaveCodec.decode(json)
        assertIs<DecodeResult.Ok>(result)
        assertEquals(50, result.fromVersion)
        assertTrue(result.state.photoEntries.isEmpty())
        assertTrue(result.state.dailyEntries.isEmpty())
        assertNull(result.state.hallPhoto)
        assertNull(result.state.readerPhoto)
        assertEquals(PhotoTunables(), result.state.tunables.photos)
        assertEquals(state, result.state)
    }
}
