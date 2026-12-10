package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SegmentedChoice
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.decodePng
import com.creativegrpcx.cutetownlife.core.ui.ALBUM_EMPTY
import com.creativegrpcx.cutetownlife.core.ui.ALBUM_TAB
import com.creativegrpcx.cutetownlife.core.ui.DELETE_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.DELETE_PHOTO_NOTE
import com.creativegrpcx.cutetownlife.core.ui.DELETE_PHOTO_QUESTION
import com.creativegrpcx.cutetownlife.core.ui.ENTER_PHOTO_CONTEST
import com.creativegrpcx.cutetownlife.core.ui.FRAMED_OVERNIGHT
import com.creativegrpcx.cutetownlife.core.ui.FRAME_IT
import com.creativegrpcx.cutetownlife.core.ui.KEEP_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.MARK_NOTE
import com.creativegrpcx.cutetownlife.core.ui.MARK_OFF
import com.creativegrpcx.cutetownlife.core.ui.MARK_ON
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_MARK
import com.creativegrpcx.cutetownlife.core.ui.PHOTO_MISSING
import com.creativegrpcx.cutetownlife.core.ui.SAVE_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.SEND_TO_DAILY
import com.creativegrpcx.cutetownlife.core.ui.SHARE_PHOTO
import com.creativegrpcx.cutetownlife.core.ui.SHOW_OLDER

// The album on screen (CTL-954, D-1203, D-1204): an AdaptiveSheet over photo mode. The grid shows the photos by season,
// three a row; a photo opens in place of the grid with Mark, Save, Share, Frame it, the Daily and the contest.

/** Photos in a grid row. */
private const val GRID_COLUMNS = 3

/**
 * The album sheet for [ui]: the grid, or the open photo, or Frame it's choices; the delete question over any. [canShare]
 * is false on desktop (no share sheet). The pictures come from [AlbumUi.files], so a screenshot feeds PNG bytes there.
 * [layout] forces one sheet layout.
 */
@Composable
fun AlbumSheetView(
    ui: AlbumUi,
    onAction: (WorldAction) -> Unit,
    canShare: Boolean = true,
    layout: SheetLayout? = null,
) {
    AdaptiveSheet(
        title = ALBUM_TAB,
        onDismiss = { onAction(WorldAction.CloseAlbum) },
        modifier = Modifier.testTag(ALBUM_SHEET_TAG),
        layout = layout,
        // Save and Share stay pinned under an open photo, so they show without scrolling.
        footer = ui.open?.takeIf { !ui.framing }?.let { { SaveShareRow(ui, canShare, onAction) } },
    ) {
        val open = ui.open
        when {
            open != null && ui.framing -> FrameChoices(open, onAction)
            open != null -> OpenPhoto(ui, open, canShare, onAction)
            ui.empty -> PixelText(ALBUM_EMPTY, Modifier.testTag(ALBUM_EMPTY_TAG), color = CuteTown.colors.textSecondary)
            else -> AlbumGrid(ui, onAction)
        }
    }
    ui.deleting?.let {
        ConfirmDialog(
            title = DELETE_PHOTO_QUESTION,
            message = DELETE_PHOTO_NOTE,
            confirmLabel = DELETE_PHOTO,
            onConfirm = { onAction(WorldAction.AnswerDeletePhoto(true)) },
            onDismiss = { onAction(WorldAction.AnswerDeletePhoto(false)) },
            dismissLabel = KEEP_PHOTO,
        )
    }
}

