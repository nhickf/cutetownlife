package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.CHAIR
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.PHOTO_FRAME_LARGE
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind.PHOTO_FRAME_SMALL
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject

/**
 * CTL-950 (D-1203, D-1204): photos in the engine, the album and framed photos. House 1's room is 8 × 7: floor columns
 * 1..6 and rows 2..5, the door at (3, 6); its back wall row is 1, columns 1..6 but the door's column 3.
 */
class PhotosTest {
    private val t = Balance.DEFAULT
    private val fruitFair = GameDate(10) // Dry 10, Summer Fruit Fair
    private val GameState.player: Player get() = players.first { it.id == SOLO_PLAYER_ID }

    private fun GameState.withPlayer(change: (Player) -> Player) =
        copy(players = players.map { if (it.id == SOLO_PLAYER_ID) change(it) else it })

    private fun GameState.act(action: Action): GameState {
        val outcome = reduce(this, action)
        assertNull(outcome.rejection, "$action")
        return outcome.state
    }

    private fun GameState.refusal(action: Action): Rejection? = reduce(this, action).rejection

    private val home = GameState.newFarmer(seed = 1).withPlayer { it.copy(cash = 5_000) }

    private val shot = Action.TakePhoto(map = VILLAGE_MAP, place = "Plaza", people = listOf("pilar"))

    /** [home] with a photo and a [size] frame for it arrived in the box (as the morning after framing). */
    private fun withFrame(vararg sizes: FrameSize): GameState = home.act(shot).withPlayer { p ->
        p.copy(
            furniture = p.furniture.copy(
                framed = sizes.mapIndexed { i, size -> FramedPhoto("frame-${i + 1}", size, "photo-1") },
                nextFrame = sizes.size + 1,
            ),
        )
    }

    @Test
    fun thePhotoNumbers() {
        assertEquals(
            PhotoTunables(albumMax = 500, maxStickers = 8, frameSmallPesos = 150, frameLargePesos = 400),
            t.photos,
        )
        assertEquals(0, Tunables.CONSTRUCTOR_SLOTS_LEFT) // CTL-980 took the last
        assertEquals(1, PHOTO_FRAME_SMALL.width)
        assertEquals(2, PHOTO_FRAME_LARGE.width)
        assertTrue(PHOTO_FRAME_SMALL.onWall && PHOTO_FRAME_LARGE.onWall)
        assertEquals(listOf(PHOTO_FRAME_SMALL, PHOTO_FRAME_LARGE), FurnitureKind.entries.filter { it.onWall })
    }

    // Taking and deleting

    @Test
    fun takingAPhotoAddsItsMetadataWithNoClockOrStamina() {
        val at = home.withPlayer { it.copy(clock = Clock.at(9, 30)) }
        val outcome = reduce(at, shot.copy(frame = PhotoFrame.PLAIN, filter = PhotoFilter.OLD, stickers = 3))
        assertNull(outcome.rejection)
        assertEquals("photo-1", outcome.photoId)
        val after = outcome.state.player
        assertEquals(
            listOf(
                Photo(
                    id = "photo-1",
                    day = 1,
                    clock = Clock.at(9, 30),
                    map = VILLAGE_MAP,
                    place = "Plaza",
                    festival = null,
                    people = listOf("pilar"),
                    frame = PhotoFrame.PLAIN,
                    filter = PhotoFilter.OLD,
                    stickers = 3,
                ),
            ),
            after.album,
        )
        assertEquals(Clock.at(9, 30), after.clock)
        assertEquals(at.player.stamina, after.stamina)
        assertEquals(at.player.cash, after.cash)
        // Ids count on after a delete: never the same twice.
        val second = outcome.state.act(Action.DeletePhoto("photo-1"))
        assertEquals("photo-2", reduce(second, shot).photoId)
    }

