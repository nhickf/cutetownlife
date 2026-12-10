package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Festival
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.MIKA
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.PhotoFilter
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.sim.PhotoProblem
import com.creativegrpcx.cutetownlife.core.sim.Rejection

// The photo words (CTL-952, D-1203, D-1204): photo mode, the album, framing, the photo contest, the Village Daily's
// reader photo and saving to the phone. Every line ≤ PHOTO_MAX_LINE characters (PhotoTextsTest scans them all).

/** The longest line any photo text may be. */
const val PHOTO_MAX_LINE: Int = 70

// ---- Photo mode (D-1203) ----

/** The Camera tile's and the app's name. */
const val CAMERA_APP: String = "Camera"

/** The chip at the top of photo mode, offline: "Clock stopped · 09:40". */
fun clockStoppedChip(clock: Clock): String = "Clock stopped · $clock"

/** Photo mode's panel tabs (D-1203), in order; the album is the last. */
enum class PhotoTab { POSE, FILTER, FRAME, STICKERS, ALBUM }

/** A tab's name: "Pose". */
fun PhotoTab.title(): String = when (this) {
    PhotoTab.POSE -> "Pose"
    PhotoTab.FILTER -> "Filter"
    PhotoTab.FRAME -> "Frame"
    PhotoTab.STICKERS -> "Stickers"
    PhotoTab.ALBUM -> ALBUM_TAB
}

/** The album tab's and button's name (CTL-954). */
const val ALBUM_TAB: String = "Album"

/** The poses (D-1203: the D-1004 emotes over your character). */
enum class PhotoPose { STAND, WAVE, LAUGH, THUMBS_UP, COME_HERE }

/** A pose's name: "Thumbs up". */
fun PhotoPose.title(): String = when (this) {
    PhotoPose.STAND -> "Stand"
    PhotoPose.WAVE -> "Wave"
    PhotoPose.LAUGH -> "Laugh"
    PhotoPose.THUMBS_UP -> "Thumbs up"
    PhotoPose.COME_HERE -> "Come here"
}

/** The stickers (D-1203). */
enum class PhotoSticker { HEART, STAR, RIBBON, PAROL, THUMBS_UP }

/** A sticker's name: "Parol". */
fun PhotoSticker.title(): String = when (this) {
    PhotoSticker.HEART -> "Heart"
    PhotoSticker.STAR -> "Star"
    PhotoSticker.RIBBON -> "Ribbon"
    PhotoSticker.PAROL -> "Parol"
    PhotoSticker.THUMBS_UP -> "Thumbs up"
}

/** The stickers tab's note when it holds [max] already: "At most 8 stickers a photo." */
fun stickerLimitLine(max: Int): String = "At most $max stickers a photo."

/** The button that hides the controls, and the line that says how to bring them back. */
const val HIDE_CONTROLS: String = "Hide"
const val TAP_TO_SHOW: String = "Tap anywhere to show the controls."

/** The season's own filter (D-1203: only the current season's shows): "Dry sun". */
fun seasonFilterName(season: Season): String = when (season) {
    Season.DRY -> "Dry sun"
    Season.RAINY -> "Rainy"
    Season.TYPHOON -> "Typhoon"
    Season.COOL -> "Cool"
}

/** A filter's name in [season]: "None", "Dry sun", "Old". */
fun PhotoFilter.title(season: Season): String = when (this) {
    PhotoFilter.NONE -> "None"
    PhotoFilter.SEASON -> seasonFilterName(season)
    PhotoFilter.OLD -> "Old"
}

/** The festival's short name, as photo words use it: "Fiesta" for the Village Fiesta. */
fun festivalShortName(festival: Festival): String = FESTIVAL_SHORT[festival.name] ?: festival.name

/** A short name for each of Calendar.festivals; PhotoTextsTest holds every festival to one. */
private val FESTIVAL_SHORT = mapOf(
    "Summer Fruit Fair" to "Fruit fair",
    "Village Fiesta" to "Fiesta",
    "Planting Festival" to "Planting",
    "Rainy Day Bazaar" to "Bazaar",
    "Rice Harvest Thanksgiving" to "Thanksgiving",
    "Neighbors' Day" to "Neighbors' Day",
    "Harvest Fair" to "Harvest fair",
    "Christmas Festival" to "Christmas",
)

