package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Festival
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.model.Villagers
import kotlinx.serialization.Serializable

/**
 * Photo mode's numbers (CTL-950, D-1203, D-1204): the album's size, the stickers a photo may carry and the framing
 * prices before inflation. Nested in [Tunables.photos].
 */
@Serializable
data class PhotoTunables(
    /** The most photos a player's album holds ([Rejection.AlbumFull] past it). */
    val albumMax: Int = 500,
    /** The most stickers on one photo. */
    val maxStickers: Int = 8,
    /** A small frame (1 x 1 on the wall), before inflation. */
    val frameSmallPesos: Long = 150,
    /** A large frame (2 x 1 on the wall), before inflation. */
    val frameLargePesos: Long = 400,
    /** The photo contest's prizes for places 1..3 before the Fiesta's multiplier (CTL-951), out of the Village Fund. */
    val contestPrizes: List<Long> = listOf(500, 250, 100),
    /** The photo contest's prizes at the Village Fiesta, a percent of [contestPrizes] (as the main contest's). */
    val fiestaPrizePercent: Int = 200,
    /** The reputation places 1..3 of the photo contest gain. */
    val contestReputation: List<Int> = listOf(3, 2, 1),
    /** A photo's score for showing a festival ([Photo.festival]). */
    val festivalPoints: Int = 30,
    /** A photo's score a person in the shot (the pet isn't one), up to [maxPeople]. */
    val personPoints: Int = 6,
    /** The most people a photo's score counts. */
    val maxPeople: Int = 5,
    /** A photo's score by its frame. */
    val framePoints: Map<PhotoFrame, Int> = mapOf(
        PhotoFrame.FESTIVAL to 20,
        PhotoFrame.BUNTING to 14,
        PhotoFrame.PLAIN to 6,
    ),
    /** A photo's score by its filter. */
    val filterPoints: Map<PhotoFilter, Int> = mapOf(PhotoFilter.SEASON to 6, PhotoFilter.OLD to 4),
    /** The top of a photo's score roll (0..rollMax). */
    val rollMax: Int = 10,
    /** Mika's photo contest score, from [mikaScoreMin] to [mikaScoreMax]. */
    val mikaScoreMin: Int = 40,
    val mikaScoreMax: Int = 80,
    /** What the Village Daily pays for the reader's photo it picks, before inflation (a faucet). */
    val readerPhotoPesos: Long = 200,
    /** Added to each entry's score as its weight in the Daily's pick. */
    val readerWeightBonus: Int = 10,
    /** Tech XP for each of the first [photoXpPerDay] photos a day (CTL-1023), plain. */
    val photoXp: Long = 2,
    /** How many photos a day give [photoXp]. */
    val photoXpPerDay: Int = 5,
    /** Tech XP when the Village Daily picks your reader photo, plain. */
    val readerPhotoXp: Long = 30,
    /** Tech XP for places 1..3 of the photo contest, plain. */
    val contestXp: List<Long> = listOf(30, 20, 10),
    /** Tech [techPhotoXpLevel] (CTL-1034): photo XP for the first [techPhotoXpPerDay] photos a day. */
    val techPhotoXpLevel: Int = 2,
    val techPhotoXpPerDay: Int = 8,
    /** Tech [techStickerLevel] (CTL-1034): [techStickerBonus] more stickers a photo. */
    val techStickerLevel: Int = 3,
    val techStickerBonus: Int = 2,
    /** Tech [techReaderPhotoLevel] (CTL-1034): the Daily's reader photo pays you × [techReaderPhotoPercent], half up. */
    val techReaderPhotoLevel: Int = 4,
    val techReaderPhotoPercent: Int = 150,
    /** Tech [techContestLevel] (CTL-1034): your photo contest entries score [techContestBonus] more. */
    val techContestLevel: Int = 6,
    val techContestBonus: Int = 5,
) {
    /** The framing price of [size] before inflation. */
    fun framePesos(size: FrameSize): Long = when (size) {
        FrameSize.SMALL -> frameSmallPesos
        FrameSize.LARGE -> frameLargePesos
    }
}

/** The border a photo was taken with (D-1203); [FESTIVAL] only on a festival day ([GameState.photoFestivalDay]). */
@Serializable
enum class PhotoFrame { NONE, PLAIN, BUNTING, FESTIVAL }

/** The filter a photo was taken with (D-1203). */
@Serializable
enum class PhotoFilter { NONE, SEASON, OLD }

/** A framed photo's size (D-1204): the furniture piece it becomes. */
@Serializable
enum class FrameSize(val kind: FurnitureKind) {
    SMALL(FurnitureKind.PHOTO_FRAME_SMALL),
    LARGE(FurnitureKind.PHOTO_FRAME_LARGE),
}

