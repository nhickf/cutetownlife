package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.model.FurnitureKind
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.decodePng
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.ReaderPhoto
import com.creativegrpcx.cutetownlife.core.sim.inflated
import com.creativegrpcx.cutetownlife.core.sim.photo
import com.creativegrpcx.cutetownlife.core.ui.FRAME_ARRIVED
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_MISSING
import com.creativegrpcx.cutetownlife.core.ui.READER_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.READER_PHOTO_YOURS
import com.creativegrpcx.cutetownlife.core.ui.readerPhotoCredit

/**
 * The Village Daily's reader photo on Saturday (CTL-955, D-1204): photo [photoId], its [credit] line ("Harvest at the
 * farm, by you. ₱200 paid."), whether it is the viewer's own ([yours]) and, for the viewer's own, its [png] once read
 * ([loaded]: the file was looked for; a null [png] then is a missing file). Another player's photo has no file here,
 * so it shows the large frame's scene.
 */
data class ReaderPhotoUi(
    val photoId: String,
    val credit: String,
    val yours: Boolean,
    val png: ByteArray? = null,
    val loaded: Boolean = false,
) {
    override fun equals(other: Any?): Boolean = other is ReaderPhotoUi && other.photoId == photoId &&
        other.credit == credit && other.yours == yours && other.png === png && other.loaded == loaded

    override fun hashCode(): Int = photoId.hashCode() * 31 + credit.hashCode()
}

/**
 * The reader photo of today's paper for [viewer], or null: [GameState.readerPhoto] printed today (its day is the
 * Saturday) and its photo still in its owner's album. [files] are the viewer's PNGs read so far.
 */
internal fun GameState.readerPhotoUi(viewer: Player, files: AlbumFiles = AlbumFiles()): ReaderPhotoUi? {
    val pick = readerPhoto?.takeIf { it.day == date.day } ?: return null
    val owner = players.firstOrNull { it.id == pick.playerId } ?: return null
    val photo = owner.photo(pick.photoId) ?: return null
    val yours = owner.id == viewer.id
    return ReaderPhotoUi(
        photoId = pick.photoId,
        credit = readerPhotoCredit(
            photo,
            if (yours) READER_BY_YOU else owner.name,
            inflated(tunables.photos.readerPhotoPesos),
        ),
        yours = yours,
        png = if (yours) files[pick.photoId] else null,
        loaded = yours && files.has(pick.photoId),
    )
}

/** The credit's "by you" for the viewer's own photo. */
internal const val READER_BY_YOU = "you"

/** The morning card with [READER_PHOTO_YOURS] first, when last night's paper printed [playerId]'s photo. */
internal fun MorningCard.withReaderPhoto(printed: ReaderPhoto?, playerId: String): MorningCard =
    if (printed != null && printed.playerId == playerId) {
        copy(today = (listOf(READER_PHOTO_YOURS) + today).take(MORNING_LINES))
    } else {
        this
    }

/** The morning card's line when a framed photo came into the furniture box overnight (CTL-955, CTL-952's words). */
internal fun MorningCard.withFrameArrived(arrived: Boolean): MorningCard =
    if (arrived) copy(today = (today + FRAME_ARRIVED).take(MORNING_LINES)) else this

/**
 * The Saturday paper's first section (CTL-955): "Reader's photo", the picture (the viewer's own PNG, drawn without
 * smoothing; a muted box with "Photo missing" when the file is gone; another player's photo shows the large frame's
 * scene) and the credit under it. A screenshot renders it alone.
 */
@Composable
internal fun ReaderPhotoView(ui: ReaderPhotoUi, atlas: Atlas = Atlas.Placeholder, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val picture = remember(ui.png) { ui.png?.let { decodePng(it) } }
    PixelPanel(modifier.fillMaxWidth().testTag(READER_PHOTO_TAG), style = PanelStyle.Inset) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(READER_PHOTO, color = colors.textSecondary)
            if (picture != null) {
                Image(
                    bitmap = picture,
                    contentDescription = "Reader's photo",
                    modifier = Modifier.fillMaxWidth().testTag(READER_PHOTO_PICTURE_TAG),
                    contentScale = ContentScale.FillWidth,
                    filterQuality = FilterQuality.None,
                )
            } else {
                val missing = ui.yours && ui.loaded
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(scale.dp(READER_SCENE_HEIGHT))
                        .background(colors.panelFillShade)
                        .testTag(if (missing) READER_PHOTO_MISSING_TAG else READER_PHOTO_SCENE_TAG)
                        .semantics { contentDescription = "Reader's photo" },
                    contentAlignment = Alignment.Center,
                ) {
                    Sprite(atlas, FurnitureKind.PHOTO_FRAME_LARGE.sprite, Modifier.size(scale.dp(64), scale.dp(48)))
                    if (missing) PixelText(PHOTO_MISSING, color = colors.textSecondary)
                }
            }
            PixelText(ui.credit, Modifier.testTag(READER_PHOTO_CREDIT_TAG))
        }
    }
}

/** The reader photo section's root node. */
const val READER_PHOTO_TAG = "reader-photo"

/** The viewer's picture inside it. */
const val READER_PHOTO_PICTURE_TAG = "reader-photo:picture"

/** The "Photo missing" box (the viewer's own file is gone). */
const val READER_PHOTO_MISSING_TAG = "reader-photo:missing"

/** The frame's scene standing in for a photo with no file here (another player's). */
const val READER_PHOTO_SCENE_TAG = "reader-photo:scene"

/** The credit line. */
const val READER_PHOTO_CREDIT_TAG = "reader-photo:credit"

/** The scene box's height, art px. */
private const val READER_SCENE_HEIGHT = 56
