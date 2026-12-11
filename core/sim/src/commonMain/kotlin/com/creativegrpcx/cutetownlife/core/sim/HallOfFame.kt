package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Villagers

/**
 * The Hall of Fame's plaques (CTL-949, D-1201): lasting honours a player earns once and never loses. All but one have
 * a rule ([plaquesEarned]); the complete museum is shown on the wall but nothing awards it yet ([comingLater]). The
 * tycoon came alive with the ranks (CTL-994), the regional fair with the fair (CTL-998).
 */
enum class Plaque(
    /** True when no rule awards this plaque yet: it is never earned. */
    val comingLater: Boolean = false,
) {
    /** Every crop of the collection book found at gold quality. */
    GOLD_CROPS,

    /** Every fish of the collection book found at gold quality. */
    GOLD_FISH,

    /** Every dish of the collection book cooked at gold quality. */
    GOLD_DISHES,

    /** The fish set of the collection book complete (every fish found). */
    EVERY_FISH,

    /** Seated as Chief on the last night of a term. */
    TERM_AS_CHIEF,

    /** Ten hearts with every present villager. */
    FRIEND_OF_ALL,

    /** The complete museum: no rule yet. */
    COMPLETE_MUSEUM(comingLater = true),

    /** The tycoon: [Player.rank] reached [Rank.VILLAGE_TYCOON] (CTL-994). */
    TYCOON,

    /** The regional fair (CTL-998): the player's entry won a category for the village. */
    REGIONAL_FAIR,
}

/**
 * Whether [player] meets [plaque]'s rule now. [termChief]: the player id seated as Chief on a term's last night;
 * [fairWinners]: the players whose entries won a regional fair category tonight.
 */
private fun GameState.plaqueMet(
    player: Player,
    plaque: Plaque,
    termChief: String?,
    fairWinners: Set<String>,
): Boolean = when (plaque) {
    Plaque.GOLD_CROPS -> goldSet(player, CollectionSet.CROPS)

    Plaque.GOLD_FISH -> goldSet(player, CollectionSet.FISH)

    Plaque.GOLD_DISHES -> goldSet(player, CollectionSet.DISHES)

    Plaque.EVERY_FISH -> CollectionSet.FISH in player.setsComplete

    Plaque.TERM_AS_CHIEF -> termChief == player.id

    Plaque.FRIEND_OF_ALL -> {
        val full = tunables.friendship.maxPoints / tunables.friendship.pointsPerHeart
        Villagers.ALL.filter { it.present }.all { player.friendshipWith(it.id).hearts(tunables) >= full }
    }

    Plaque.TYCOON -> player.rank >= Rank.VILLAGE_TYCOON

    Plaque.REGIONAL_FAIR -> player.id in fairWinners

    Plaque.COMPLETE_MUSEUM -> false
}

private fun goldSet(player: Player, set: CollectionSet): Boolean {
    val progress = collectionProgress(player, set)
    return progress.total > 0 && progress.gold == progress.total
}

/**
 * Awards every plaque a player meets and doesn't hold yet, on the day this state is at ([GameState.date]); held plaques
 * are never touched or taken back. [termChief] is the player id seated as Chief on a term's last night (captured before
 * [withNewTerm] changes the seats), else null; [fairWinners] the players whose entries won a regional fair category
 * tonight (CTL-998). Run at the end of each night.
 */
internal fun GameState.plaquesEarned(termChief: String?, fairWinners: Set<String> = emptySet()): GameState = copy(
    players = players.map { player ->
        val earned = Plaque.entries.filter {
            it !in player.plaques && !it.comingLater &&
                plaqueMet(player, it, termChief, fairWinners)
        }
        if (earned.isEmpty()) player else player.copy(plaques = player.plaques + earned.associateWith { date.day })
    },
)

/** Every player holding [plaque] with the day they earned it, the earliest day first, then by player id. */
fun GameState.plaqueHolders(plaque: Plaque): List<Pair<Player, Int>> =
    players.mapNotNull { player -> player.plaques[plaque]?.let { player to it } }
        .sortedWith(compareBy({ it.second }, { it.first.id }))