@Composable
private fun AlbumGrid(ui: AlbumUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val gap = scale.dp(Spacing.Space1)
    ui.groups.forEach { group ->
        PixelText(group.header, color = CuteTown.colors.textSecondary)
        group.photos.chunked(GRID_COLUMNS).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                row.forEach { id -> AlbumCell(id, ui.files, Modifier.weight(1f), onAction) }
                // A short row keeps three columns.
                repeat(GRID_COLUMNS - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    if (ui.older > 0) {
        PixelButton(
            "$SHOW_OLDER · ${ui.older}",
            { onAction(WorldAction.ShowOlderPhotos) },
            Modifier.fillMaxWidth().testTag(ALBUM_OLDER_TAG),
        )
    }
}

/** One photo in the grid: a tap opens it; a long press (or a right-click) asks to delete it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AlbumCell(id: String, files: AlbumFiles, modifier: Modifier, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Box(
        modifier
            .aspectRatio(1f)
            .testTag(albumCellTag(id))
            .border(scale.dp(1), colors.insetBorder)
            .background(colors.insetFill)
            // A right-click asks too: seen first, so the click that follows doesn't open the photo.
            .pointerInput(id) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        if (event.type == PointerEventType.Press && event.buttons.isSecondaryPressed) {
                            event.changes.forEach { it.consume() }
                            onAction(WorldAction.AskDeletePhoto(id))
                        }
                    }
                }
            }
            .combinedClickable(
                onLongClick = { onAction(WorldAction.AskDeletePhoto(id)) },
                onClickLabel = "Open photo",
                onClick = { onAction(WorldAction.OpenAlbumPhoto(id)) },
            )
            .semantics { contentDescription = "Photo $id" },
        contentAlignment = Alignment.Center,
    ) {
        PhotoPicture(files, id, ContentScale.Crop, Modifier.fillMaxWidth().aspectRatio(1f), missingText = false)
    }
}

/**
 * Photo [id]'s picture from [files]: blank while it isn't read yet, a muted card with "Photo missing" (or just the
 * blank, with [missingText] false) when the file is gone. Decoded once per file, drawn without smoothing.
 */
@Composable
internal fun PhotoPicture(
    files: AlbumFiles,
    id: String,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
    missingText: Boolean = true,
) {
    val png = files[id]
    val picture = remember(png) { png?.let { decodePng(it) } }
    when {
        picture != null -> Image(
            bitmap = picture,
            contentDescription = "Photo $id",
            modifier = modifier.testTag(albumPictureTag(id)),
            contentScale = contentScale,
            filterQuality = FilterQuality.None,
        )

        files.has(id) -> Box(
            modifier.background(CuteTown.colors.panelFillShade).testTag(albumMissingTag(id)),
            contentAlignment = Alignment.Center,
        ) {
            if (missingText) PixelText(PHOTO_MISSING, color = CuteTown.colors.textSecondary)
        }

        else -> Box(modifier)
    }
}

@Composable
private fun OpenPhoto(ui: AlbumUi, photo: AlbumPhotoUi, canShare: Boolean, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val gap = scale.dp(Spacing.Space1)
    val missing = ui.openPng == null
    Column(Modifier.fillMaxWidth().testTag(ALBUM_OPEN_TAG), verticalArrangement = Arrangement.spacedBy(gap)) {
        PhotoPicture(
            ui.files,
            photo.id,
            ContentScale.FillWidth,
            Modifier.widthIn(
                max = scale.dp(OPEN_PICTURE_W),
            ).fillMaxWidth().then(if (missing) Modifier.aspectRatio(PLACEHOLDER_ASPECT) else Modifier),
        )
        PixelText(photo.line, Modifier.testTag(ALBUM_LINE_TAG))
        PixelText(photo.taken, color = colors.textSecondary)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(gap)) {
            PixelText(PHOTO_MARK)
            SegmentedChoice(
                options = listOf(true, false),
                selected = ui.mark,
                onSelect = { onAction(WorldAction.SetPhotoMark(it)) },
                label = { if (it) MARK_ON else MARK_OFF },
                modifier = Modifier.weight(1f).testTag(ALBUM_MARK_TAG),
                contentDescription = PHOTO_MARK,
            )
        }
        PixelParagraph(MARK_NOTE, color = colors.textSecondary)
        PixelButton(
            FRAME_IT,
            { onAction(WorldAction.ShowFrameChoices(true)) },
            Modifier.fillMaxWidth().testTag(ALBUM_FRAME_TAG),
        )
        PixelButton(
            SEND_TO_DAILY,
            { onAction(WorldAction.SendAlbumPhotoToDaily) },
            Modifier.fillMaxWidth().testTag(ALBUM_DAILY_TAG),
            enabled = photo.daily.refusal == null,
        )
        photo.daily.refusal?.let { PixelText(it, color = colors.textSecondary) }
        photo.daily.rule.forEach { PixelParagraph(it, color = colors.textSecondary) }
        photo.contest?.let { contest ->
            PixelButton(
                ENTER_PHOTO_CONTEST,
                { onAction(WorldAction.EnterAlbumPhoto) },
                Modifier.fillMaxWidth().testTag(ALBUM_CONTEST_TAG),
                enabled = contest.refusal == null,
            )
            contest.refusal?.let { PixelText(it, color = colors.textSecondary) }
        }
        PixelButton(
            DELETE_PHOTO,
            { onAction(WorldAction.AskDeletePhoto(photo.id)) },
            Modifier.fillMaxWidth().testTag(ALBUM_DELETE_TAG),
            labelColor = colors.statusDanger,
        )
        PixelButton(
            ALBUM_TAB,
            { onAction(WorldAction.CloseAlbumPhoto) },
            Modifier.fillMaxWidth().padding(top = gap),
            contentDescription = "Back to the album",
        )
    }
}

/** Save and Share for the open photo (Share only where the device has a share sheet). */
@Composable
private fun SaveShareRow(ui: AlbumUi, canShare: Boolean, onAction: (WorldAction) -> Unit) {
    val gap = CuteTown.scale.dp(Spacing.Space1)
    val missing = ui.openPng == null
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
        PixelButton(
            SAVE_PHOTO,
            { onAction(WorldAction.FileAlbumPhoto(PhotoFileKind.SAVE)) },
            Modifier.weight(1f).testTag(ALBUM_SAVE_TAG),
            enabled = !missing && ui.request == null,
        )
        if (canShare) {
            PixelButton(
                SHARE_PHOTO,
                { onAction(WorldAction.FileAlbumPhoto(PhotoFileKind.SHARE)) },
                Modifier.weight(1f).testTag(ALBUM_SHARE_TAG),
                enabled = !missing && ui.request == null,
            )
        }
    }
}

