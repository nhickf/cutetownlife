package com.creativegrpcx.cutetownlife.core.ui

import android.content.ContentValues
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.File
import kotlin.concurrent.thread

// Written on Linux; the chief's build compiles it (CTL-954).

@Composable
actual fun rememberPhotoSaver(): PhotoSaver {
    val context = LocalContext.current
    return remember(context) { AndroidPhotoSaver(context) }
}

private const val ALBUM_DIR = "Cute Town Life"

/**
 * MediaStore saver. On API 29+ the photo goes to Pictures/Cute Town Life through MediaStore (no permission). On API 26-28 a
 * MediaStore insert into the shared Pictures needs WRITE_EXTERNAL_STORAGE, so the PNG goes into the app's own
 * external Pictures folder and is scanned instead. Share sends the saved photo's MediaStore content:// URI (no FileProvider:
 * androidx.core isn't an alias in the version catalog); on API < 29 the file's MediaStore row is looked up after the scan.
 */
private class AndroidPhotoSaver(private val context: Context) : PhotoSaver {
    private val main = Handler(Looper.getMainLooper())

    override val canShare: Boolean = true

    override fun save(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit) {
        thread(name = "photo-save") {
            val ok = runCatching { store(png, name) }.getOrNull() != null
            main.post { onDone(if (ok) PhotoSaveResult.SAVED else PhotoSaveResult.FAILED) }
        }
    }

    override fun share(png: ByteArray, name: String, onDone: (PhotoSaveResult) -> Unit) {
        thread(name = "photo-share") {
            val uri = runCatching { store(png, name) }.getOrNull()
            main.post {
                val shown = uri != null && runCatching { startChooser(uri) }.isSuccess
                onDone(if (shown) PhotoSaveResult.SHARED else PhotoSaveResult.FAILED)
            }
        }
    }

    private fun startChooser(uri: Uri) {
        val send = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        val chooser = Intent.createChooser(send, null)
        if (!isActivity(context)) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    private fun isActivity(c: Context): Boolean {
        var current: Context? = c
        while (current is ContextWrapper) {
            if (current is android.app.Activity) return true
            current = current.baseContext
        }
        return false
    }

    /** Writes [png] to the photos and returns its content URI. */
    private fun store(png: ByteArray, name: String): Uri {
        val resolver = context.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, "$name.png")
                put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM_DIR")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("MediaStore refused the photo")
            try {
                resolver.openOutputStream(uri)?.use { it.write(png) } ?: error("no output stream")
                val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                resolver.update(uri, done, null, null)
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
            uri
        } else {
            val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), ALBUM_DIR)
            if (!dir.isDirectory && !dir.mkdirs()) error("no folder")
            val file = File(dir, "$name.png")
            file.writeBytes(png)
            val latch = java.util.concurrent.CountDownLatch(1)
            var scanned: Uri? = null
            MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png")) { _, u ->
                scanned = u
                latch.countDown()
            }
            latch.await(5, java.util.concurrent.TimeUnit.SECONDS)
            scanned ?: error("not scanned")
        }
    }
}