    @Test
    fun aFestivalPhotoIsTheVillageOnAFestivalDayFromNoon() {
        val fair = home.copy(date = fruitFair)
        fun festival(state: GameState, map: String, at: Clock) =
            reduce(state.withPlayer { it.copy(clock = at) }, shot.copy(map = map)).state.player.album.last().festival
        assertEquals("Summer Fruit Fair", festival(fair, VILLAGE_MAP, Clock.at(12, 0)))
        assertNull(festival(fair, VILLAGE_MAP, Clock.at(11, 59)))
        assertNull(festival(fair, "house-1", Clock.at(15, 0)))
        assertNull(festival(home, VILLAGE_MAP, Clock.at(15, 0)))
        val off = fair.copy(tunables = fair.tunables.copy(economyEvents = EventFrequency.OFF))
        assertNull(festival(off, VILLAGE_MAP, Clock.at(15, 0)))
        // The festival frame is offered on the festival day, morning too.
        assertNull(fair.refusal(shot.copy(frame = PhotoFrame.FESTIVAL)))
    }

    @Test
    fun takePhotoRefusals() {
        assertEquals(Rejection.InvalidPhoto(PhotoProblem.MAP), home.refusal(shot.copy(map = "")))
        assertEquals(Rejection.InvalidPhoto(PhotoProblem.STICKERS), home.refusal(shot.copy(stickers = 9)))
        assertEquals(Rejection.InvalidPhoto(PhotoProblem.STICKERS), home.refusal(shot.copy(stickers = -1)))
        assertNull(home.refusal(shot.copy(stickers = 8)))
        assertEquals(
            Rejection.InvalidPhoto(PhotoProblem.FESTIVAL_FRAME),
            home.refusal(shot.copy(frame = PhotoFrame.FESTIVAL)),
        )
        val person = Rejection.InvalidPhoto(PhotoProblem.PERSON)
        assertEquals(person, home.refusal(shot.copy(people = listOf("nobody"))))
        assertEquals(person, home.refusal(shot.copy(people = listOf("pilar", "pilar"))))
        assertEquals(person, home.refusal(shot.copy(people = listOf(Photo.PET)))) // no pet
        assertEquals(person, home.refusal(shot.copy(people = listOf("child-1")))) // no child
        val family = home.withPlayer {
            it.copy(
                pet = Pet(PetKind.CAT, "Mochi", lastCaredOn = 1),
                family = Family(
                    children = listOf(
                        Child("child-1", "Luz", Pronoun.SHE, GameDate(1), adopted = false, ageAtArrival = 0),
                    ),
                ),
            )
        }
        assertNull(family.refusal(shot.copy(people = listOf(SOLO_PLAYER_ID, "pilar", "child-1", Photo.PET))))
    }

    @Test
    fun theAlbumHoldsAtMostItsCap() {
        val small = home.copy(tunables = t.copy(photos = t.photos.copy(albumMax = 2)))
        val full = small.act(shot).act(shot)
        assertEquals(Rejection.AlbumFull, full.refusal(shot))
        // AlbumFull comes before the fields are checked.
        assertEquals(Rejection.AlbumFull, full.refusal(shot.copy(stickers = 99)))
        assertEquals(2, full.player.album.size)
        assertNull(full.act(Action.DeletePhoto("photo-1")).refusal(shot))
    }

    @Test
    fun deletingAndPhotoInUse() {
        val taken = home.act(shot).act(shot)
        assertEquals(Rejection.NoSuchPhoto("photo-9"), taken.refusal(Action.DeletePhoto("photo-9")))
        val ordered = taken.act(Action.FramePhoto("photo-1", FrameSize.SMALL))
        // On order and, the next morning, in the box: the photo stays.
        assertEquals(Rejection.PhotoInUse("photo-1"), ordered.refusal(Action.DeletePhoto("photo-1")))
        val morning = ordered.act(Action.Sleep)
        assertEquals(Rejection.PhotoInUse("photo-1"), morning.refusal(Action.DeletePhoto("photo-1")))
        val deleted = morning.act(Action.DeletePhoto("photo-2"))
        assertEquals(listOf("photo-1"), deleted.player.album.map { it.id })
    }

