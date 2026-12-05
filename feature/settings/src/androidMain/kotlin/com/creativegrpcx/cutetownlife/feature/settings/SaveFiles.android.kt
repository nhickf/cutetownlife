package com.creativegrpcx.cutetownlife.feature.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
actual fun rememberSaveFileExporter(): SaveFileExporter {
    val resolver = LocalContext.current.contentResolver
    val files = remember(resolver) { AndroidSaveFiles(resolver) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(MIME_TYPE)) {
        files.answer(it)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { files.answer(it) }
    SideEffect {
        files.create = create
        files.open = open
    }
    return files
}

/** The system's document dialogs (`ACTION_CREATE_DOCUMENT`, `ACTION_OPEN_DOCUMENT`); one at a time. */
private class AndroidSaveFiles(private val resolver: ContentResolver) : SaveFileExporter {
    var create: ActivityResultLauncher<String>? = null
    var open: ActivityResultLauncher<Array<String>>? = null
    private var pending: CompletableDeferred<Uri?>? = null

    fun answer(uri: Uri?) {
        pending?.complete(uri)
        pending = null
    }

    private suspend fun ask(launch: () -> Unit): Uri? {
        val answer = CompletableDeferred<Uri?>()
        pending?.complete(null)
        pending = answer
        launch()
        return answer.await()
    }

    override suspend fun export(fileName: String, bytes: ByteArray): FileResult {
        val launcher = create ?: return FileResult.Failed("no file dialog")
        val uri = ask { launcher.launch(fileName) } ?: return FileResult.Cancelled
        return withContext(Dispatchers.IO) {
            try {
                val stream = resolver.openOutputStream(uri, "wt") ?: return@withContext FileResult.Failed("can't open")
                stream.use { it.write(bytes) }
                FileResult.Exported
            } catch (e: IOException) {
                FileResult.Failed(e.message ?: "write failed")
            } catch (e: SecurityException) {
                FileResult.Failed(e.message ?: "not allowed")
            }
        }
    }

    override suspend fun pick(): FileResult {
        val launcher = open ?: return FileResult.Failed("no file dialog")
        // Any type: a .ctlsave has no registered MIME type, so providers report it as octet-stream or nothing.
        val uri = ask { launcher.launch(arrayOf("*/*")) } ?: return FileResult.Cancelled
        return withContext(Dispatchers.IO) {
            try {
                val stream = resolver.openInputStream(uri) ?: return@withContext FileResult.Failed("can't open")
                stream.use { input ->
                    val bytes = input.readNBytesCompat(MAX_SAVE_FILE_BYTES + 1)
                    if (bytes.size >
                        MAX_SAVE_FILE_BYTES
                    ) {
                        FileResult.Failed("too big for a save")
                    } else {
                        FileResult.Picked(bytes)
                    }
                }
            } catch (e: IOException) {
                FileResult.Failed(e.message ?: "read failed")
            } catch (e: SecurityException) {
                FileResult.Failed(e.message ?: "not allowed")
            }
        }
    }
}

/** Reads at most [limit] bytes (InputStream.readNBytes needs API 33). */
private fun java.io.InputStream.readNBytesCompat(limit: Long): ByteArray {
    val out = java.io.ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    var total = 0L
    while (total < limit) {
        val n = read(buffer, 0, minOf(buffer.size.toLong(), limit - total).toInt())
        if (n < 0) break
        out.write(buffer, 0, n)
        total += n
    }
    return out.toByteArray()
}

private const val MIME_TYPE = "application/octet-stream"