/** The festival's own frame (D-1204): "Fiesta frame", "Christmas frame". */
fun festivalFrameName(festival: Festival): String = "${festivalShortName(festival)} frame"

/**
 * A frame's name: "None", "Plain", "Bunting", or today's [festival]'s frame. A festival frame with no festival given
 * (an old photo's festival unknown) reads "Festival frame".
 */
fun PhotoFrame.title(festival: Festival?): String = when (this) {
    PhotoFrame.NONE -> "None"
    PhotoFrame.PLAIN -> "Plain"
    PhotoFrame.BUNTING -> "Bunting"
    PhotoFrame.FESTIVAL -> festival?.let(::festivalFrameName) ?: "Festival frame"
}

/** The shutter card's buttons and lines (D-1203). */
const val SAVED_TO_ALBUM: String = "Saved to your album."
const val ALBUM_FULL: String = "Album full: delete a photo first."
const val TAKE_ANOTHER: String = "Take another"
const val SAVE_TO_PHONE: String = "Save to phone"
const val SHARE_PHOTO: String = "Share"

/** A file that couldn't be written: the photo is taken back out of the album (CTL-953). */
const val PHOTO_NOT_SAVED: String = "The photo couldn't be saved. Try again."

// ---- The album (D-1203) ----

/** An album's season header: "Dry · Year 1". */
fun albumSeasonHeader(date: GameDate): String = "${date.season.label} · Year ${date.year}"

/** An album's season header for a photo taken on [day]. */
fun albumSeasonHeader(day: Int): String = albumSeasonHeader(GameDate(day))

/** The words for where a photo was taken, from the map's `places` name: "At the farm". */
private val PLACE_PHRASES = mapOf(
    "Your farm" to "At the farm",
    "Your house" to "At home",
    "Plaza" to "At the plaza",
    "Market" to "At the market",
    "Village Hall" to "At the Village Hall",
    "Cooperative" to "At the cooperative",
    "Eatery" to "At the eatery",
    "Library" to "At the library",
    "School" to "At the school",
    "Playground" to "At the playground",
    "River" to "By the river",
    "Bridge" to "On the bridge",
    "Fishing dock" to "At the fishing dock",
    "Forest" to "In the forest",
    "Hardware Store" to "At the Hardware Store",
)

/** Where a photo was taken when no place holds it, by map id. */
private val MAP_PHRASES = mapOf(
    "village-v1" to "In the village",
    "quarry" to "At the quarry",
    "house-1" to "At home",
    "house-2" to "At home",
    "house-3" to "At home",
    "market" to "At the market",
    "eatery" to "At the eatery",
    "cooperative" to "At the cooperative",
    "hardware-store" to "At the Hardware Store",
    "village-hall" to "At the Village Hall",
)

/**
 * Where a photo was taken: its [place] by name ("At the farm", "At Nita's house", "At the Library"), else its [map]'s
 * ("At the quarry"), else "In the village".
 */
fun photoPlacePhrase(place: String?, map: String): String = when {
    place != null -> PLACE_PHRASES[place] ?: if ("'" in place) "At $place" else "At the ${place.lowercase()}"
    else -> MAP_PHRASES[map] ?: MAP_PHRASES.getValue("village-v1")
}

/** The most names a people line spells out before "and N more". */
private const val NAMED_PEOPLE = 3

/** Who was in the shot besides you: "Just you", "With Mara", "With Mara and Jun", "With Mara, Jun, Nita and 2 more". */
fun photoPeopleLine(names: List<String>): String = peopleLine(names, NAMED_PEOPLE).replaceFirstChar { it.uppercase() }

private fun peopleLine(names: List<String>, named: Int): String {
    if (names.isEmpty()) return "just you"
    if (named <= 0) return if (names.size == 1) "with 1 other" else "with ${names.size} others"
    val shown = names.take(named)
    val more = names.size - shown.size
    val list = when {
        more > 0 -> shown.joinToString(", ") + " and $more more"
        shown.size == 1 -> shown.single()
        else -> shown.dropLast(1).joinToString(", ") + " and " + shown.last()
    }
    return "with $list"
}

