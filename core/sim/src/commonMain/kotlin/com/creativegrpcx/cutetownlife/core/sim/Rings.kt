package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/** An engagement ring's tier (CTL-901): Ramon's simple or fine ring. */
@Serializable
enum class RingTier(
    /** The ring's catalog id. */
    val itemId: String,
) {
    /** [ItemIds.SIMPLE_RING]: bought ([RelationshipTunables.simpleRingPesos]) or made at the forge. */
    SIMPLE(ItemIds.SIMPLE_RING),

    /** [ItemIds.FINE_RING]: bought only ([RelationshipTunables.fineRingPesos]). */
    FINE(ItemIds.FINE_RING),
    ;

    companion object {
        /** The tier of the ring [itemId], or null when it isn't a ring. */
        fun of(itemId: String): RingTier? = entries.firstOrNull { it.itemId == itemId }
    }
}

/**
 * A player's engagement (CTL-901, [Player.engaged]): to the partner [villagerId], with a [ring] of that tier, since the
 * day of the proposal ([since]). CTL-902: the wedding's [day] and [place] once set ([Action.SetWeddingDay]), else null.
 */
@Serializable
data class Engagement(
    val villagerId: String,
    val ring: RingTier,
    val since: GameDate,
    val day: GameDate? = null,
    val place: WeddingPlace? = null,
)

/** True for an engagement ring ([RingTier]). */
fun isRing(itemId: String): Boolean = RingTier.of(itemId) != null

/** Ramon's ready-made ring of [tier] today, after inflation. */
fun GameState.ringPrice(tier: RingTier): Long = inflated(
    when (tier) {
        RingTier.SIMPLE -> tunables.relationships.simpleRingPesos
        RingTier.FINE -> tunables.relationships.fineRingPesos
    },
)

/** What a simple ring made at the forge costs today besides its silver bar and amethyst, after inflation. */
fun GameState.ringMakePrice(): Long = inflated(tunables.relationships.ringMakePesos)

/** What the wedding bands made at the forge cost today besides their two silver bars, after inflation. */
fun GameState.bandsMakePrice(): Long = inflated(tunables.relationships.bandsMakePesos)

/** What the wedding bands ordered from Ramon cost today, after inflation (paid at ordering). */
fun GameState.bandsOrderPrice(): Long = inflated(tunables.relationships.bandsOrderPesos)

/**
 * Whether one gift of [itemId] from [actor] to [villagerId] is a proposal (CTL-901): a ring to the partner, not yet
 * engaged, at [RelationshipTunables.proposeHearts] hearts or more before the gift. Always a yes.
 */
internal fun GameState.isProposing(actor: String, villagerId: String, itemId: String): Boolean {
    val player = player(actor)
    return player.human && isRing(itemId) && player.partner?.villagerId == villagerId && player.engaged == null &&
        player.friendshipWith(villagerId).hearts(tunables) >= tunables.relationships.proposeHearts
}

/** [Action.BuyRing]: Ramon's ready-made ring of [tier] at the forge ([ringPrice], [MoneyFlow.JEWELRY]), an errand. */
internal fun GameState.buyRing(actor: String, tier: RingTier): Outcome {
    val player = player(actor)
    val price = ringPrice(tier)
    return when {
        !tunables.blacksmithOpen(player.clock) -> reject(Rejection.BlacksmithClosed)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, inventory = it.inventory.add(tier.itemId, 1, date))
                .flow(MoneyFlow.JEWELRY, -price)
        }
    }
}

/**
 * [Action.MakeRing]: at the forge with Mining [RelationshipTunables.ringMiningLevel], one silver bar and one amethyst
 * (the oldest) and [ringMakePrice] ([MoneyFlow.JEWELRY]) make a simple ring in [RelationshipTunables.ringMakeMinutes],
 * no stamina; the work ends by the forge's closing.
 */
internal fun GameState.makeRing(actor: String): Outcome = forgeWork(
    actor = actor,
    needs = mapOf(ItemIds.SILVER_BAR to 1L, ItemIds.AMETHYST to 1L),
    price = ringMakePrice(),
    made = ItemIds.SIMPLE_RING,
)

/**
 * [Action.MakeBands]: at the forge with Mining [RelationshipTunables.ringMiningLevel], two silver bars (the oldest) and
 * [bandsMakePrice] ([MoneyFlow.JEWELRY]) make the wedding bands in [RelationshipTunables.ringMakeMinutes], into the bag
 * at once, no stamina; the work ends by the forge's closing.
 */
internal fun GameState.makeBands(actor: String): Outcome = forgeWork(
    actor = actor,
    needs = mapOf(ItemIds.SILVER_BAR to 2L),
    price = bandsMakePrice(),
    made = ItemIds.WEDDING_BANDS,
)

/** A ring or the bands made at the forge from [needs] and [price]: [makeRing] and [makeBands]. */
private fun GameState.forgeWork(actor: String, needs: Map<String, Long>, price: Long, made: String): Outcome {
    val player = player(actor)
    val t = tunables.relationships
    val m = tunables.mining
    val missing = needs.entries.firstOrNull { (id, n) -> player.inventory.count(id) < n }
    return when {
        player.clock < m.blacksmithOpens || player.clock.minutes + t.ringMakeMinutes > m.blacksmithCloses.minutes ->
            reject(Rejection.BlacksmithClosed)

        player.level(Skill.MINING) < t.ringMiningLevel -> reject(Rejection.SkillTooLow(Skill.MINING, t.ringMiningLevel))

        missing != null -> reject(Rejection.NotEnoughGoods(missing.key, player.inventory.count(missing.key)))

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(Cost(t.ringMakeMinutes, 0), actor) {
            val used = needs.entries.fold(it.inventory) { bag, (id, n) -> bag.take(id, n).first }
            it.copy(cash = it.cash - price, inventory = used.add(made, 1, date)).flow(MoneyFlow.JEWELRY, -price)
        }
    }
}

/**
 * [Action.OrderBands]: anyone orders the wedding bands from Ramon at the forge, [bandsOrderPrice] paid now
 * ([MoneyFlow.JEWELRY]), an errand; they are in the bag the next morning ([bandsOrderedOvernight]). One order at a time.
 */
internal fun GameState.orderBands(actor: String): Outcome {
    val player = player(actor)
    val price = bandsOrderPrice()
    val today = date.day
    return when {
        !tunables.blacksmithOpen(player.clock) -> reject(Rejection.BlacksmithClosed)

        player.bandsOrder != null -> reject(Rejection.BandsOrdered)

        player.cash < price -> reject(Rejection.NotEnoughCash(needed = price, available = player.cash))

        else -> spend(tunables.errandCost, actor) {
            it.copy(cash = it.cash - price, bandsOrder = today).flow(MoneyFlow.JEWELRY, -price)
        }
    }
}

/** The night: bands ordered from Ramon join the bag ([NightStep.OVERNIGHT_JOBS]) and the order is done. */
internal fun GameState.bandsOrderedOvernight(player: Player): Player {
    if (player.bandsOrder == null) return player
    return player.copy(inventory = player.inventory.add(ItemIds.WEDDING_BANDS, 1, date), bandsOrder = null)
}

/**
 * [Action.BreakUp]: ends dating or an engagement (CTL-901): [Player.partner] and [Player.engaged] cleared. Nothing is
 * lost: the friendship stays and the ring is not returned. No clock.
 */
internal fun GameState.breakUp(actor: String): Outcome {
    if (player(actor).partner == null) return reject(Rejection.NoPartner)
    return Outcome(updatePlayer(actor) { it.copy(partner = null, engaged = null) })
}
