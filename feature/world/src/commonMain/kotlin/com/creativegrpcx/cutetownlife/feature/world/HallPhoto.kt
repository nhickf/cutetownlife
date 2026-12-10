package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.ui.hallPhotoLine

// The winning photo at the Village Hall (CTL-955, D-1204): while GameState.hallPhoto hangs, the records shelf (the `use:
// fund` object) gets a second verb, **Look**, above the context button (Fund stays first). Read only, no engine action.

/** The scene a photo of somebody else's (or Mika's) shows in place of a picture: the large frame's sprite. */
internal const val HALL_PHOTO_SCENE = "Furniture/Photo frame (large)"

/** The Look button's label. */
internal const val LOOK = "Look"

/** The card's title and Close button. */
internal const val HALL_PHOTO_TITLE = "Winning photo"
internal const val HALL_PHOTO_CLOSE = "Close"

/**
 * The card [GameState.hallPhoto] opens: its [line] ("Winning photo, Fiesta · by Mika"), and the [photoId] of the
 * viewer's own photo to draw, or null for the scene (Mika's, or a neighbour's: their file isn't here).
 */
data class HallPhotoUi(val line: String, val photoId: String?) {
    /** The photo hanging is the viewer's own. */
    val yours: Boolean get() = photoId != null
}

/** The card for [viewer], or null while no photo hangs. */
internal fun GameState.hallPhotoCard(viewer: Player): HallPhotoUi? {
    val hall = hallPhoto ?: return null
    val line = hallPhotoLine(viewer.id) ?: return null
    return HallPhotoUi(line, hall.photoId?.takeIf { hall.playerId == viewer.id })
}

/** Nodes for UI tests. */
const val HALL_PHOTO_BUTTON_TAG = "hall-photo-button"
const val HALL_PHOTO_CARD_TAG = "hall-photo-card"
const val HALL_PHOTO_LINE_TAG = "hall-photo-line"
const val HALL_PHOTO_SCENE_TAG = "hall-photo-scene"
const val HALL_PHOTO_CLOSE_TAG = "hall-photo-close"