    // Framing

    @Test
    fun framingCostsItsPriceAfterInflationAndArrivesInTheBoxNextMorning() {
        val inflated = home.act(shot).copy(priceIndexPermille = 1_040)
        assertEquals(156L, inflated.framePrice(FrameSize.SMALL))
        assertEquals(416L, inflated.framePrice(FrameSize.LARGE))
        val ordered = inflated.act(Action.FramePhoto("photo-1", FrameSize.LARGE))
        assertEquals(5_000L - 416, ordered.player.cash)
        assertEquals(-416L, ordered.player.flowsToday[MoneyFlow.FURNITURE])
        assertEquals(inflated.player.clock, ordered.player.clock)
        assertEquals(listOf(FramedPhoto("frame-1", FrameSize.LARGE, "photo-1")), ordered.player.furniture.framing)
        assertEquals(emptyList(), ordered.player.furniture.framed)
        assertEquals(0, ordered.player.furniture.owned(PHOTO_FRAME_LARGE))
        // Not hung before it arrives.
        assertEquals(Rejection.NoSuchFrame("frame-1"), ordered.refusal(Action.HangFrame("frame-1", 1, 1)))

        val morning = ordered.act(Action.Sleep)
        val furniture = morning.player.furniture
        assertEquals(listOf(FramedPhoto("frame-1", FrameSize.LARGE, "photo-1")), furniture.framed)
        assertEquals(emptyList(), furniture.framing)
        assertEquals(emptyMap(), furniture.box) // frames are never in the box map
        assertEquals(1, furniture.owned(PHOTO_FRAME_LARGE))
        assertEquals(listOf("frame-1"), morning.lastNight!!.players.single().framesArrived)
        // Never sold at the Hardware Store.
        assertNull(home.furniturePrice(PHOTO_FRAME_SMALL))
        assertEquals(Rejection.NotForSale(PHOTO_FRAME_SMALL), home.refusal(Action.BuyFurniture(PHOTO_FRAME_SMALL)))
    }

    @Test
    fun framingRefusals() {
        val taken = home.act(shot)
        assertEquals(Rejection.NoSuchPhoto("photo-2"), taken.refusal(Action.FramePhoto("photo-2", FrameSize.SMALL)))
        val small = taken.act(Action.FramePhoto("photo-1", FrameSize.SMALL))
        assertEquals(
            Rejection.FramedAlready("photo-1", FrameSize.SMALL),
            small.refusal(Action.FramePhoto("photo-1", FrameSize.SMALL)),
        )
        val both = small.act(Action.FramePhoto("photo-1", FrameSize.LARGE)) // the other size is allowed
        assertEquals(listOf("frame-1", "frame-2"), both.player.furniture.framing.map { it.frameId })
        assertEquals(
            Rejection.FramedAlready("photo-1", FrameSize.LARGE),
            both.act(Action.Sleep).refusal(Action.FramePhoto("photo-1", FrameSize.LARGE)),
        )
        val broke = taken.withPlayer { it.copy(cash = 149) }
        assertEquals(Rejection.NotEnoughCash(150, 149), broke.refusal(Action.FramePhoto("photo-1", FrameSize.SMALL)))
    }

    @Test
    fun aFrameCountsInNetWorthAtItsPriceLikeFurniture() {
        val before = home.act(shot)
        val ordered = before.act(Action.FramePhoto("photo-1", FrameSize.LARGE))
        val asset = 400L * t.assetResalePercent / 100
        assertEquals(before.netWorth(SOLO_PLAYER_ID) - 400 + asset, ordered.netWorth(SOLO_PLAYER_ID))
        assertEquals(400L, ordered.player.furniture.bought(t))
    }

    // The wall

