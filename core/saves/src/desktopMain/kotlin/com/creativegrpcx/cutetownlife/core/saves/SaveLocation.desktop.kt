package com.creativegrpcx.cutetownlife.core.saves

import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath

actual class SaveLocation {
    actual val root: Path = System.getProperty("user.home").toPath() / ".cutetownlife" / "saves"
}

internal actual val systemFileSystem: FileSystem = FileSystem.SYSTEM
