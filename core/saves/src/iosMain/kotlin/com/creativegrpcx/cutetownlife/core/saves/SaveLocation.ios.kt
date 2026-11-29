package com.creativegrpcx.cutetownlife.core.saves

import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSSearchPathForDirectoriesInDomains
import platform.Foundation.NSUserDomainMask

actual class SaveLocation {
    actual val root: Path =
        (NSSearchPathForDirectoriesInDomains(NSApplicationSupportDirectory, NSUserDomainMask, true).first() as String)
            .toPath() / "saves"
}

internal actual val systemFileSystem: FileSystem = FileSystem.SYSTEM
