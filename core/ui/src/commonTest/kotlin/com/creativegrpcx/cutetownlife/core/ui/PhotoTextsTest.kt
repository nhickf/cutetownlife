package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.Family
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HallPhoto
import com.creativegrpcx.cutetownlife.core.sim.MIKA
import com.creativegrpcx.cutetownlife.core.sim.Notice
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.PetChoice
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.PhotoFilter
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.sim.PhotoProblem
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import com.creativegrpcx.cutetownlife.core.sim.newSolo
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoTextsTest {
    private val farmPhoto = Photo("photo-1", day = 9, clock = Clock.at(10, 20), map = "village-v1", place = "Your farm")

    @Test
    fun theChipStopsTheClock() {
        assertEquals("Clock stopped · 09:40", clockStoppedChip(Clock.at(9, 40)))
    }

    @Test
    fun tabsFiltersAndFramesHaveTheirNames() {
        assertEquals(listOf("Pose", "Filter", "Frame", "Stickers", "Album"), PhotoTab.entries.map { it.title() })
        assertEquals(
            listOf("Dry sun", "Rainy", "Typhoon", "Cool"),
            Season.entries.map { PhotoFilter.SEASON.title(it) },
        )
        assertEquals("None", PhotoFilter.NONE.title(Season.DRY))
        assertEquals("Old", PhotoFilter.OLD.title(Season.COOL))
        assertEquals("Plain", PhotoFrame.PLAIN.title(null))
        assertEquals("Bunting", PhotoFrame.BUNTING.title(null))
        assertEquals("Fiesta frame", PhotoFrame.FESTIVAL.title(festivalNamed("Village Fiesta")))
        assertEquals("Christmas frame", PhotoFrame.FESTIVAL.title(festivalNamed("Christmas Festival")))
    }

    @Test
    fun everyFestivalHasItsOwnFrameName() {
        val names = Calendar.festivals.map { festivalFrameName(it) }
        // Every festival is in the short-name list, so no frame reads "Village Fiesta frame".
        Calendar.festivals.forEach { assertTrue(festivalShortName(it).length <= "Neighbors' Day".length, it.name) }
        assertEquals(names.size, names.toSet().size, names.toString())
        names.forEach { assertTrue(it.endsWith(" frame"), it) }
    }

    @Test
    fun thePeopleLinesThreeCases() {
        assertEquals("Just you", photoPeopleLine(emptyList()))
        assertEquals("With Mara, Jun and Nita", photoPeopleLine(listOf("Mara", "Jun", "Nita")))
        assertEquals("With Mara, Jun, Nita and 2 more", photoPeopleLine(listOf("Mara", "Jun", "Nita", "Ana", "Lu")))
        assertEquals("With Mara", photoPeopleLine(listOf("Mara")))
        assertEquals("With Mara and Jun", photoPeopleLine(listOf("Mara", "Jun")))

        assertEquals("At the farm · just you", photoLine("At the farm", emptyList()))
        assertEquals("At the farm · with Mara, Jun and Nita", photoLine("At the farm", listOf("Mara", "Jun", "Nita")))
        assertEquals(
            "At the farm · with Mara, Jun, Nita and 1 more",
            photoLine("At the farm", listOf("Mara", "Jun", "Nita", "Ana")),
        )
    }

    @Test
    fun longNamesNameFewerPeople() {
        val long = listOf("Maximiliana Cruz", "Bartholomew Lee", "Esmeralda Santos", "Florentino Diaz")
        val line = photoLine("At the Hardware Store", long)
        assertTrue(line.length <= PHOTO_MAX_LINE, line)
        assertTrue(line.endsWith("more") || line.endsWith("others"), line)
    }

    @Test
    fun placesReadByName() {
        assertEquals("At the farm", photoPlacePhrase("Your farm", "village-v1"))
        assertEquals("At Nita's house", photoPlacePhrase("Nita's house", "village-v1"))
        assertEquals("At the quarry", photoPlacePhrase(null, "quarry"))
        assertEquals("At home", photoPlacePhrase(null, "house-2"))
        assertEquals("In the village", photoPlacePhrase(null, "somewhere-new"))
    }

    @Test
    fun thePhotoNamesWhoWasInTheShot() {
        val world = GameState.newSolo(seed = 1, role = Role.FARMER, pet = PetChoice.DOG, petName = "Bantay")
        val me = world.players.first { it.human }
        val neighbour = world.players.first { !it.human }
        val child = Child("child-1", "Luz", Pronoun.SHE, GameDate(1), adopted = false, ageAtArrival = 0)
        val state = world.copy(
            players = world.players.map { if (it.id == me.id) it.copy(family = Family(listOf(child))) else it },
        )
        val photo = farmPhoto.copy(people = listOf(me.id, "pilar", neighbour.id, "child-1", Photo.PET))
        assertEquals(listOf("Grandma Pilar", neighbour.name, "Luz", "Bantay"), state.photoPeopleNames(me.id, photo))
        assertTrue(state.photoLine(me.id, photo).startsWith("At the farm · with Grandma Pilar, "))
        assertEquals("At the farm · just you", state.photoLine(me.id, farmPhoto.copy(people = listOf(me.id))))
    }

    @Test
    fun anEntrysDetails() {
        val photo = Photo(
            "photo-2",
            day = 22,
            clock = Clock.at(10, 20),
            map = "village-v1",
            place = "Plaza",
            festival = "Village Fiesta",
            people = listOf("a", "b", "c", "d", Photo.PET),
            frame = PhotoFrame.BUNTING,
        )
        assertEquals("10:20 at the plaza · 4 people · Bunting frame", photoEntryDetails(photo, null))
        assertEquals(
            "10:20 at the plaza · 1 person · Fiesta frame",
            photoEntryDetails(
                photo.copy(people = listOf("a"), frame = PhotoFrame.FESTIVAL),
                festivalNamed("Village Fiesta"),
            ),
        )
        assertEquals(
            "10:20 at the plaza · 0 people",
            photoEntryDetails(photo.copy(people = emptyList(), frame = PhotoFrame.NONE), null),
        )
    }

    @Test
    fun theHallLineNamesTheWinner() {
        assertEquals(
            "Winning photo, Fiesta · by Juan",
            hallPhotoLine(festivalNamed("Village Fiesta"), "Village Fiesta", "Juan"),
        )
        val world = GameState.newSolo(seed = 1, role = Role.FARMER)
        val me = world.players.first { it.human }
        assertNull(world.hallPhotoLine(me.id))
        val mika = world.copy(hallPhoto = HallPhoto(MIKA, null, "Christmas Festival", 109))
        assertEquals("Winning photo, Christmas · by Mika", mika.hallPhotoLine(me.id))
        val mine = world.copy(hallPhoto = HallPhoto(me.id, "photo-1", "Village Fiesta", 22))
        assertEquals("Winning photo, Fiesta · by you", mine.hallPhotoLine(me.id))
    }

    @Test
    fun theReaderPhotoCredit() {
        assertEquals("Harvest at the farm, by Juan. ₱200 paid.", readerPhotoCredit(farmPhoto, "Juan", 200))
        assertEquals(
            "Fiesta at the plaza, by you. ₱200 paid.",
            readerPhotoCredit(farmPhoto.copy(place = "Plaza", festival = "Village Fiesta"), "you", 200),
        )
        val long = readerPhotoCredit(farmPhoto.copy(place = "Hardware Store"), "Maximiliana Cruz", 1_200)
        assertTrue(long.length <= PHOTO_MAX_LINE, long)
    }

    @Test
    fun framingWords() {
        assertEquals("Small · ₱150", frameChoice(FrameSize.SMALL, 150))
        assertEquals("Large · ₱400", frameChoice(FrameSize.LARGE, 400))
    }

    @Test
    fun eachNoticeKindHasAText() {
        val contest = Notice(
            22,
            NoticeFrom.VILLAGE_HALL,
            NoticeKind.PHOTO_CONTEST_RESULTS,
            listOf("Photo contest", "Mika", "72", "2", "60", "250"),
        )
        assertEquals("Photo contest: Mika's photo won with 72. Yours placed 2nd with 60 and won ₱250.", contest.text())
        val watched = contest.copy(args = listOf("Photo contest", "Mika", "72", "0", "0", "0"))
        assertEquals("Photo contest: Mika's photo won with 72.", watched.text())
        val reader = Notice(27, NoticeFrom.DAILY, NoticeKind.READER_PHOTO_PICKED, listOf("photo-3", "200"))
        assertEquals("The Village Daily printed your photo today. ₱200 paid.", reader.text())
    }

    @Test
    fun refusalsHaveWords() {
        assertEquals(ALBUM_FULL, photoRefusalLine(Rejection.AlbumFull))
        PhotoProblem.entries.forEach { assertNotNull(photoRefusalLine(Rejection.InvalidPhoto(it)), it.name) }
        assertEquals("Already framed small", photoRefusalLine(Rejection.FramedAlready("photo-1", FrameSize.SMALL)))
        assertNull(photoRefusalLine(Rejection.TooLate(60)))
    }

    @Test
    fun everyLineFits() {
        val fiesta = festivalNamed("Village Fiesta")
        val lines = buildList {
            add(clockStoppedChip(Clock.at(23, 59)))
            addAll(PhotoTab.entries.map { it.title() })
            addAll(PhotoPose.entries.map { it.title() })
            addAll(PhotoSticker.entries.map { it.title() })
            add(stickerLimitLine(8))
            addAll(
                listOf(
                    CAMERA_APP,
                    ALBUM_TAB,
                    HIDE_CONTROLS,
                    TAP_TO_SHOW,
                    SAVED_TO_ALBUM,
                    ALBUM_FULL,
                    TAKE_ANOTHER,
                    SAVE_TO_PHONE,
                ),
            )
            addAll(
                listOf(
                    SHARE_PHOTO,
                    PHOTO_NOT_SAVED,
                    PHOTO_MARK,
                    MARK_ON,
                    MARK_OFF,
                    MARK_TEXT,
                    MARK_NOTE,
                    DELETE_PHOTO_QUESTION,
                ),
            )
            addAll(
                listOf(
                    DELETE_PHOTO_NOTE,
                    DELETE_PHOTO,
                    KEEP_PHOTO,
                    PHOTO_MISSING,
                    ALBUM_EMPTY,
                    FRAME_IT,
                    FRAMED_OVERNIGHT,
                ),
            )
            addAll(listOf(FRAME_ARRIVED, WALLS_ONLY, WALL_SPOT, PHOTO_CONTEST_TITLE, NO_FESTIVAL_PHOTO, PHOTO_ENTERED))
            addAll(
                listOf(
                    ENTER_PHOTO,
                    ENTER_PHOTO_CONTEST,
                    CONTEST_CLOSED_NOW,
                    ALREADY_ENTERED,
                    CONTEST_CANCELLED,
                    SHOW_OLDER,
                    SEND_TO_DAILY,
                    SENT_THIS_WEEK,
                    ONE_A_WEEK,
                    DAILY_WEEKDAYS,
                    SENT_TO_DAILY,
                    READER_PHOTO,
                ),
            )
            addAll(
                listOf(
                    READER_PHOTO_YOURS,
                    SAVE_PHOTO,
                    SAVED_TO_PHONE,
                    PHOTOS_DECLINED,
                    PHOTO_LIBRARY_PURPOSE,
                    SAVED_TO_FILE,
                ),
            )
            Season.entries.forEach { season -> addAll(PhotoFilter.entries.map { it.title(season) }) }
            Calendar.festivals.forEach { festival ->
                addAll(PhotoFrame.entries.map { it.title(festival) })
                add(hallPhotoLine(festival, festival.name, "Maximiliana Cruz"))
                add(
                    readerPhotoCredit(
                        farmPhoto.copy(festival = festival.name, place = "Hardware Store"),
                        "Maximiliana Cruz",
                        10_000,
                    ),
                )
            }
            addAll(photoContestRule(Clock.at(18, 0)))
            addAll(dailyRule(10_000))
            add(albumSeasonHeader(GameDate(400)))
            add(frameChoice(FrameSize.LARGE, 10_000))
            add(photoPlaceLine(0, 0))
            add(photoPlaceLine(3, 10_000))
            add(photoWinnerLine("Maximiliana Cruz", yours = false))
            add(photoWinnerLine("Me", yours = true))
            add(
                photoEntryDetails(
                    farmPhoto.copy(place = "Hardware Store", people = List(5) { "p$it" }, frame = PhotoFrame.FESTIVAL),
                    fiesta,
                ),
            )
            PhotoProblem.entries.forEach { add(photoRefusalLine(Rejection.InvalidPhoto(it))!!) }
            add(photoRefusalLine(Rejection.PhotoInUse("photo-1"))!!)
            add(photoRefusalLine(Rejection.NotTodaysFestival("photo-1"))!!)
            add(photoRefusalLine(Rejection.DailyClosed)!!)
            add(photoRefusalLine(Rejection.NoSuchPhoto("photo-1"))!!)
            add(photoRefusalLine(Rejection.NoSuchFrame("frame-1"))!!)
            add(photoRefusalLine(Rejection.FramedAlready("photo-1", FrameSize.LARGE))!!)
            add(readerPhotoPicked(listOf("photo-1", "10000")))
        }
        lines.forEach { assertTrue(it.isNotBlank() && it.length <= PHOTO_MAX_LINE, "\"$it\" (${it.length})") }
        // The notice runs two sentences; each fits.
        photoContestResults(listOf("Photo contest", "Maximiliana Cruz", "100", "3", "100", "10000"))
            .split(". ")
            .forEach { assertTrue(it.length <= PHOTO_MAX_LINE, it) }
    }
}
