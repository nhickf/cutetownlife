package com.creativegrpcx.cutetownlife.feature.settings

import androidx.compose.runtime.Composable

/**
 * The platform's file dialogs for Settings · Saves (CTL-816): a save dialog to write an exported save where the player
 * wants it, and an open dialog to pick one to import. Desktop uses AWT's `FileDialog`, Android the system's
 * `ACTION_CREATE_DOCUMENT` / `ACTION_OPEN_DOCUMENT`, iOS `UIDocumentPickerViewController`.
 */
interface SaveFileExporter {
    /** Asks where to write [bytes] (suggesting [fileName]) and writes them there. */
    suspend fun export(fileName: String, bytes: ByteArray): FileResult

    /** Asks for a file and reads it: [FileResult.Picked] with its bytes. */
    suspend fun pick(): FileResult
}

/** What a [SaveFileExporter] dialog ended with; the route hands it to the ViewModel as [SettingsAction.FileDone]. */
sealed interface FileResult {
    /** The export was written. */
    data object Exported : FileResult

    /** A file was picked; [bytes] are its contents. */
    class Picked(val bytes: ByteArray) : FileResult

    /** The player closed the dialog. */
    data object Cancelled : FileResult

    /** The file couldn't be written or read. */
    data class Failed(val reason: String) : FileResult
}

/** A dialog the ViewModel wants opened; it stays set until its [FileResult] comes back. */
sealed interface FileRequest {
    /** Export: the save dialog for [bytes], named [fileName]. Not a data class: each request is its own. */
    class Save(val fileName: String, val bytes: ByteArray) : FileRequest

    /** Import: the open dialog. */
    data object Open : FileRequest
}

/** Opens the dialog [request] asks for and returns how it ended (the route's side of the request; tests use it too). */
suspend fun SaveFileExporter.run(request: FileRequest): FileResult = when (request) {
    is FileRequest.Save -> export(request.fileName, request.bytes)
    FileRequest.Open -> pick()
}

/** The platform's [SaveFileExporter], bound to the screen that shows its dialogs. */
@Composable
expect fun rememberSaveFileExporter(): SaveFileExporter

/** The export's file name (CTL-816): `cutetownlife-<village>-<slot>.ctlsave`, the village in lower case and dashes. */
fun saveFileName(villageName: String?, slot: Int): String {
    val village = villageName.orEmpty().lowercase()
        .map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }
        .joinToString("")
        .split('-')
        .filter { it.isNotEmpty() }
        .joinToString("-")
        .ifEmpty { "village" }
    return "cutetownlife-$village-$slot.$SAVE_FILE_EXTENSION"
}

/** The save file's extension. */
const val SAVE_FILE_EXTENSION = "ctlsave"

/** Files larger than this aren't read: a save is a few hundred KB. */
const val MAX_SAVE_FILE_BYTES = 16L * 1024 * 1024