/**
 * A photo's metadata (CTL-950): the engine never holds pixels (they are a PNG per [id] in the save slot). Taken on
 * [day] ([com.creativegrpcx.cutetownlife.core.model.GameDate.day]) at [clock] on [map], in [place] (a map `places`
 * name, or null), at [festival] (its name, when taken on a festival day from the carts' opening on the village map),
 * with [people] in the shot (players, villagers, the player's children, the pet as [PET]), a [frame], a [filter] and
 * [stickers].
 */
@Serializable
data class Photo(
    val id: String,
    val day: Int,
    val clock: Clock,
    val map: String,
    val place: String? = null,
    val festival: String? = null,
    val people: List<String> = emptyList(),
    val frame: PhotoFrame = PhotoFrame.NONE,
    val filter: PhotoFilter = PhotoFilter.NONE,
    val stickers: Int = 0,
) {
    companion object {
        /** The id that stands for the player's pet in [people]. */
        const val PET = "pet"
    }
}

/**
 * A frame made for [photoId] (CTL-950, D-1204): [frameId] ("frame-N"), its [size], and its [placement] on the back
 * wall, or null while it is in the furniture box.
 */
@Serializable
data class FramedPhoto(val frameId: String, val size: FrameSize, val photoId: String, val placement: Placement? = null)

/** Why [Rejection.InvalidPhoto] refused a photo. */
@Serializable
enum class PhotoProblem {
    /** No map id. */
    MAP,

    /** Fewer than 0 or more than [PhotoTunables.maxStickers] stickers. */
    STICKERS,

    /** The festival frame on a day without a festival. */
    FESTIVAL_FRAME,

    /** Someone in the shot who isn't a player, a villager, a child of the player or the player's pet, or twice. */
    PERSON,
}

/** The village map's id: a photo taken there on a festival afternoon is a festival photo (CTL-950). */
const val VILLAGE_MAP = "village-v1"

/** Today's festival for photos (the festival frame, a festival photo): the calendar's, while economy events are on. */
fun GameState.photoFestivalDay(): Festival? =
    if (tunables.economyEvents == EventFrequency.OFF) null else Calendar.festivalOn(date)

/** The festival a photo on [map] at [clock] shows: today's, on the village map from the carts' opening; else null. */
fun GameState.photoFestival(map: String, clock: Clock): String? =
    photoFestivalDay()?.takeIf { map == VILLAGE_MAP && clock >= tunables.festivalFood.opens }?.name

/** The framing price of [size] today, after inflation. */
fun GameState.framePrice(size: FrameSize): Long = inflated(tunables.photos.framePesos(size))

/** The photo [photoId] in [Player]'s album, or null. */
fun Player.photo(photoId: String): Photo? = album.firstOrNull { it.id == photoId }

/** True while [photoId] can't be deleted: framed (or on order). */
fun Player.photoInUse(photoId: String): Boolean = (furniture.framed + furniture.framing).any { it.photoId == photoId }

/**
 * Why [actor] can't take a photo with these fields, or null: [Rejection.AlbumFull], then [Rejection.InvalidPhoto]
 * ([PhotoProblem]'s order).
 */
fun GameState.photoRefusal(
    actor: String,
    map: String,
    people: List<String>,
    frame: PhotoFrame,
    stickers: Int,
): Rejection? {
    val player = player(actor)
    val valid = buildSet {
        players.forEach { add(it.id) }
        Villagers.ALL.filter { it.present }.forEach { add(it.id) }
        player.family.children.forEach { add(it.id) }
        if (player.pet != null) add(Photo.PET)
    }
    return when {
        player.album.size >= tunables.photos.albumMax -> Rejection.AlbumFull

        map.isBlank() -> Rejection.InvalidPhoto(PhotoProblem.MAP)

        stickers !in 0..tunables.maxStickers(player) -> Rejection.InvalidPhoto(PhotoProblem.STICKERS)

        frame == PhotoFrame.FESTIVAL && photoFestivalDay() == null -> Rejection.InvalidPhoto(
            PhotoProblem.FESTIVAL_FRAME,
        )

        people.any { it !in valid } || people.toSet().size != people.size -> Rejection.InvalidPhoto(PhotoProblem.PERSON)

        else -> null
    }
}

/**
 * [Action.TakePhoto]: into the album as "photo-N"; no clock or stamina (photo mode stops the clock offline). The first
 * [PhotoTunables.photoXpPerDay] a day ([photoXpPerDay]: more from Tech 2, CTL-1034) give [PhotoTunables.photoXp] Tech XP each, plain (CTL-1023).
 */