    @Test
    fun theBackWallRowSkipsTheDoorsColumn() {
        val wall = HouseRooms.of(0).wall
        assertEquals(setOf(1, 2, 4, 5, 6).map { Tile(it, 1) }.toSet(), wall)
        assertEquals(1, HouseRooms.of(1).wall.first().y)
        assertTrue(Tile(5, 1) !in HouseRooms.of(1).wall) // house-2's door column
    }

    @Test
    fun aFrameHangsOnTheBackWallAndNowhereElse() {
        val framed = withFrame(FrameSize.SMALL, FrameSize.LARGE)
        val hung = framed.act(Action.HangFrame("frame-1", 1, 1))
        assertEquals(Placement(PHOTO_FRAME_SMALL, 1, 1), hung.player.furniture.framed[0].placement)
        assertEquals(hung.player.clock, framed.player.clock)
        // WallOnly: on the floor, on the door's column, half off the wall, above the wall.
        assertEquals(Rejection.WallOnly, hung.refusal(Action.HangFrame("frame-2", 4, 3)))
        assertEquals(Rejection.WallOnly, hung.refusal(Action.HangFrame("frame-2", 2, 1))) // covers column 3
        assertEquals(Rejection.WallOnly, hung.refusal(Action.HangFrame("frame-2", 6, 1))) // column 7 is the wall
        assertEquals(Rejection.WallOnly, hung.refusal(Action.HangFrame("frame-2", 4, 0)))
        // SpotTaken by another frame only.
        assertEquals(Rejection.SpotTaken, hung.refusal(Action.HangFrame("frame-2", 1, 1)))
        val both = hung.act(Action.HangFrame("frame-2", 4, 1))
        assertEquals(
            listOf(Placement(PHOTO_FRAME_SMALL, 1, 1), Placement(PHOTO_FRAME_LARGE, 4, 1)),
            both.player.furniture.hung,
        )
        // Moving a hung frame ignores its own spot; storing puts it back in the box.
        val moved = both.act(Action.HangFrame("frame-2", 5, 1))
        assertEquals(Placement(PHOTO_FRAME_LARGE, 5, 1), moved.player.furniture.framed[1].placement)
        val stored = moved.act(Action.StoreFrame("frame-2"))
        assertNull(stored.player.furniture.framed[1].placement)
        assertEquals(Rejection.NoSuchFrame("frame-9"), stored.refusal(Action.StoreFrame("frame-9")))
        // A frame is never placed through the floor pieces' action.
        assertEquals(
            Rejection.NotInBox(PHOTO_FRAME_SMALL),
            stored.refusal(Action.PlaceFurniture(PHOTO_FRAME_SMALL, 2, 1)),
        )
    }

    @Test
    fun aFloorPieceOnTheWallIsWallOnly() {
        val room = HouseRooms.of(0)
        assertEquals(Rejection.WallOnly, placementRefusal(room, room.starter, Placement(CHAIR, 1, 1)))
        val boxed = home.withPlayer { it.copy(furniture = it.furniture.copy(box = mapOf(CHAIR to 1))) }
        assertEquals(Rejection.WallOnly, boxed.refusal(Action.PlaceFurniture(CHAIR, 4, 1)))
    }

    @Test
    fun aFrameNeverBlocksAFloorPlacementOrAPath() {
        // Every wall tile hung: floor placements and paths are as they were without them.
        val room = HouseRooms.of(0)
        val wallFull = room.wall.map { Placement(PHOTO_FRAME_SMALL, it.x, it.y) }
        val chairs = room.floor.map { Placement(CHAIR, it.x, it.y) }
        chairs.forEach { chair ->
            assertEquals(
                placementRefusal(room, room.starter, chair),
                placementRefusal(room, room.starter, chair, hung = wallFull),
                "$chair",
            )
        }
        val framed = withFrame(FrameSize.SMALL, FrameSize.SMALL).act(Action.HangFrame("frame-1", 1, 1))
            .act(Action.HangFrame("frame-2", 4, 1))
            .withPlayer { it.copy(furniture = it.furniture.copy(box = mapOf(CHAIR to 2))) }
        // The tiles right under the frames take floor pieces, and the door path is unchanged.
        assertNull(framed.refusal(Action.PlaceFurniture(CHAIR, 1, 2)))
        assertNull(framed.act(Action.PlaceFurniture(CHAIR, 1, 2)).refusal(Action.PlaceFurniture(CHAIR, 4, 2)))
        assertEquals(Rejection.KeepDoorPath, framed.refusal(Action.PlaceFurniture(CHAIR, 3, 5)))
    }