/**
 * A photo's line in the album (D-1203): "At the farm · with Mara, Jun and Nita", "At the plaza · just you". Long names
 * spell out fewer people ("and 3 more"), so the line stays within [PHOTO_MAX_LINE].
 */
fun photoLine(placePhrase: String, names: List<String>): String {
    for (named in NAMED_PEOPLE downTo 0) {
        val line = "$placePhrase · ${peopleLine(names, named)}"
        if (line.length <= PHOTO_MAX_LINE) return line
    }
    return "$placePhrase · ${peopleLine(names, 0)}"
}

/**
 * The names of who was in [photo]'s shot besides [viewerId], in the shot's order: players, villagers, the viewer's
 * children by name, the pet by its name. Someone the world no longer has is left out.
 */
fun GameState.photoPeopleNames(viewerId: String, photo: Photo): List<String> {
    val viewer = players.firstOrNull { it.id == viewerId }
    return photo.people.filter { it != viewerId }.mapNotNull { id ->
        when {
            id == Photo.PET -> viewer?.pet?.name

            else ->
                players.firstOrNull { it.id == id }?.name
                    ?: Villagers.ALL.firstOrNull { it.id == id }?.name
                    ?: viewer?.family?.children?.firstOrNull { it.id == id }?.name
        }
    }
}

/** [photo]'s album line as [viewerId] sees it. */
fun GameState.photoLine(viewerId: String, photo: Photo): String =
    photoLine(photoPlacePhrase(photo.place, photo.map), photoPeopleNames(viewerId, photo))

/** The Mark chips (D-1203): a small "Cute Town Life" in the corner of saved and shared copies. */
const val PHOTO_MARK: String = "Mark"
const val MARK_ON: String = "On"
const val MARK_OFF: String = "Off"
const val MARK_TEXT: String = "Cute Town Life"
const val MARK_NOTE: String = "A small \"Cute Town Life\" in the corner of saved and shared copies."

/** Deleting a photo (a long press, D-1203). */
const val DELETE_PHOTO_QUESTION: String = "Delete this photo?"
const val DELETE_PHOTO_NOTE: String = "It leaves your album for good."
const val DELETE_PHOTO: String = "Delete"
const val KEEP_PHOTO: String = "Keep"

/** A photo whose file is gone (the album's blank card). */
const val PHOTO_MISSING: String = "Photo missing"

/** The album's button for the next page of older photos; the count follows ("Show older · 12"). */
const val SHOW_OLDER: String = "Show older"

/** The empty album. */
const val ALBUM_EMPTY: String = "No photos yet. Open the camera to take one."

// ---- Framing (D-1204) ----

/** The album's button. */
const val FRAME_IT: String = "Frame it"

/** A frame size's name: "Small". */
fun FrameSize.title(): String = when (this) {
    FrameSize.SMALL -> "Small"
    FrameSize.LARGE -> "Large"
}

/** A size's choice with its price after inflation: "Small · ₱150". */
fun frameChoice(size: FrameSize, price: Long): String = "${size.title()} · ${pesos(price)}"

const val FRAMED_OVERNIGHT: String = "Framed overnight by the Hardware Store."

/** The morning card's line the day a frame arrives. */
const val FRAME_ARRIVED: String = "Your framed photo is in your furniture box."

/** Decorate's note for a frame in hand (D-1204). */
const val WALLS_ONLY: String = "Framed photos hang on walls only."
const val WALL_SPOT: String = "The green square shows where it goes."

// ---- The photo contest (D-1204) ----

const val PHOTO_CONTEST_TITLE: String = "Photo contest"

/** The contest's rule (D-1204), as lines; [closes] is the vote's hour. */
fun photoContestRule(closes: Clock): List<String> = listOf(
    "Enter one photo taken today at the festival.",
    "The villagers vote at $closes: the festival in the shot, people in it,",
    "a frame or filter that fits.",
    "Free, one photo a player. It stays in your album.",
)

/** No festival photo to pick today. */
const val NO_FESTIVAL_PHOTO: String = "No photo from today's festival yet. Open the camera."