internal fun GameState.takePhoto(actor: String, action: Action.TakePhoto): Outcome {
    photoRefusal(actor, action.map, action.people, action.frame, action.stickers)?.let { return reject(it) }
    val player = player(actor)
    val photo = Photo(
        id = "photo-${player.photosTaken + 1}",
        day = date.day,
        clock = player.clock,
        map = action.map,
        place = action.place,
        festival = photoFestival(action.map, player.clock),
        people = action.people,
        frame = action.frame,
        filter = action.filter,
        stickers = action.stickers,
    )
    val t = tunables.photos
    return Outcome(
        updatePlayer(actor) { p ->
            val taken = p.copy(album = p.album + photo, photosTaken = p.photosTaken + 1)
            if (p.photoXpToday < tunables.photoXpPerDay(p)) {
                taken.copy(photoXpToday = p.photoXpToday + 1).gainPlainXp(Skill.TECH, t.photoXp)
            } else {
                taken
            }
        },
        photoId = photo.id,
    )
}

/** [Action.DeletePhoto]: out of the album, unless it is in use ([GameState.photoInUse], [Rejection.PhotoInUse]). No clock. */
internal fun GameState.deletePhoto(actor: String, photoId: String): Outcome {
    val player = player(actor)
    return when {
        player.photo(photoId) == null -> reject(Rejection.NoSuchPhoto(photoId))
        photoInUse(actor, photoId) -> reject(Rejection.PhotoInUse(photoId))
        else -> Outcome(updatePlayer(actor) { p -> p.copy(album = p.album.filter { it.id != photoId }) })
    }
}

/** Why [actor] can't frame [photoId] at [size], or null: [Rejection.NoSuchPhoto], [Rejection.FramedAlready], [Rejection.NotEnoughCash]. */
fun GameState.frameRefusal(actor: String, photoId: String, size: FrameSize): Rejection? {
    val player = player(actor)
    val price = framePrice(size)
    val furniture = player.furniture
    return when {
        player.photo(photoId) == null -> Rejection.NoSuchPhoto(photoId)

        (furniture.framed + furniture.framing).any { it.photoId == photoId && it.size == size } ->
            Rejection.FramedAlready(photoId, size)

        player.cash < price -> Rejection.NotEnoughCash(needed = price, available = player.cash)

        else -> null
    }
}

/**
 * [Action.FramePhoto]: ordered from the album at [framePrice] ([MoneyFlow.FURNITURE]); the frame comes into the
 * furniture box the next morning ([framesArrived]). No clock, no place.
 */
internal fun GameState.framePhoto(actor: String, photoId: String, size: FrameSize): Outcome {
    frameRefusal(actor, photoId, size)?.let { return reject(it) }
    val price = framePrice(size)
    val furniture = player(actor).furniture
    return Outcome(
        updatePlayer(actor) {
            val frame = FramedPhoto("frame-${furniture.nextFrame}", size, photoId)
            it.copy(
                cash = it.cash - price,
                furniture = furniture.copy(
                    framing = furniture.framing + frame,
                    nextFrame = furniture.nextFrame + 1,
                ),
            ).flow(MoneyFlow.FURNITURE, -price)
        },
    )
}

/**
 * [Action.HangFrame]: an arrived frame from the box (or already hung) onto the back wall at ([tileX], [tileY]) if
 * [placementRefusal] allows. No clock.
 */
internal fun GameState.hangFrame(actor: String, frameId: String, tileX: Int, tileY: Int): Outcome {
    val furniture = player(actor).furniture
    val frame = furniture.framed.firstOrNull { it.frameId == frameId } ?: return reject(Rejection.NoSuchFrame(frameId))
    val spot = Placement(frame.size.kind, tileX, tileY)
    val others = furniture.framed.filter { it.frameId != frameId }.mapNotNull { it.placement }
    placementRefusal(furniture.room, furniture.placed, spot, hung = others)?.let { return reject(it) }
    return Outcome(
        updatePlayer(actor) {
            it.copy(furniture = furniture.withFrame(frameId) { f -> f.copy(placement = spot) })
        },
    )
}

/** [Action.StoreFrame]: a hung frame back to the box (an unhung one stays there). No clock. */
internal fun GameState.storeFrame(actor: String, frameId: String): Outcome {
    val furniture = player(actor).furniture
    if (furniture.framed.none { it.frameId == frameId }) return reject(Rejection.NoSuchFrame(frameId))
    return Outcome(
        updatePlayer(actor) {
            it.copy(furniture = furniture.withFrame(frameId) { f -> f.copy(placement = null) })
        },
    )
}

private fun Furnishings.withFrame(frameId: String, change: (FramedPhoto) -> FramedPhoto): Furnishings =
    copy(framed = framed.map { if (it.frameId == frameId) change(it) else it })

/** The night after framing (OVERNIGHT_JOBS): the frames ordered come into the box; the second value is their ids. */
internal fun Player.framesArrived(): Pair<Player, List<String>> {
    if (furniture.framing.isEmpty()) return this to emptyList()
    val arrived = furniture.framing
    return copy(furniture = furniture.copy(framed = furniture.framed + arrived, framing = emptyList())) to
        arrived.map { it.frameId }
}
