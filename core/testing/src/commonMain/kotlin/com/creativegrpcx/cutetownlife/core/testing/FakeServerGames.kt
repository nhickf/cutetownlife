package com.creativegrpcx.cutetownlife.core.testing

import com.creativegrpcx.cutetownlife.core.data.HostResult
import com.creativegrpcx.cutetownlife.core.data.HostSetup
import com.creativegrpcx.cutetownlife.core.data.HostedGame
import com.creativegrpcx.cutetownlife.core.data.JoinState
import com.creativegrpcx.cutetownlife.core.data.JoinTarget
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Scripted [ServerGames] for screen tests (CTL-985): [hostResult] is what [host] answers (and [hostedGame] what
 * [hosted] shows after it), [joinStates] what [join] emits, [characterRefusal] what [makeCharacter] answers. Every call
 * is recorded.
 */
class FakeServerGames(
    var hostResult: HostResult = HostResult.Empty,
    var joinStates: List<JoinState> = listOf(JoinState.Reaching),
    var characterRefusal: Rejection? = null,
) : ServerGames {
    private val hostedFlow = MutableStateFlow<HostedGame?>(null)
    override val hosted: StateFlow<HostedGame?> = hostedFlow.asStateFlow()

    val hostCalls = mutableListOf<Pair<Int, HostSetup>>()
    val joins = mutableListOf<Pair<JoinTarget, String?>>()
    val characters = mutableListOf<Triple<String, Role, List<String>>>()
    val kicked = mutableListOf<String>()
    val banned = mutableListOf<String>()
    val unbanned = mutableListOf<String>()
    var stopped = 0
        private set

    /** Sets what [hosted] shows (a hosting screen's players). */
    fun setHosted(game: HostedGame?) {
        hostedFlow.value = game
    }

    override suspend fun host(slot: Int, setup: HostSetup): HostResult {
        hostCalls += slot to setup
        (hostResult as? HostResult.Hosting)?.let { hostedFlow.value = it.game }
        return hostResult
    }

    override suspend fun kick(deviceId: String): Boolean {
        kicked += deviceId
        return true
    }

    override suspend fun ban(deviceId: String): Rejection? {
        banned += deviceId
        return null
    }

    override suspend fun unban(deviceId: String): Rejection? {
        unbanned += deviceId
        return null
    }

    override suspend fun stopHosting() {
        stopped++
        hostedFlow.value = null
    }

    override fun join(target: JoinTarget, password: String?): Flow<JoinState> {
        joins += target to password
        return joinStates.asFlow()
    }

    override suspend fun makeCharacter(name: String, role: Role, look: List<String>, pronoun: Pronoun?): Rejection? {
        characters += Triple(name, role, look)
        return characterRefusal
    }
}
