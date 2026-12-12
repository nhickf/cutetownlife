package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorMatrix
import com.creativegrpcx.cutetownlife.core.data.PhotoRepository
import com.creativegrpcx.cutetownlife.core.model.Season
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.sim.Evidence
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Lead
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.Photo
import com.creativegrpcx.cutetownlife.core.sim.PhotoFilter
import com.creativegrpcx.cutetownlife.core.sim.PhotoFrame
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.maxStickers
import com.creativegrpcx.cutetownlife.core.sim.noteEvidenceRefusal
import com.creativegrpcx.cutetownlife.core.sim.photoFestivalDay
import com.creativegrpcx.cutetownlife.core.ui.PhotoPose
import com.creativegrpcx.cutetownlife.core.ui.PhotoSticker
import com.creativegrpcx.cutetownlife.core.ui.PhotoTab
import com.creativegrpcx.cutetownlife.core.ui.SAVED_TO_ALBUM
import com.creativegrpcx.cutetownlife.core.ui.clockStoppedChip
import com.creativegrpcx.cutetownlife.core.ui.title

// Photo mode (CTL-953, D-1203): the state and the pure rules behind it. The camera's offset and zoom, a drag in
// progress and the flash are Compose state (PhotoModeViews.kt), never in this state.

/** One sticker on the shot: [x] and [y] are fractions (0..1) of the shot, [scale] its size (1 = 16 art px). */
data class PhotoStickerUi(val kind: PhotoSticker, val x: Float = 0.5f, val y: Float = 0.5f, val scale: Float = 1f)

/** A choice in a tab's strip: its [value] and the [title] under it. */
data class PhotoOption<T>(val value: T, val title: String)

/**
 * The card after the shutter (D-1203): the saved photo ([photoId], its [png] for the picture) with [line], or only the
 * refusal's [line] when nothing was taken ([photoId] null).
 */
class PhotoCardUi(
    val photoId: String?,
    val png: ByteArray?,
    val line: String,
    /** CTL-961: the open scandal lead this shot proves (its id), shown as **Use as evidence**; null: no button. */
    val evidence: String? = null,
) {
    /** Whether a photo was saved: the card shows it and says "Saved to your album.". */
    val saved: Boolean get() = photoId != null

    /** The Album button always opens the album: after a refusal (Album full) it is where a photo gets deleted. */
    val albumEnabled: Boolean get() = true

    override fun equals(other: Any?): Boolean = other is PhotoCardUi && other.photoId == photoId &&
        other.line == line && other.evidence == evidence &&
        (other.png?.contentEquals(png ?: ByteArray(0)) ?: (png == null))

    override fun hashCode(): Int =
        31 * (31 * (photoId?.hashCode() ?: 0) + line.hashCode()) + (evidence?.hashCode() ?: 0)

    /** A copy of this card with [evidence] set (null once the piece is noted). */
    fun withEvidence(evidence: String?) = PhotoCardUi(photoId, png, line, evidence)
}

/**
 * Photo mode on the screen (D-1203): the panel's [tab] and its choices ([pose], [filter], [frame], [stickers] with the
 * [selected] one), [controlsHidden] after Hide, what the strips offer ([filters] for [season], [frames]: the festival's
 * only on a festival day, [festival] its name), the [chip] at the top and the [card] after the shutter.
 */
data class PhotoModeUi(
    val tab: PhotoTab = PhotoTab.POSE,
    val pose: PhotoPose = PhotoPose.STAND,
    val filter: PhotoFilter = PhotoFilter.NONE,
    val frame: PhotoFrame = PhotoFrame.NONE,
    val stickers: List<PhotoStickerUi> = emptyList(),
    val selected: Int? = null,
    val controlsHidden: Boolean = false,
    val filters: List<PhotoOption<PhotoFilter>> = emptyList(),
    val frames: List<PhotoOption<PhotoFrame>> = emptyList(),
    val season: Season = Season.DRY,
    val festival: String? = null,
    val chip: String = "",
    val stickerMax: Int = 8,
    val card: PhotoCardUi? = null,
    /** The shutter's engine call is under way: a second press waits. */
    val taking: Boolean = false,
    /** The album over photo mode (CTL-954), null while it is closed. */
    val album: AlbumUi? = null,
    /** The newest photo, small at the left of the shutter (opens the album); null while the album is empty. */
    val last: PhotoBytes? = null,
)