    @Test
    fun anUpgradeMovesFramesByTileAndBoxesWhatDoesNotFit() {
        // House 1's column 5 is house 2's door column: the frame at (5, 1) goes to the box, (1, 1) keeps its tile.
        val framed = withFrame(FrameSize.SMALL, FrameSize.SMALL)
            .act(Action.HangFrame("frame-1", 1, 1))
            .act(Action.HangFrame("frame-2", 5, 1))
        val (grown, boxed) = framed.player.furniture.grownTo(1)
        assertTrue(boxed)
        assertEquals(Placement(PHOTO_FRAME_SMALL, 1, 1), grown.framed[0].placement)
        assertNull(grown.framed[1].placement)

        val night = framed.withPlayer { it.copy(houseUpgrade1 = true) }.act(Action.Sleep)
        assertEquals(1, night.player.furniture.houseLevel)
        assertEquals(grown.framed, night.player.furniture.framed)
        assertTrue(night.lastNight!!.players.single().furnitureBoxed)

        // A frame that fits keeps its tile and boxes nothing.
        val (fits, none) = framed.act(Action.StoreFrame("frame-2")).player.furniture.grownTo(1)
        assertFalse(none)
        assertEquals(Placement(PHOTO_FRAME_SMALL, 1, 1), fits.framed[0].placement)
    }

    // Saves

    @Test
    fun albumsAndFramesSurviveASave() {
        val played = withFrame(FrameSize.LARGE).act(Action.HangFrame("frame-1", 4, 1))
            .act(shot.copy(frame = PhotoFrame.BUNTING, filter = PhotoFilter.SEASON, stickers = 2))
            .act(Action.FramePhoto("photo-2", FrameSize.SMALL))
        assertEquals(DecodeResult.Ok(played, SaveCodec.CURRENT_VERSION), SaveCodec.decode(SaveCodec.encode(played)))
    }

    @Test
    fun aVersion49SaveHasEmptyAlbumsNoFramesAndThePhotoNumbersAtTheirDefaults() {
        assertEquals(80, SaveCodec.CURRENT_VERSION)
        val played = home.act(Action.Sleep)
        val root = Json.parseToJsonElement(SaveCodec.encode(played)).jsonObject
        val state = root.getValue("state").jsonObject
        val players = JsonArray(
            state.getValue("players").jsonArray.map { p ->
                val furniture = JsonObject(
                    p.jsonObject.getValue("furniture").jsonObject - "framed" - "framing" - "nextFrame",
                )
                JsonObject(p.jsonObject - "album" - "photosTaken" + ("furniture" to furniture))
            },
        )
        val tunables = JsonObject(state.getValue("tunables").jsonObject - "photos")
        val night = state.getValue("lastNight").jsonObject
        val nightPlayers =
            JsonArray(night.getValue("players").jsonArray.map { JsonObject(it.jsonObject - "framesArrived") })
        val old = JsonObject(
            root + ("version" to JsonPrimitive(49)) + (
                "state" to JsonObject(
                    state + ("players" to players) + ("tunables" to tunables) +
                        ("lastNight" to JsonObject(night + ("players" to nightPlayers))),
                )
                ),
        )
        assertEquals(DecodeResult.Ok(played, 49), SaveCodec.decode(old.toString()))
    }
}