/** After entering (CTL-955: the score stays hidden). */
const val PHOTO_ENTERED: String = "Your photo is entered."

/** The contest's button. */
const val ENTER_PHOTO: String = "Enter"

/** The album's contest button (CTL-954). */
const val ENTER_PHOTO_CONTEST: String = "Enter the photo contest"

/** The album's contest button, Disabled, for the refusals photoRefusalLine has no words for. */
const val CONTEST_CLOSED_NOW: String = "The contest is closed"
const val ALREADY_ENTERED: String = "Already entered"
const val CONTEST_CANCELLED: String = "Cancelled today"

/**
 * An entry's details (D-1204): "10:20 at the plaza · 4 people · Bunting frame". The pet is no person; no frame leaves
 * the frame out; [festival] names a festival frame.
 */
fun photoEntryDetails(photo: Photo, festival: Festival?): String {
    val people = photo.people.count { it != Photo.PET }
    val where = photoPlacePhrase(photo.place, photo.map).replaceFirstChar { it.lowercase() }
    val parts = buildList {
        add("${photo.clock} $where")
        add(if (people == 1) "1 person" else "$people people")
        if (photo.frame != PhotoFrame.NONE) {
            val name = photo.frame.title(festival)
            add(if (name.endsWith(" frame")) name else "$name frame")
        }
    }
    return parts.joinToString(" · ")
}

/** The results card's line for your photo: "Your photo placed 2nd · ₱250", or that it didn't place. */
fun photoPlaceLine(place: Int, prize: Long): String = when {
    place <= 0 -> "Your photo didn't place this time."
    prize > 0 -> "Your photo placed ${ordinalOf(place.toLong())} · ${pesos(prize)}"
    else -> "Your photo placed ${ordinalOf(place.toLong())}."
}

/** The results card's headline: "Mika's photo won the photo contest.", "Your photo won the photo contest!". */
fun photoWinnerLine(name: String, yours: Boolean): String =
    if (yours) "Your photo won the photo contest!" else "$name's photo won the photo contest."

/** The Village Hall's line under the winning photo (D-1204): "Winning photo, Fiesta · by Juan". */
fun hallPhotoLine(festival: Festival?, festivalName: String, byName: String): String =
    "Winning photo, ${festival?.let(::festivalShortName) ?: festivalName} · by $byName"

/** The hall line for the [GameState.hallPhoto] hanging now, "by you" when [viewerId]'s; null while none hangs. */
fun GameState.hallPhotoLine(viewerId: String): String? {
    val hall = hallPhoto ?: return null
    val by = when (hall.playerId) {
        viewerId -> "you"
        MIKA -> Villagers.ALL.first { it.id == MIKA }.name
        else -> players.firstOrNull { it.id == hall.playerId }?.name ?: "a neighbour"
    }
    return hallPhotoLine(festivalNamed(hall.festival), hall.festival, by)
}

// ---- The Village Daily (D-1204) ----

const val SEND_TO_DAILY: String = "Send to the Village Daily"

/** The rule under the button (D-1204), as lines; [pesos] is the reader photo's pay after inflation. */
fun dailyRule(pesos: Long): List<String> = listOf(
    "The editor picks one reader photo for each Saturday's front page:",
    "${pesos(pesos)} and your name under it. One photo a week.",
)

/** Send to the Daily, disabled (CTL-954). */
const val SENT_THIS_WEEK: String = "Sent this week"
const val ONE_A_WEEK: String = "One a week"
const val DAILY_WEEKDAYS: String = "Monday to Friday"

/** After sending. */
const val SENT_TO_DAILY: String = "Sent. The editor picks on Friday night."

/** The Saturday paper's heading. */
const val READER_PHOTO: String = "Reader's photo"

/**
 * What the photo shows, for the credit: the festival's short name at a festival, "Harvest" at the farm, else "A day".
 */
private fun photoSubject(photo: Photo): String {
    val festival = photo.festival
    return when {
        festival != null -> festivalNamed(festival)?.let(::festivalShortName) ?: festival
        photo.place == "Your farm" -> "Harvest"
        else -> "A day"
    }
}

/**
 * The reader photo's credit (D-1204): "Harvest at the farm, by Juan. ₱200 paid." ("by you" for your own). Long names
 * drop the place, so the line stays within [PHOTO_MAX_LINE].
 */
