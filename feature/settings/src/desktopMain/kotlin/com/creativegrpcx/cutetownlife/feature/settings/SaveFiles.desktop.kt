package com.creativegrpcx.cutetownlife.feature.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.awt.FileDialog
import java.awt.Frame
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberSaveFileExporter(): SaveFileExporter = remember { DesktopSaveFiles }

/** AWT's native file dialogs (modal; shown on the UI thread, the file read and written off it). */
private object DesktopSaveFiles : SaveFileExporter {
    override suspend fun export(fileName: String, bytes: ByteArray): FileResult {
        val file = withContext(Dispatchers.Main) {
            choose(FileDialog(null as Frame?, "Export a save", FileDialog.SAVE).apply { file = fileName })
        } ?: return FileResult.Cancelled
        val target = if (file.name.contains('.')) file else File(file.parentFile, "${file.name}.$SAVE_FILE_EXTENSION")
        return withContext(Dispatchers.IO) {
            try {
                target.writeBytes(bytes)
                FileResult.Exported
            } catch (e: IOException) {
                FileResult.Failed(e.message ?: "write failed")
            } catch (e: SecurityException) {
                FileResult.Failed(e.message ?: "not allowed")
            }
        }
    }

    override suspend fun pick(): FileResult {
        val file = withContext(Dispatchers.Main) {
            choose(
                FileDialog(null as Frame?, "Import a save", FileDialog.LOAD).apply {
                    // Honoured on macOS and Linux; Windows ignores filters on FileDialog and shows every file.
                    setFilenameFilter { _, name -> name.endsWith(".$SAVE_FILE_EXTENSION") }
                },
            )
        } ?: return FileResult.Cancelled
        return withContext(Dispatchers.IO) {
            try {
                if (file.length() > MAX_SAVE_FILE_BYTES) {
                    FileResult.Failed("too big for a save")
                } else {
                    FileResult.Picked(file.readBytes())
                }
            } catch (e: IOException) {
                FileResult.Failed(e.message ?: "read failed")
            } catch (e: SecurityException) {
                FileResult.Failed(e.message ?: "not allowed")
            }
        }
    }

    /** Shows [dialog] (blocks until it closes) and returns the chosen file, or null when cancelled. */
    private fun choose(dialog: FileDialog): File? {
        dialog.isVisible = true
        val dir = dialog.directory
        val name = dialog.file
        dialog.dispose()
        return if (dir == null || name == null) null else File(dir, name)
    }
}
