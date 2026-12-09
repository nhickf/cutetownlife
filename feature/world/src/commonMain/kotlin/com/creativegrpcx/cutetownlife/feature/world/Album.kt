package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.FrameSize
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.dailyEntryOf
import com.creativegrpcx.cutetownlife.core.sim.enterPhotoRefusal
import com.creativegrpcx.cutetownlife.core.sim.framePrice
import com.creativegrpcx.cutetownlife.core.sim.frameRefusal
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.photo
import com.creativegrpcx.cutetownlife.core.sim.photoContestToday
import com.creativegrpcx.cutetownlife.core.sim.photoEntryOf
import com.creativegrpcx.cutetownlife.core.sim.photoFestivalDay
import com.creativegrpcx.cutetownlife.core.sim.sendToDailyRefusal
import com.creativegrpcx.cutetownlife.core.ui.ALREADY_ENTERED
import com.creativegrpcx.cutetownlife.core.ui.CONTEST_CANCELLED
import com.creativegrpcx.cutetownlife.core.ui.CONTEST_CLOSED_NOW
import com.creativegrpcx.cutetownlife.core.ui.DAILY_WEEKDAYS
import com.creativegrpcx.cutetownlife.core.ui.ONE_A_WEEK
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_ENTERED
import com.creativegrpcx.cutetownlife.core.ui.SENT_THIS_WEEK
import com.creativegrpcx.cutetownlife.core.ui.albumSeasonHeader
import com.creativegrpcx.cutetownlife.core.ui.dailyRule
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import com.creativegrpcx.cutetownlife.core.ui.frameChoice
import com.creativegrpcx.cutetownlife.core.ui.photoLine
import com.creativegrpcx.cutetownlife.core.ui.photoRefusalLine

// The album (CTL-954, D-1203, D-1204): the state and the pure rules behind it. The pictures are the photo files' PNG
// bytes, read through core:data's PhotoRepository and kept in [AlbumFiles]; the views decode them.

/** One photo's file as read: [png] is null when the file is gone ("Photo missing"). */
class PhotoBytes(val id: String, val png: ByteArray?) {
    override fun equals(other: Any?): Boolean = other is PhotoBytes && other.id == id && other.png === png

    override fun hashCode(): Int = id.hashCode()
}

/**
 * The PNGs loaded so far, by photo id; a null value is a file that couldn't be read. Compared by identity: every change
 * makes a new instance, so the state never compares the bytes.
 */
class AlbumFiles(val files: Map<String, ByteArray?> = emptyMap()) {
    fun has(id: String): Boolean = files.containsKey(id)

    operator fun get(id: String): ByteArray? = files[id]

    fun with(id: String, png: ByteArray?) = AlbumFiles(files + (id to png))

    fun without(id: String) = AlbumFiles(files - id)
}

/** A season's photos in the grid: the [header] ("Dry · Year 1") and the photo [photos] (ids), newest first. */
data class AlbumGroupUi(val header: String, val photos: List<String>)

/** Frame it's choice for one size: its [label] with the price, and why it is Disabled ([refusal]) or null. */
data class AlbumFrameUi(val size: FrameSize, val label: String, val refusal: String?)

/** Send to the Village Daily: [refusal] is why the button is Disabled, [rule] the lines under it. */
data class AlbumDailyUi(val refusal: String?, val rule: List<String>)

/** Enter the photo contest: [refusal] is why the button is Disabled, null when it enters. */
data class AlbumContestUi(val refusal: String?)

/** A photo open in the album: its [line], when it was [taken], and what can be done with it. */
data class AlbumPhotoUi(
    val id: String,
    val line: String,
    val taken: String,
    val frames: List<AlbumFrameUi>,
    val daily: AlbumDailyUi,
    /** Only on a festival day for today's festival photo. */
    val contest: AlbumContestUi?,
)

/** A Save or a Share the route runs (the ViewModel never touches the device): [mark] stamps the copy. */
class PhotoFileRequest(
    val kind: PhotoFileKind,
    val photoId: String,
    val png: ByteArray,
    val mark: Boolean,
    val serial: Int,
)

enum class PhotoFileKind { SAVE, SHARE }

/**
 * The album over photo mode. The view state ([openId], [framing], [deleting], [shown], [mark], [files], [request]) is
 * what the ViewModel keeps; [groups], [older] and [open] are filled from the engine ([resolved]) each time the state is
 * built.
 */
data class AlbumUi(
    val groups: List<AlbumGroupUi> = emptyList(),
    /** Photos in the album past the ones [groups] show: "Show older". */
    val older: Int = 0,
    val total: Int = 0,
    val files: AlbumFiles = AlbumFiles(),
    val openId: String? = null,
    val open: AlbumPhotoUi? = null,
    /** Frame it's size choices show in place of the photo's buttons. */
    val framing: Boolean = false,
    /** The photo the delete question asks about. */
    val deleting: String? = null,
    val shown: Int = ALBUM_PAGE,
    val mark: Boolean = true,
    val request: PhotoFileRequest? = null,
) {
    val empty: Boolean get() = total == 0

    /** [files] of the photo open, or null while its file is missing. */
    val openPng: ByteArray? get() = openId?.let { files[it] }
}

/** Photos shown at first, and each Show older more: every picture on show is a decoded image. */
internal const val ALBUM_PAGE = 15