/** Photo mode as it opens: nothing picked, the strips for today's season and festival. */
internal fun photoModeFor(state: GameState, player: Player): PhotoModeUi {
    val season = state.date.season
    val festival = state.photoFestivalDay()
    return PhotoModeUi(
        filters = PhotoFilter.entries.map { PhotoOption(it, it.title(season)) },
        frames = PhotoFrame.entries.filter { it != PhotoFrame.FESTIVAL || festival != null }
            .map { PhotoOption(it, it.title(festival)) },
        season = season,
        festival = festival?.name,
        chip = clockStoppedChip(player.clock),
        stickerMax = state.tunables.maxStickers(player),
    )
}

/** The card for a saved photo. */
internal fun savedCard(id: String, png: ByteArray, evidence: String? = null) =
    PhotoCardUi(id, png, SAVED_TO_ALBUM, evidence)

/**
 * The open scandal lead the photo [photoId] proves for [player] and isn't noted on yet (CTL-961), or null: a reporter
 * with a SCANDAL lead for which core:sim's photoProofRefusal and noteEvidenceRefusal both pass.
 */
internal fun GameState.proofLead(player: Player, photoId: String): Lead? = player.reporter?.leads?.firstOrNull {
    openLead(it) && it.kind == LeadKind.SCANDAL &&
        noteEvidenceRefusal(player, it.id, Evidence.PHOTO, null, photoId) == null
}

/** The emote over the player's head for [pose]; STAND shows none. */
internal fun PhotoPose.emoteSprite(): String? = when (this) {
    PhotoPose.STAND -> null
    PhotoPose.WAVE -> "Emote/Wave"
    PhotoPose.LAUGH -> "Emote/Laugh"
    PhotoPose.THUMBS_UP -> "Emote/Thumbs up"
    PhotoPose.COME_HERE -> "Emote/Come here"
}

/** The sticker's sprite; the star has none (drawn). */
internal fun PhotoSticker.sprite(): String? = when (this) {
    PhotoSticker.HEART -> "Icon/Heart"
    PhotoSticker.STAR -> null
    PhotoSticker.RIBBON -> "Icon/Ribbon first"
    PhotoSticker.PAROL -> "Deco/Parol"
    PhotoSticker.THUMBS_UP -> "Emote/Thumbs up"
}

/** The frame's bunting sprite: the festival's own for the festival frame, else the plain bunting. */
internal fun photoBunting(frame: PhotoFrame, festival: String?): String? = when (frame) {
    PhotoFrame.BUNTING -> "Deco/Bunting"
    PhotoFrame.FESTIVAL -> festival?.let(::buntingOf) ?: "Deco/Bunting"
    else -> null
}

/** Whether the festival frame hangs a parol at each top corner (Christmas). */
internal fun photoParols(frame: PhotoFrame, festival: String?): Boolean =
    frame == PhotoFrame.FESTIVAL && festival == "Christmas Festival"

// ---- The shutter's metadata ----

/** Where [tile]'s feet stand, as the map pixel at its middle: what "inside the shot" tests. */
private fun TiledMap.tileMiddle(tile: Tile) = PixelPoint(
    tile.x * tileWidth + tileWidth / 2,
    tile.y * tileHeight + tileHeight / 2,
)

/**
 * Everyone in [shot]: whoever's foot tile is inside it, the player first. [playerTile] the player's tile; [folk] the
 * standing villagers and clerks as (villager id, feet); [neighbours] (player id, feet); [pet] the pet's tile at home;
 * [children] (child id, tile) at home. Deduped, in that order.
 */
internal fun peopleInShot(
    map: TiledMap,
    shot: PixelRect,
    playerId: String,
    playerTile: Tile?,
    folk: List<Pair<String, PixelPoint>>,
    neighbours: List<Pair<String, PixelPoint>>,
    pet: Tile?,
    children: List<Pair<String, Tile>>,
): List<String> {
    fun inside(tile: Tile) = map.tileMiddle(tile) in shot
    val ids = buildList {
        if (playerTile != null && inside(playerTile)) add(playerId)
        folk.filter { (id, at) -> id.isNotBlank() && inside(map.tileAt(at)) }.forEach { add(it.first) }
        neighbours.filter { (_, at) -> inside(map.tileAt(at)) }.forEach { add(it.first) }
        if (pet != null && inside(pet)) add(Photo.PET)
        children.filter { (_, tile) -> inside(tile) }.forEach { add(it.first) }
    }
    return ids.distinct()
}

/**
 * Whether the engine takes [id] as a person in [player]'s photo (as core:sim's photoRefusal): a player, a present
 * villager, the player's child or their pet. Anyone else drawn in the shot (the jeweler) is left out.
 */
