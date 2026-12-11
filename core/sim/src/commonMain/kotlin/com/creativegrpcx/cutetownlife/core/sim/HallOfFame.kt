package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.Villagers

/**
 * The Hall of Fame's plaques (CTL-949, D-1201): lasting honours a player earns once and never loses. All but two have
 * a rule ([plaquesEarned]); the complete museum and the regional fair are shown on the wall but nothing awards them yet
 * ([comingLater]). The tycoon came alive with the ranks (CTL-994).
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

    /** The regional fair: no rule yet. */
    REGIONAL_FAIR(comingLater = true),
}

/** Whether [player] meets [plaque]'s rule now. [termChief]: the player id seated as Chief on a term's last night. */
private fun GameState.plaqueMet(player: Player, plaque: Plaque, termChief: String?): Boolean = when (plaque) {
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

    Plaque.COMPLETE_MUSEUM, Plaque.REGIONAL_FAIR -> false
}

private fun goldSet(player: Player, set: CollectionSet): Boolean {
    val progress = collectionProgress(player, set)
    return progress.total > 0 && progress.gold == progress.total
}

/**
 * Awards every plaque a player meets and doesn't hold yet, on the day this state is at ([GameState.date]); held plaques
 * are never touched or taken back. [termChief] is the player id seated as Chief on a term's last night (captured before
 * [withNewTerm] changes the seats), else null. Run at the end of each night.
 */
internal fun GameState.plaquesEarned(termChief: String?): GameState = copy(
    players = players.map { player ->
        val earned = Plaque.entries.filter {
            it !in player.plaques && !it.comingLater &&
                plaqueMet(player, it, termChief)
        }
        if (earned.isEmpty()) player else player.copy(plaques = player.plaques + earned.associateWith { date.day })
    },
)

/** Every player holding [plaque] with the day they earned it, the earliest day first, then by player id. */
fun GameState.plaqueHolders(plaque: Plaque): List<Pair<Player, Int>> =
    players.mapNotNull { player -> player.plaques[plaque]?.let { player to it } }
        .sortedWith(compareBy({ it.second }, { it.first.id }))