/** Frame it's choices: a button a size with its price, Disabled with the engine's words; the arrival line. */
@Composable
private fun FrameChoices(photo: AlbumPhotoUi, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val gap = CuteTown.scale.dp(Spacing.Space1)
    Column(Modifier.fillMaxWidth().testTag(ALBUM_FRAME_TAG), verticalArrangement = Arrangement.spacedBy(gap)) {
        PixelText(FRAME_IT)
        photo.frames.forEach { choice ->
            PixelButton(
                choice.label,
                { onAction(WorldAction.FrameAlbumPhoto(choice.size)) },
                Modifier.fillMaxWidth().testTag(albumFrameTag(choice.size)),
                enabled = choice.refusal == null,
            )
            choice.refusal?.let { PixelText(it, color = colors.textSecondary) }
        }
        PixelParagraph(FRAMED_OVERNIGHT, color = colors.textSecondary)
        PixelButton(
            ALBUM_TAB,
            { onAction(WorldAction.ShowFrameChoices(false)) },
            Modifier.fillMaxWidth(),
            contentDescription = "Back to the photo",
        )
    }
}

/** The open photo's widest picture, art px: the buttons stay in view under it. */
private const val OPEN_PICTURE_W = 128

/** The blank card's shape while a photo's file is gone (the shutter's 4 : 3). */
private const val PLACEHOLDER_ASPECT = 4f / 3f

internal fun albumPictureTag(id: String) = "album:picture:$id"

internal fun albumMissingTag(id: String) = "album:missing:$id"