internal fun GameState.isPhotoPerson(player: Player, id: String): Boolean =
    players.any { it.id == id } || Villagers.ALL.any { it.present && it.id == id } ||
        player.family.children.any { it.id == id } || (id == Photo.PET && player.pet != null)

/** The map `places` name whose rectangle holds the middle of [shot], or null. */
internal fun placeOfShot(map: TiledMap, shot: PixelRect): String? {
    val middle = PixelPoint(shot.x + shot.w / 2, shot.y + shot.h / 2)
    return map.places.entries.firstOrNull { middle in it.value }?.key
}

// ---- The camera ----

/** The zoom steps (1x, 2x, 3x). */
internal val PHOTO_ZOOMS = listOf(1, 2, 3)

/** A sticker's size range (times its 16 art px). */
internal const val STICKER_MIN_SCALE = 0.5f
internal const val STICKER_MAX_SCALE = 3f

/**
 * [focus] (map px) kept where [cameraOrigin][com.creativegrpcx.cutetownlife.core.render.cameraOrigin] wouldn't clamp it
 * further: with a view of [viewW] x [viewH] map px, the camera can't leave the [mapW] x [mapH] map; a map smaller than the
 * view stays centred.
 */
internal fun clampFocus(focus: Offset, viewW: Float, viewH: Float, mapW: Int, mapH: Int): Offset {
    fun axis(v: Float, view: Float, size: Int): Float =
        if (view >= size) size / 2f else v.coerceIn(view / 2f, size - view / 2f)
    return Offset(axis(focus.x, viewW, mapW), axis(focus.y, viewH, mapH))
}

// ---- The filter ----

private fun matrixOf(vararg v: Float) = ColorMatrix(floatArrayOf(*v))

/** [a] after [b] (apply b, then a), both 4 x 5 row-major. */
private fun after(a: ColorMatrix, b: ColorMatrix): ColorMatrix {
    val x = a.values
    val y = b.values
    val out = FloatArray(20)
    for (r in 0 until 4) {
        for (c in 0 until 5) {
            var sum = 0f
            for (k in 0 until 4) sum += x[r * 5 + k] * y[k * 5 + c]
            if (c == 4) sum += x[r * 5 + 4]
            out[r * 5 + c] = sum
        }
    }
    return ColorMatrix(out)
}

private fun saturation(s: Float): ColorMatrix {
    val lr = 0.2126f
    val lg = 0.7152f
    val lb = 0.0722f
    val i = 1 - s
    return matrixOf(
        lr * i + s, lg * i, lb * i, 0f, 0f,
        lr * i, lg * i + s, lb * i, 0f, 0f,
        lr * i, lg * i, lb * i + s, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
}

private fun tint(r: Float, g: Float, b: Float, lift: Float = 0f) = matrixOf(
    r, 0f, 0f, 0f, lift,
    0f, g, 0f, 0f, lift,
    0f, 0f, b, 0f, lift,
    0f, 0f, 0f, 1f, 0f,
)

/**
 * The colour matrix of [filter] in [season] (D-1203), or null for none: Dry warm, Rainy cool, Typhoon grey, Cool
 * soft; Old faded and sepia. The screen applies it to the world as a colour filter, live and in the shot.
 */
internal fun photoFilterMatrix(filter: PhotoFilter, season: Season): ColorMatrix? = when (filter) {
    PhotoFilter.NONE -> null

    PhotoFilter.SEASON -> when (season) {
        Season.DRY -> after(tint(1.10f, 1.02f, 0.84f), saturation(1.1f))
        Season.RAINY -> after(tint(0.88f, 0.98f, 1.12f), saturation(0.9f))
        Season.TYPHOON -> after(tint(0.95f, 0.97f, 1.0f, lift = -6f), saturation(0.3f))
        Season.COOL -> after(tint(1.0f, 1.0f, 1.04f, lift = 10f), saturation(0.82f))
    }

    PhotoFilter.OLD -> after(tint(1.0f, 0.95f, 0.82f, lift = 18f), after(SEPIA, saturation(0.6f)))
}

private val SEPIA = matrixOf(
    0.393f, 0.769f, 0.189f, 0f, 0f,
    0.349f, 0.686f, 0.168f, 0f, 0f,
    0.272f, 0.534f, 0.131f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

/** The photos' files before the app gives the screen the real ones: every write succeeds and nothing is read. */
internal object NoPhotoFiles : PhotoRepository {
    override suspend fun save(slot: Int, id: String, png: ByteArray): Boolean = true

    override suspend fun read(slot: Int, id: String): ByteArray? = null

    override suspend fun delete(slot: Int, id: String): Boolean = true
}
