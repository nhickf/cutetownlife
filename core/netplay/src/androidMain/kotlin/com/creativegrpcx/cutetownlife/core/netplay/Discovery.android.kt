package com.creativegrpcx.cutetownlife.core.netplay

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

/** A stub until sprint 24 (CTL-984): nothing is announced or heard here yet. */
actual object Discovery {
    actual val available: Boolean = false

    actual suspend fun announce(current: () -> Announcement, port: Int, address: String) {
        awaitCancellation()
    }

    actual fun listen(port: Int): Flow<Heard> = emptyFlow()
}
