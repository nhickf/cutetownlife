package com.creativegrpcx.cutetownlife.core.saves

import okio.FileSystem
import okio.Path

/**
 * Where the app keeps its save slots: Android `filesDir/saves`, iOS `Application Support/saves`, desktop
 * `~/.cutetownlife/saves`. Android needs a `Context` to make one; the other platforms take none.
 */
expect class SaveLocation {
    /** The folder holding the slot folders. */
    val root: Path
}

/** The device's own file system. */
internal expect val systemFileSystem: FileSystem
