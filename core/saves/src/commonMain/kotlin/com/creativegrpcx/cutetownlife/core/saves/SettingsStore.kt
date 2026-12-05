package com.creativegrpcx.cutetownlife.core.saves

import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import okio.FileSystem
import okio.IOException
import okio.Path
import okio.buffer
import okio.use

/**
 * This device's settings (D-207) as `settings.json` in [root] (the save slots' folder, [SaveLocation]). Loading
 * never throws: a missing or unreadable file gives the defaults. Writes are atomic like the slots' (tmp, fsync,
 * rename).
 */
class SettingsStore(private val fileSystem: FileSystem, val root: Path) {
    private val file = root / FILE

    /** The saved settings, or the defaults when there are none or they don't read. */
    fun load(): DeviceSettings = try {
        if (!fileSystem.exists(file)) {
            DeviceSettings()
        } else {
            json.decodeFromString(DeviceSettings.serializer(), fileSystem.read(file) { readUtf8() })
        }
    } catch (e: IOException) {
        DeviceSettings()
    } catch (e: SerializationException) {
        DeviceSettings()
    } catch (e: IllegalArgumentException) {
        DeviceSettings()
    }

    /** Writes [settings]; the previous file stays whole until the new one is on storage. */
    fun save(settings: DeviceSettings): WriteResult = try {
        fileSystem.createDirectories(root)
        val tmp = root / "$FILE.tmp"
        fileSystem.openReadWrite(tmp, mustCreate = false, mustExist = false).use { handle ->
            handle.resize(0)
            handle.sink().buffer().use { it.writeUtf8(json.encodeToString(DeviceSettings.serializer(), settings)) }
            handle.flush() // fsync
        }
        fileSystem.atomicMove(tmp, file)
        WriteResult.Done
    } catch (e: IOException) {
        WriteResult.Failed(e.message ?: "write failed")
    }

    companion object {
        internal const val FILE = "settings.json"

        private val json = Json {
            encodeDefaults = true
            ignoreUnknownKeys = true
        }

        /** The app's settings, beside its save slots ([SaveLocation]). */
        fun forApp(location: SaveLocation): SettingsStore = SettingsStore(systemFileSystem, location.root)
    }
}
