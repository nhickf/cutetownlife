package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Festival
import com.creativegrpcx.cutetownlife.core.sim.ContestResult
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.enterPhotoRefusal
import com.creativegrpcx.cutetownlife.core.sim.photoEntryOf
import com.creativegrpcx.cutetownlife.core.sim.photoFestivalDay
import com.creativegrpcx.cutetownlife.core.ui.NO_FESTIVAL_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_CONTEST_TITLE
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_ENTERED
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.photoContestRule
import com.creativegrpcx.cutetownlife.core.ui.photoEntryDetails
import com.creativegrpcx.cutetownlife.core.ui.photoPlaceLine
import com.creativegrpcx.cutetownlife.core.ui.photoWinnerLine

// The photo contest at the festival's table and its results (CTL-955, D-1204): the contest sheet's second tab and the
// results card after the main contest's. The engine's photoScore is never shown, only "Your photo is entered".

/** The first tab's name on the contest sheet while the photo contest runs too (the sheet's title stays the contest's). */
internal const val CONTEST_TAB = "Contest"

/** The night summary's line for the photo contest's prize (the main contest's stays "Contest prize"). */
internal const val PHOTO_PRIZE_LINE = "Photo contest prize"

/** One of today's festival photos on the tab: its [id], its [details] line and whether [selected]. */
data class PhotoContestRowUi(val id: String, val details: String, val selected: Boolean)

/**
 * The contest sheet's **Photo contest** tab: the [rule] lines, the [prizes] line, today's festival photos as [rows]
 * (newest first, the first preselected; only the entered one once [entered]), [status] (why nothing can be entered now)
 * and whether **Enter** works ([canEnter]). [files] holds the thumbnails' PNGs.
 */
data class PhotoContestTabUi(
    val rule: List<String>,
    val prizes: String,
    val rows: List<PhotoContestRowUi>,
    val status: String? = null,
    val entered: String? = null,
    val canEnter: Boolean = false,
    val files: AlbumFiles = AlbumFiles(),
) {
    /** The photo Enter would send, or null. */
    val choice: String? get() = rows.firstOrNull { it.selected }?.id?.takeIf { canEnter }
}

/** The photo contest's prizes line: "Prizes ₱500 · ₱250 · ₱100", doubled at the Fiesta. */
internal fun GameState.photoPrizesLine(festival: Festival): String {
    val percent = if (festival.contest.fiesta) tunables.photos.fiestaPrizePercent else 100
    return "Prizes " + tunables.photos.contestPrizes.joinToString(" · ") { pesos(it * percent / 100) }
}

/** The ids of [playerId]'s photos from today's festival, newest first: what the tab can offer. */
internal fun GameState.photoContestPhotoIds(playerId: String): List<String> {
    val festival = photoFestivalDay() ?: return emptyList()
    val player = players.firstOrNull { it.id == playerId } ?: return emptyList()
    return player.album.filter { it.festival == festival.name && it.day == date.day }.reversed().map { it.id }
}

/**
 * The photo contest tab for [playerId] now, or null on a day without one. [chosen] is the photo picked (the newest
 * otherwise). The engine's [enterPhotoRefusal] says why Enter is closed: the hours and a typhoon first, then no photo
 * from today's festival.
 */
internal fun GameState.photoContestTab(
    playerId: String,
    chosen: String? = null,
    files: AlbumFiles = AlbumFiles(),
): PhotoContestTabUi? {
    val festival = photoFestivalDay() ?: return null
    val player = players.first { it.id == playerId }
    val entry = photoEntryOf(playerId)
    val today = player.album.filter { it.festival == festival.name && it.day == date.day }.reversed()
    val shown = if (entry != null) today.filter { it.id == entry.photoId } else today
    val pick = shown.firstOrNull { it.id == chosen } ?: shown.firstOrNull()
    val refusal = enterPhotoRefusal(playerId, pick?.id.orEmpty())
    val status = when {
        entry != null -> null

        refusal != null && (refusal is Rejection.ContestClosed || refusal == Rejection.ContestCancelled) ->
            contestRefusalLine(refusal)

        today.isEmpty() -> NO_FESTIVAL_PHOTO

        refusal != null -> contestRefusalLine(refusal)

        else -> null
    }
    return PhotoContestTabUi(
        rule = photoContestRule(tunables.contest.closes),
        prizes = photoPrizesLine(festival),
        rows = shown.map { PhotoContestRowUi(it.id, photoEntryDetails(it, festival), it.id == pick?.id) },
        status = status,
        entered = if (entry != null) PHOTO_ENTERED else null,
        canEnter = entry == null && pick != null && refusal == null,
        files = files,
    )
}

/** This sheet with the Photo contest tab of [playerId] added on a photo-contest day; [view] says which tab shows. */
internal fun ContestSheet.withPhotoTab(
    state: GameState,
    playerId: String,
    view: ContestView,
    files: AlbumFiles,
): ContestSheet {
    val tab = state.photoContestTab(playerId, view.chosenPhoto, files) ?: return this
    return copy(photo = tab, photoTab = view.photoTab && play == null)
}

/**
 * The photo contest's results card (after the main contest's): the [title] and [festival], the [top] three on ribbons,
 * the [headline] (who won), [you] (your photo's place and prize) and your [reputation].
 */
data class PhotoContestResultsCard(
    val title: String,
    val festival: String,
    val top: List<ResultRow>,
    val headline: String,
    val you: String,
    val reputation: String?,
)

/** The photo contest's results card for [playerId], or null when they aren't in [result]'s ranking. */
internal fun photoContestResultsCard(result: ContestResult, playerId: String): PhotoContestResultsCard? {
    val mine = result.placeOf(playerId) ?: return null
    val winner = result.top.firstOrNull() ?: return null
    val placed = mine.place <= result.top.size
    return PhotoContestResultsCard(
        title = PHOTO_CONTEST_TITLE,
        festival = result.festival,
        top = result.top.map {
            ResultRow(it.place, ribbonSprite(it.place), it.name, it.score, it.playerId == playerId)
        },
        headline = photoWinnerLine(winner.name, winner.playerId == playerId),
        you = photoPlaceLine(if (placed) mine.place else 0, mine.prize),
        reputation = mine.reputation.takeIf { placed && it > 0 }?.let { "+$it reputation" },
    )
}

/** Nodes for UI tests. */
const val PHOTO_CONTEST_TABS_TAG = "photo-contest-tabs"
const val PHOTO_CONTEST_TAB_TAG = "photo-contest-tab"
const val PHOTO_CONTEST_ROW_TAG = "photo-contest-row"
const val PHOTO_CONTEST_STATUS_TAG = "photo-contest-status"
const val PHOTO_CONTEST_ENTERED_TAG = "photo-contest-entered"
const val PHOTO_CONTEST_ENTER_TAG = "photo-contest-enter"
const val PHOTO_CONTEST_RESULTS_TAG = "photo-contest-results"
const val PHOTO_CONTEST_PLACE_TAG = "photo-contest-place"
const val PHOTO_CONTEST_WINNER_TAG = "photo-contest-winner"

/** A photo's row on the tab. */
fun photoContestRowTag(id: String) = "photo-contest-row:$id"
