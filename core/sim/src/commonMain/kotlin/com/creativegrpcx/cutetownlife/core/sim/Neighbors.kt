package com.creativegrpcx.cutetownlife.core.sim

import kotlinx.serialization.Serializable

/** How well an AI neighbor decides (core:ai): its payback limit, tier mistakes and savings, never what it may do. */
@Serializable
enum class Difficulty { EASY, NORMAL, HARD }

/** An AI neighbor: a real player driven by a core:ai brain, not counted toward the size factor ([activeHumans]). */
val Player.isNeighbor: Boolean get() = !human

/** The core roles a world keeps filled: an empty one gets a neighbor. */
val CORE_ROLES: List<Role> = listOf(Role.FARMER, Role.VENDOR, Role.BUTCHER, Role.WORKER)

/**
 * The roles of a solo world's 4 AI neighbors (CTL-313): Vendor, Butcher, Worker, and a Fisher (CTL-702; a Farmer stood
 * in until the fisher had a brain) in the seat Fisher and Student share. The same 4 whatever the human plays.
 */
val SOLO_NEIGHBOR_ROLES: List<Role> = listOf(Role.VENDOR, Role.BUTCHER, Role.WORKER, Role.FISHER)

/**
 * A new solo world: the human playing [role] (`p1`) and the 4 AI neighbors of [SOLO_NEIGHBOR_ROLES] (`p2`..`p5`) at
 * [difficulty], each with its role's starter kit; the village is sized for the one human (1.0, 120 residents).
 */
fun GameState.Companion.newSolo(
    seed: Int,
    role: Role,
    difficulty: Difficulty = Difficulty.NORMAL,
    tunables: Tunables = Balance.DEFAULT,
): GameState = newWorld(seed, listOf(role), SOLO_NEIGHBOR_ROLES, difficulty, tunables)

/**
 * A new server world: one human per entry of [humans] (`p1`..), then a neighbor at [difficulty] for every core role
 * no human plays ([CORE_ROLES]). A human who joins later ([join]) doesn't remove a neighbor.
 */
fun GameState.Companion.newServer(
    seed: Int,
    humans: List<Role>,
    difficulty: Difficulty = Difficulty.NORMAL,
    tunables: Tunables = Balance.DEFAULT,
): GameState = newWorld(seed, humans, CORE_ROLES.filter { it !in humans }, difficulty, tunables)

private fun GameState.Companion.newWorld(
    seed: Int,
    humans: List<Role>,
    neighbors: List<Role>,
    difficulty: Difficulty,
    tunables: Tunables,
): GameState {
    val seats = humans.map { it to null } + neighbors.map { it to difficulty }
    val players = seats.mapIndexed { i, (role, level) ->
        starter(role, seed, tunables).copy(
            id = "p${i + 1}",
            name = "${role.name.lowercase().replaceFirstChar { it.uppercase() }} ${i + 1}",
            human = level == null,
            difficulty = level,
        )
    }
    return GameState(players = players, rngState = seed, tunables = tunables).sizedFor(humans.size)
}

/** [role]'s new-game player: its starter kit and tutorial bonus. */
private fun starter(role: Role, seed: Int, tunables: Tunables): Player = when (role) {
    Role.FARMER -> GameState.newFarmer(seed, tunables)
    Role.VENDOR -> GameState.newVendor(seed, tunables)
    Role.BUTCHER -> GameState.newButcher(seed, tunables)
    Role.WORKER -> GameState.newWorker(seed, tunables)
    Role.FISHER -> GameState.newFisher(seed, tunables)
}.players.single()