/** The album's groups: by season and year, newest first; three a row in the view, newest first inside a group. */
internal fun albumGroups(photos: List<Photo>): List<AlbumGroupUi> = photos
    .groupBy { (it.day - 1) / GameDate.DAYS_PER_SEASON }
    .toSortedMap(compareByDescending { it })
    .map { (_, group) -> AlbumGroupUi(albumSeasonHeader(group.first().day), group.reversed().map { it.id }) }

internal fun albumGroups(state: GameState, player: Player): List<AlbumGroupUi> = albumGroups(player.album)

/** [groups] cut to the first [count] photos. */
internal fun List<AlbumGroupUi>.firstPhotos(count: Int): List<AlbumGroupUi> {
    var left = count
    return mapNotNull { group ->
        if (left <= 0) return@mapNotNull null
        val take = group.photos.take(left)
        left -= take.size
        group.copy(photos = take)
    }
}

/** The album as it opens for [player]. */
internal fun albumOf(state: GameState, player: Player, mark: Boolean, files: AlbumFiles = AlbumFiles()): AlbumUi =
    AlbumUi(files = files, mark = mark).resolved(state, player)

/** This view state with the groups and the open photo read from the engine's [state] and [player]. */
internal fun AlbumUi.resolved(state: GameState, player: Player): AlbumUi {
    val all = albumGroups(state, player)
    val visible = all.firstPhotos(shown)
    val photo = openId?.let { player.photo(it) }
    return copy(
        groups = visible,
        older = player.album.size - visible.sumOf { it.photos.size },
        total = player.album.size,
        openId = photo?.id,
        open = photo?.let { albumPhotoUi(state, player, it) },
        framing = framing && photo != null,
    )
}

/** What can be done with [photo]: its line, the frame choices, the Daily and, on its festival day, the contest. */
internal fun albumPhotoUi(state: GameState, player: Player, photo: Photo): AlbumPhotoUi {
    val frames = FrameSize.entries.map { size ->
        val refusal = state.frameRefusal(player.id, photo.id, size)
        AlbumFrameUi(
            size,
            frameChoice(size, state.framePrice(size)),
            refusal?.let { photoRefusalLine(it) ?: it.message() },
        )
    }
    return AlbumPhotoUi(
        id = photo.id,
        line = state.photoLine(player.id, photo),
        taken = "${GameDate(photo.day).dayWeekLabel} · ${photo.clock}",
        frames = frames,
        daily = AlbumDailyUi(
            dailyRefusal(state, player, photo.id),
            dailyRule(state.inflated(state.tunables.photos.readerPhotoPesos)),
        ),
        contest = contestOf(state, player, photo),
    )
}

/** Why Send to the Village Daily is Disabled for [photoId]: sent already, another sent, the weekend; else null. */
internal fun dailyRefusal(state: GameState, player: Player, photoId: String): String? {
    val sent = state.dailyEntryOf(player.id)
    return when {
        sent?.photoId == photoId -> SENT_THIS_WEEK
        sent != null -> ONE_A_WEEK
        state.sendToDailyRefusal(player.id, photoId) != null -> DAILY_WEEKDAYS
        else -> null
    }
}

/** The contest button's state for [photo]: null (no button) unless it is today's festival's photo from today. */
private fun contestOf(state: GameState, player: Player, photo: Photo): AlbumContestUi? {
    val festival = state.photoFestivalDay()
    if (!state.photoContestToday() || festival == null || photo.festival != festival.name ||
        photo.day != state.date.day
    ) {
        return null
    }
    val refusal = when {
        state.photoEntryOf(player.id)?.photoId == photo.id -> PHOTO_ENTERED
        else -> state.enterPhotoRefusal(player.id, photo.id)?.let(::contestRefusalLine)
    }
    return AlbumContestUi(refusal)
}

/** The engine's contest refusals in the button's words. */
internal fun contestRefusalLine(rejection: Rejection): String = when (rejection) {
    is Rejection.ContestClosed -> CONTEST_CLOSED_NOW
    Rejection.ContestCancelled -> CONTEST_CANCELLED
    Rejection.AlreadyEntered -> ALREADY_ENTERED
    else -> photoRefusalLine(rejection) ?: rejection.message()
}

/** The tags of the album's nodes (UI tests, screenshots). */
internal const val ALBUM_SHEET_TAG = "album:sheet"
internal const val ALBUM_EMPTY_TAG = "album:empty"
internal const val ALBUM_OLDER_TAG = "album:older"
internal const val ALBUM_OPEN_TAG = "album:open"
internal const val ALBUM_LINE_TAG = "album:line"
internal const val ALBUM_MARK_TAG = "album:mark"
internal const val ALBUM_SAVE_TAG = "album:save"
internal const val ALBUM_SHARE_TAG = "album:share"
internal const val ALBUM_FRAME_TAG = "album:frame"
internal const val ALBUM_DAILY_TAG = "album:daily"
internal const val ALBUM_CONTEST_TAG = "album:contest"
internal const val ALBUM_DELETE_TAG = "album:delete"
internal const val ALBUM_THUMB_TAG = "photo:thumb"

internal fun albumCellTag(id: String) = "album:cell:$id"

internal fun albumFrameTag(size: FrameSize) = "album:frame:${size.name}"
