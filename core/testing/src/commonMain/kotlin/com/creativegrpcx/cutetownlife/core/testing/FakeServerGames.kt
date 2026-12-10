package com.creativegrpcx.cutetownlife.core.testing

import com.creativegrpcx.cutetownlife.core.data.HostResult
import com.creativegrpcx.cutetownlife.core.data.HostSetup
import com.creativegrpcx.cutetownlife.core.data.HostedGame
import com.creativegrpcx.cutetownlife.core.data.JoinState
import com.creativegrpcx.cutetownlife.core.data.JoinTarget
import com.creativegrpcx.cutetownlife.core.data.NearbyWorld
import com.creativegrpcx.cutetownlife.core.data.ServerGames
import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.model.RecentWorld
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Role
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart

/**
 * Scripted [ServerGames] for screen tests (CTL-985): [hostResult] is what [host] answers (and [hostedGame] what
 * [hosted] shows after it), [joinStates] what [join] emits, [characterRefusal] what [makeCharacter] answers. Every call
 * is recorded. CTL-988: a [JoinState.FirstVisit] in [joinStates] holds the flow there until [makeCharacter] goes
 * through (as the real one does), then the rest is emitted; [setNearby] and [setRecent] set what [gamesNearby] and
 * [recentWorlds] show ([nearbyCollectors] counts who listens now).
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

    /** Each join's `remember` (CTL-988), in the order of [joins]. */
    val remembers = mutableListOf<Boolean>()

    private val made = MutableStateFlow(0)
    private val nearby = MutableStateFlow<List<NearbyWorld>>(emptyList())
    private val recent = MutableStateFlow<List<RecentWorld>>(emptyList())

    /** How many collect [gamesNearby] now (discovery runs only while the Join screen is open). */
    var nearbyCollectors = 0
        private set

    fun setNearby(games: List<NearbyWorld>) {
        nearby.value = games
    }

    fun setRecent(worlds: List<RecentWorld>) {
        recent.value = worlds
    }

    override val recentWorlds: Flow<List<RecentWorld>> = recent.asStateFlow()

    override fun gamesNearby(): Flow<List<NearbyWorld>> = nearby
        .onStart { nearbyCollectors++ }
        .onCompletion { nearbyCollectors-- }

    override fun join(target: JoinTarget, password: String?, remember: Boolean): Flow<JoinState> {
        joins += target to password
        remembers += remember
        val script = joinStates
        return flow {
            val before = made.value
            for (state in script) {
                emit(state)
                if (state is JoinState.FirstVisit) made.first { it > before }
            }
        }
    }

    override suspend fun makeCharacter(name: String, role: Role, look: List<String>, pronoun: Pronoun?): Rejection? {
        characters += Triple(name, role, look)
        if (characterRefusal == null) made.value++
        return characterRefusal
    }
}
