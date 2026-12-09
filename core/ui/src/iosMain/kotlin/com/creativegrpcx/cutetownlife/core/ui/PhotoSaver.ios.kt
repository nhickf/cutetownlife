package com.creativegrpcx.cutetownlife.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Photos.PHAccessLevelAddOnly
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHAuthorizationStatusAuthorized
import platform.Photos.PHAuthorizationStatusLimited
import platform.Photos.PHPhotoLibrary
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIImage
import platform.UIKit.UIViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

// Written on Linux and not compiled there: CI's manual iOS job compiles it (CTL-954).

@Composable
actual fun rememberPhotoSaver(): PhotoSaver = remember { IosPhotoSaver() }

/** PHPhotoLibrary add-only for Save (asked on the first one) and UIActivityViewController for Share. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosPhotoSaver : PhotoSaver {
    override val canShare: Boolean = true

    override fun save(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit) {
        val data = png.toNSData()
        PHPhotoLibrary.requestAuthorizationForAccessLevel(PHAccessLevelAddOnly) { status ->
            if (status != PHAuthorizationStatusAuthorized && status != PHAuthorizationStatusLimited) {
                finish(PhotoSaveResult.DECLINED, onDone)
            } else {
                PHPhotoLibrary.sharedPhotoLibrary().performChanges({
                    PHAssetCreationRequest.creationRequestForAsset()
                        .addResourceWithType(PHAssetResourceTypePhoto, data = data, options = null)
                }) { success, _ ->
                    finish(if (success) PhotoSaveResult.SAVED else PhotoSaveResult.FAILED, onDone)
                }
            }
        }
    }

    override fun share(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit) {
        val image = UIImage(data = png.toNSData())
        val top = topViewController()
        if (top == null) {
            onDone(PhotoSaveResult.FAILED)
            return
        }
        val sheet = UIActivityViewController(activityItems = listOf(image), applicationActivities = null)
        // iPad shows it as a popover, which needs an anchor.
        sheet.popoverPresentationController?.sourceView = top.view
        top.presentViewController(sheet, animated = true, completion = null)
        onDone(PhotoSaveResult.SHARED)
    }

    private fun finish(result: PhotoSaveResult, onDone: (PhotoSaveResult) -> Unit) {
        dispatch_async(dispatch_get_main_queue()) { onDone(result) }
    }

    private fun topViewController(): UIViewController? {
        var top = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (top?.presentedViewController != null) top = top.presentedViewController
        return top
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData = if (isEmpty()) {
    NSData()
} else {
    usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
}
