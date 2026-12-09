package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.Sprite

/** The Hall's **Look** button, above the context button at the records shelf while a winning photo hangs. */
@Composable
internal fun HallPhotoButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(LOOK, { onAction(WorldAction.OpenHallPhoto) }, modifier.testTag(HALL_PHOTO_BUTTON_TAG))
}

/**
 * The winning photo's card (D-1204): your own photo from [files] (by [HallPhotoUi.photoId]; "Photo missing" while its
 * file is gone), else the large frame's scene from [atlas] (Mika's, or a neighbour's), and the hall's line under it.
 * **Close**, Back or Esc closes it. [layout] forces one sheet layout, for the screenshots.
 */
@Composable
fun HallPhotoCardView(
    ui: HallPhotoUi,
    files: AlbumFiles,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    layout: SheetLayout? = null,
) {
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = HALL_PHOTO_TITLE,
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(HALL_PHOTO_CARD_TAG),
        layout = layout,
        footer = {
            PixelButton(
                HALL_PHOTO_CLOSE,
                { onAction(WorldAction.CloseSheet) },
                Modifier.fillMaxWidth().testTag(HALL_PHOTO_CLOSE_TAG),
            )
        },
    ) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            val id = ui.photoId
            if (id != null) {
                PhotoPicture(
                    files,
                    id,
                    ContentScale.FillWidth,
                    Modifier.widthIn(max = scale.dp(PICTURE_WIDTH)).fillMaxWidth().aspectRatio(PICTURE_ASPECT),
                )
            } else {
                Box(Modifier.fillMaxWidth().testTag(HALL_PHOTO_SCENE_TAG), contentAlignment = Alignment.Center) {
                    Sprite(atlas, HALL_PHOTO_SCENE, Modifier.size(scale.dp(SCENE_WIDTH), scale.dp(SCENE_HEIGHT)))
                }
            }
            PixelText(ui.line, Modifier.testTag(HALL_PHOTO_LINE_TAG))
        }
    }
}

/** The photo's widest picture and its 4 : 3 shape; the scene is the sprite (32 x 24 art px) drawn at 4x. */
private const val PICTURE_WIDTH = 128
private const val PICTURE_ASPECT = 4f / 3f
private const val SCENE_WIDTH = 128
private const val SCENE_HEIGHT = 96
