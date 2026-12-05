package com.creativegrpcx.cutetownlife.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.dataWithContentsOfURL
import platform.Foundation.writeToURL
import platform.UIKit.UIApplication
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerViewController
import platform.UIKit.UIViewController
import platform.UniformTypeIdentifiers.UTTypeData
import platform.darwin.NSObject
import platform.posix.memcpy

// Written on Linux and not compiled there: CI's manual iOS job compiles it (CTL-816).

@Composable
actual fun rememberSaveFileExporter(): SaveFileExporter = remember { IosSaveFiles() }

/** UIDocumentPickerViewController: exporting a copy of a temporary file, and opening a copy of the picked one. */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private class IosSaveFiles : SaveFileExporter {
    /** The picker's delegate; UIKit holds it weakly, so it is kept here while the picker is up. */
    private var delegate: PickerDelegate? = null

    override suspend fun export(fileName: String, bytes: ByteArray): FileResult {
        val url = NSURL.fileURLWithPath(NSTemporaryDirectory() + fileName)
        val data = bytes.toNSData()
        if (!data.writeToURL(url, atomically = true)) return FileResult.Failed("couldn't write $fileName")
        val picker = UIDocumentPickerViewController(forExportingURLs = listOf(url), asCopy = true)
        return if (present(picker) == null) FileResult.Cancelled else FileResult.Exported
    }

    override suspend fun pick(): FileResult {
        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeData), asCopy = true)
        val url = present(picker)?.firstOrNull() ?: return FileResult.Cancelled
        val data = NSData.dataWithContentsOfURL(url) ?: return FileResult.Failed("couldn't read the file")
        if (data.length.toLong() > MAX_SAVE_FILE_BYTES) return FileResult.Failed("too big for a save")
        return FileResult.Picked(data.toByteArray())
    }

    /** Shows [picker] over the top view controller; the picked URLs, or null when cancelled. */
    private suspend fun present(picker: UIDocumentPickerViewController): List<NSURL>? {
        val answer = CompletableDeferred<List<NSURL>?>()
        val pickerDelegate = PickerDelegate { answer.complete(it) }
        delegate = pickerDelegate
        picker.delegate = pickerDelegate
        val top = topViewController() ?: return null
        top.presentViewController(picker, animated = true, completion = null)
        return answer.await().also { delegate = null }
    }

    private fun topViewController(): UIViewController? {
        var top = UIApplication.sharedApplication.keyWindow?.rootViewController
        while (top?.presentedViewController != null) top = top.presentedViewController
        return top
    }
}

private class PickerDelegate(private val done: (List<NSURL>?) -> Unit) :
    NSObject(),
    UIDocumentPickerDelegateProtocol {
    override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
        done(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
    }

    override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
        done(null)
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun ByteArray.toNSData(): NSData = if (isEmpty()) {
    NSData()
} else {
    usePinned { NSData.create(bytes = it.addressOf(0), length = size.toULong()) }
}

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toByteArray(): ByteArray {
    val bytes = ByteArray(length.toInt())
    if (bytes.isNotEmpty()) bytes.usePinned { memcpy(it.addressOf(0), this.bytes, length) }
    return bytes
}
