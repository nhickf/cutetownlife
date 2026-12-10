package com.creativegrpcx.cutetownlife.core.testing

import com.creativegrpcx.cutetownlife.core.data.SettingsRepository
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * The device settings in memory (CTL-815); [updates] counts the changes, [failWrites] makes them report a failure. The
 * device id (CTL-985) is [newDeviceId] until the settings hold one.
 */
class FakeSettingsRepository(
    initial: DeviceSettings = DeviceSettings(),
    private val newDeviceId: String = "device-test",
) : SettingsRepository {
    private val state = MutableStateFlow(initial)
    var updates = 0
        private set
    var failWrites = false

    override val settings: StateFlow<DeviceSettings> = state.asStateFlow()

    override suspend fun update(change: (DeviceSettings) -> DeviceSettings): Boolean {
        updates++
        state.update(change)
        return !failWrites
    }

    override suspend fun deviceId(): String =
        state.value.deviceId ?: newDeviceId.also { id -> update { it.copy(deviceId = id) } }
}