fun readerPhotoCredit(photo: Photo, byName: String, pesos: Long): String {
    val where = photoPlacePhrase(photo.place, photo.map).replaceFirstChar { it.lowercase() }
    val full = "${photoSubject(photo)} $where, by $byName. ${pesos(pesos)} paid."
    return if (full.length <= PHOTO_MAX_LINE) full else "${photoSubject(photo)}, by $byName. ${pesos(pesos)} paid."
}

/** The morning card's line when the Saturday paper prints your photo (CTL-955). */
const val READER_PHOTO_YOURS: String = "Your photo is on the Village Daily's front page."

/** The READER_PHOTO_PICKED notice (args: the photo id, the pesos). */
internal fun readerPhotoPicked(args: List<String>): String {
    val pesos = args.getOrNull(1)?.toLongOrNull() ?: 0L
    return "The Village Daily printed your photo today. ${pesos(pesos)} paid."
}

/**
 * The PHOTO_CONTEST_RESULTS notice (args as CONTEST_RESULTS: the contest's name, the winner's name, the winner's score,
 * your place (0: didn't enter), your score, your prize): "Photo contest: Mika's photo won with 72." and, when you
 * entered, "Yours placed 2nd with 60 and won ₱250."
 */
internal fun photoContestResults(args: List<String>): String {
    fun number(i: Int) = args.getOrNull(i)?.toLongOrNull() ?: 0L
    val head = "${args.getOrNull(
        0,
    ) ?: PHOTO_CONTEST_TITLE}: ${args.getOrNull(1).orEmpty()}'s photo won with ${number(2)}."
    val place = number(3)
    if (place <= 0) return head
    val prize = number(5)
    val won = if (prize > 0) " and won ${pesos(prize)}" else ""
    return "$head Yours placed ${ordinalOf(place)} with ${number(4)}$won."
}

// ---- Saving and sharing (D-1203) ----

const val SAVE_PHOTO: String = "Save"
const val SAVED_TO_PHONE: String = "Saved to your phone's photos."

/** iOS, after the Photos permission was declined. */
const val PHOTOS_DECLINED: String = "Allow Cute Town Life in Settings, Photos."

/** iOS's purpose string, for Info.plist's NSPhotoLibraryAddUsageDescription (CTL-954 writes it there). */
const val PHOTO_LIBRARY_PURPOSE: String = "So the photos you take in the game can be kept in your phone's library"

/** Desktop: no share sheet. */
const val SAVED_TO_FILE: String = "Saved."

// ---- Refusals ----

/** The engine's photo refusals in words ("Album full: delete a photo first."), or null for one that isn't a photo's. */
fun photoRefusalLine(rejection: Rejection): String? = when (rejection) {
    Rejection.AlbumFull -> ALBUM_FULL

    is Rejection.InvalidPhoto -> when (rejection.problem) {
        PhotoProblem.MAP -> "This photo has no place."
        PhotoProblem.STICKERS -> "Too many stickers."
        PhotoProblem.FESTIVAL_FRAME -> "The festival frame is for festival days."
        PhotoProblem.PERSON -> "Someone in the shot can't be tagged."
    }

    is Rejection.NoSuchPhoto -> "That photo isn't in your album."

    is Rejection.PhotoInUse -> "In use: framed, entered or at the Daily."

    is Rejection.NotTodaysFestival -> "Only photos from today's festival."

    Rejection.DailyClosed -> "The Daily takes photos Monday to Friday."

    is Rejection.FramedAlready -> "Already framed ${rejection.size.title().lowercase()}"

    is Rejection.NoSuchFrame -> "That frame hasn't come yet."

    Rejection.WallOnly -> WALLS_ONLY

    is Rejection.NotEnoughCash -> "Not enough cash"

    else -> null
}

/** "1st", "2nd", "3rd", "11th". */
internal fun ordinalOf(n: Long): String = n.toString() + when {
    n % 100 in 11..13 -> "th"
    n % 10 == 1L -> "st"
    n % 10 == 2L -> "nd"
    n % 10 == 3L -> "rd"
    else -> "th"
}
