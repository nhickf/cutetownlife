package com.creativegrpcx.cutetownlife.core.ui

import androidx.compose.runtime.Composable

// Saving and sharing a photo (CTL-954, D-1203): the album's Save and Share. Platform code lives in the actuals:
// Android MediaStore (Pictures/Cute Town Life, no prompt) and the share sheet through a FileProvider; iOS
// PHPhotoLibrary add-only (asked on the first Save) and UIActivityViewController; desktop a save file dialog, no Share.

/** What a Save or a Share came to. */
enum class PhotoSaveResult {
    /** Saved to the phone's photos (desktop: to the file picked). */
    SAVED,

    /** The share sheet was shown. */
    SHARED,

    /** iOS: the Photos permission was declined ([PHOTOS_DECLINED]). */
    DECLINED,

    /** The file dialog was cancelled (desktop); nothing to say. */
    CANCELLED,

    /** Something failed on the way; the photo stays in the album. */
    FAILED,
}

/** The device's photo saver and share sheet: one request at a time, [onDone] called once on the main thread. */
interface PhotoSaver {
    /** False on desktop: there is no share sheet, so the album hides Share. */
    val canShare: Boolean

    /** Saves [png] to the device's photos as [name] (no extension; "cute-town-life-photo-3"). */
    fun save(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit)

    /** Opens the system share sheet with [png] as [name].png. */
    fun share(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit)
}

/** The platform's [PhotoSaver], remembered for the composition. */
@Composable
expect fun rememberPhotoSaver(): PhotoSaver

/** The words for [result] after a Save or Share ([desktop]: "Saved." instead of the phone's photos); null for none. */
fun photoSaveLine(result: PhotoSaveResult, desktop: Boolean = false): String? = when (result) {
    PhotoSaveResult.SAVED -> if (desktop) SAVED_TO_FILE else SAVED_TO_PHONE
    PhotoSaveResult.DECLINED -> PHOTOS_DECLINED
    PhotoSaveResult.FAILED -> PHOTO_NOT_SAVED
    PhotoSaveResult.SHARED, PhotoSaveResult.CANCELLED -> null
}
