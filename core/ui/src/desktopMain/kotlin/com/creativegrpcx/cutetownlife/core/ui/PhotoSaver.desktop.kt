package com.creativegrpcx.cutetownlife.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException

@Composable
actual fun rememberPhotoSaver(): PhotoSaver = remember { DesktopPhotoSaver }

/** Desktop (CTL-954): Save is AWT's save file dialog (modal, on the UI thread); there is no share sheet. */
private object DesktopPhotoSaver : PhotoSaver {
    override val canShare: Boolean = false

    override fun save(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit) {
        val dialog = FileDialog(null as Frame?, "Save a photo", FileDialog.SAVE).apply { file = "$name.png" }
        dialog.isVisible = true
        val dir = dialog.directory
        val chosen = dialog.file
        dialog.dispose()
        if (dir == null || chosen == null) {
            onDone(PhotoSaveResult.CANCELLED)
            return
        }
        val file = File(dir, chosen).let { if (it.name.contains('.')) it else File(it.parentFile, "${it.name}.png") }
        val result = try {
            file.writeBytes(png)
            PhotoSaveResult.SAVED
        } catch (e: IOException) {
            PhotoSaveResult.FAILED
        } catch (e: SecurityException) {
            PhotoSaveResult.FAILED
        }
        onDone(result)
    }

    override fun share(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit) = onDone(PhotoSaveResult.FAILED)
}
