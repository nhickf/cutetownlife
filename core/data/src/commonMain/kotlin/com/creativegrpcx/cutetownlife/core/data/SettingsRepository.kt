package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.saves.SettingsStore
import com.creativegrpcx.cutetownlife.core.saves.WriteResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** This device's settings (D-207, CTL-815): read by the app shell and the settings screen, kept beside the saves. */
interface SettingsRepository {
    /** The settings now; the defaults until something was saved. */
    val settings: StateFlow<DeviceSettings>

    /** Changes the settings by [change] and stores them; false when they couldn't be written (they still apply). */
    suspend fun update(change: (DeviceSettings) -> DeviceSettings): Boolean
}

internal class DefaultSettingsRepository(
    private val store: SettingsStore,
    private val dispatcher: CoroutineDispatcher,
) : SettingsRepository {
    // A tiny file, read once when the app starts so the first frame already has the right scale.
    private val state = MutableStateFlow(store.load())
    private val writes = Mutex()

    override val settings: StateFlow<DeviceSettings> = state.asStateFlow()

    override suspend fun update(change: (DeviceSettings) -> DeviceSettings): Boolean {
        state.update(change)
        // One write at a time, each with the newest settings, so an older write never lands last.
        val written = writes.withLock { withContext(dispatcher) { store.save(state.value) } }
        return written == WriteResult.Done
    }
}
