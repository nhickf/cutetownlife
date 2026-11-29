package com.creativegrpcx.cutetownlife.core.saves

import android.content.Context
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toOkioPath

actual class SaveLocation(context: Context) {
    actual val root: Path = context.filesDir.toOkioPath() / "saves"
}

internal actual val systemFileSystem: FileSystem = FileSystem.SYSTEM
