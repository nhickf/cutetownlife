package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.saves.SettingsStore
import com.creativegrpcx.cutetownlife.core.saves.WriteResult
import kotlin.random.Random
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

    /**
     * This device's id for multiplayer (CTL-985): the one in [settings], or, on the first read, a new random one made
     * and stored. The same on every later read and app start.
     */
    suspend fun deviceId(): String
}

/** A new device id: 32 hex digits from [random] (outside the engine; the game rolls only its seeded stream). */
internal fun newDeviceId(random: Random = Random.Default): String =
    buildString { repeat(DEVICE_ID_BYTES) { append(random.nextInt(256).toString(16).padStart(2, '0')) } }

private const val DEVICE_ID_BYTES = 16

internal class DefaultSettingsRepository(
    private val store: SettingsStore,
    private val dispatcher: CoroutineDispatcher,
    private val newId: () -> String = { newDeviceId() },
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

    private val idLock = Mutex()

    override suspend fun deviceId(): String = idLock.withLock {
        state.value.deviceId ?: newId().also { id -> update { it.copy(deviceId = id) } }
    }
}
