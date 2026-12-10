package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Villager
import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.catalog.ItemIds
import kotlinx.serialization.Serializable

/**
 * Friendship's numbers ([Tunables.friendship], design doc "Friendship numbers", CTL-862): [pointsPerHeart] points
 * make a heart, up to [maxPoints] (10 hearts); the day's first talk gives [talk]; a gift its reaction's points
 * ([loved], [liked], [neutral], [disliked]), positive ones × [birthdayPercent] on the villager's birthday; a finished
 * request ([request], CTL-865) and a contest entry ([contest], CTL-867) give their own. No decay.
 */
@Serializable
data class FriendshipTunables(
    val pointsPerHeart: Int = 100,
    val maxPoints: Int = 1_000,
    val talk: Int = 20,
    val loved: Int = 80,
    val liked: Int = 45,
    val neutral: Int = 20,
    val disliked: Int = -100,
    val birthdayPercent: Int = 200,
    val request: Int = 100,
    val contest: Int = 100,
) {
    /** The points a gift of [reaction] gives, before the birthday. */
    fun pointsFor(reaction: GiftReaction): Int = when (reaction) {
        GiftReaction.LOVED -> loved
        GiftReaction.LIKED -> liked
        GiftReaction.NEUTRAL -> neutral
        GiftReaction.DISLIKED -> disliked
    }
}

/** How a villager takes a gift (D-703). */
@Serializable
enum class GiftReaction { LOVED, LIKED, NEUTRAL, DISLIKED }

/** One line of a villager's tastes: one catalog item, every item of a category, or any crop of GOLD quality (Mel). */
sealed interface Taste {
    /** The catalog item [itemId]. */
    data class Item(val itemId: String) : Taste

    /** Every item of [category]. */
    data class Category(val category: ItemCategory) : Taste

    /** Any crop of [Quality.GOLD] (Mel's rule). */
    data object GoldCrop : Taste

    /** Whether one [itemId] of [quality] is this taste. */
    fun matches(itemId: String, quality: Quality): Boolean = when (this) {
        is Item -> itemId == this.itemId
        is Category -> Catalog.item(itemId).category == category
        GoldCrop -> quality == Quality.GOLD && Catalog.item(itemId).category == ItemCategory.CROP
    }
}

/**
 * What a villager [loves], [likes] and [dislikes] (sprint 9's roster; goods the doc names that don't exist yet have
 * stand-ins). Anything not listed is neutral; loved beats liked, disliked beats liked.
 */
data class Tastes(
    val loves: List<Taste> = emptyList(),
    val likes: List<Taste> = emptyList(),
    val dislikes: List<Taste> = emptyList(),
)

/** Every villager's tastes (CTL-862), by villager id; a villager not listed likes nothing in particular. */
object VillagerTastes {
    private fun items(vararg ids: String): List<Taste> = ids.map { Taste.Item(it) }

    private fun every(category: ItemCategory): Taste = Taste.Category(category)

    /** The tastes by villager id. */
    val BY_ID: Map<String, Tastes> = mapOf(
        // CTL-924: the sweet rice cake is here; rice, its stand-in, became a like. CTL-963: jade is here; amethyst, its
        // stand-in, became a like.
        "pilar" to Tastes(
            loves = items(ItemIds.JADE, ItemIds.SWEET_RICE_CAKE, ItemIds.JADE_CHARM),
            likes = items(ItemIds.RICE, ItemIds.AMETHYST) + every(ItemCategory.DISH),
        ),
        "teddy" to Tastes(
            loves = items(ItemIds.IRON_BAR),
            likes = items(ItemIds.STONE, ItemIds.GRAVEL, ItemIds.CLAY, ItemIds.COPPER_BAR, ItemIds.SILVER_BAR),
            dislikes = listOf(every(ItemCategory.FISH)),
        ),
        // The fruit shake stands in for cold drinks.
        "rudy" to Tastes(loves = items(ItemIds.FRUIT_SHAKE), likes = listOf(every(ItemCategory.CROP))),
        "carmen" to Tastes(loves = items(ItemIds.FRUIT_SHAKE), likes = items(ItemIds.EGG, ItemIds.CORN)),
        "mel" to Tastes(
            loves = listOf(Taste.GoldCrop) + items(ItemIds.WHOLE_ROAST_PIG),
            likes = listOf(every(ItemCategory.DISH)) + items(ItemIds.EGG, ItemIds.CHICKEN_MEAT, ItemIds.PORK),
            dislikes = items(ItemIds.CLAY),
        ),
        // CTL-928: the gold bar is here; the silver bar, its stand-in, became a like. CTL-963: gold ore a like too.
        // CTL-969: the ruby ring too.
        "ramon" to Tastes(
            loves = items(ItemIds.GOLD_BAR, ItemIds.RUBY_RING),
            likes = items(
                ItemIds.SILVER_BAR,
                ItemIds.GOLD_ORE,
                ItemIds.COPPER_ORE,
                ItemIds.IRON_ORE,
                ItemIds.SILVER_ORE,
                ItemIds.COAL,
                ItemIds.COPPER_BAR,
                ItemIds.IRON_BAR,
            ),
        ),
        "joel" to Tastes(
            loves = items(ItemIds.GRILLED_FISH),
            likes = items(ItemIds.SILVER_ORE, ItemIds.QUARTZ, ItemIds.AMETHYST),
            dislikes = items(ItemIds.PUMPKIN),
        ),
        // CTL-920: the last seven, the roster's loves and dislikes and the PO's likes (DECISIONS 2026-12-09). The fruit
        // shake for coffee and mango; amethyst and quartz stood in for Iris's fossils and old books until CTL-963 (now
        // likes); Rosa's "junk ore" is the raw ore, Lita's fried food fried egg rice and pork barbecue. CTL-924: Rosa
        // loves the sweet rice cake and keeps bibingka, its stand-in, as a like; Tomas dislikes it (sweet), Joy likes it.
        "rosa" to Tastes(
            loves = items(ItemIds.SWEET_RICE_CAKE, ItemIds.SILVER_NECKLACE),
            likes = items(ItemIds.BIBINGKA, ItemIds.RICE) + every(ItemCategory.DISH),
            dislikes = items(ItemIds.COPPER_ORE, ItemIds.IRON_ORE, ItemIds.COAL),
        ),
        "ben" to Tastes(
            loves = items(ItemIds.BRAISED_PORK, ItemIds.FRUIT_SHAKE, ItemIds.WHOLE_ROAST_PIG),
            likes = items(ItemIds.PORK, ItemIds.PORK_BBQ),
            dislikes = items(ItemIds.PUMPKIN),
        ),
        "lita" to Tastes(
            loves = items(ItemIds.CHICKEN_SOUP),
            likes = items(ItemIds.VEGETABLE_STEW, ItemIds.GRILLED_FISH, ItemIds.EGG),
            dislikes = items(ItemIds.FRIED_EGG_RICE, ItemIds.PORK_BBQ),
        ),
        // "Anything sweet": every snack, which wins over DEFAULT_LIKES (dislikes come first).
        "tomas" to Tastes(
            loves = items(ItemIds.GRILLED_FISH),
            likes = listOf(every(ItemCategory.FISH)) + items(ItemIds.PORK),
            dislikes = listOf(every(ItemCategory.SNACK)) + items(ItemIds.SWEET_RICE_CAKE),
        ),
        "iris" to Tastes(
            loves = items(ItemIds.SHELL_FOSSIL, ItemIds.FERN_FOSSIL),
            likes = items(ItemIds.AMETHYST, ItemIds.QUARTZ) + every(ItemCategory.DISH),
        ),
        "joy" to Tastes(
            loves = items(ItemIds.FRUIT_SHAKE),
            likes = listOf(every(ItemCategory.SNACK)) + items(ItemIds.EGG, ItemIds.SWEET_RICE_CAKE),
            dislikes = items(ItemIds.COAL),
        ),
        "nora" to Tastes(
            loves = items(ItemIds.FRUIT_SHAKE),
            likes = listOf(every(ItemCategory.DISH), every(ItemCategory.SNACK)),
        ),
        // CTL-897: the six romance candidates, the roster's loves and dislikes and the PO's likes (DECISIONS
        // 2026-12-08). Wood comes later (Dante loves nothing yet); the fruit shake stands in for coffee, corn for flour.
        // CTL-963: Mika's jade is here; amethyst, its stand-in, became a like.
        "dante" to Tastes(
            likes = items(ItemIds.STONE, ItemIds.CLAY, ItemIds.IRON_BAR) + every(ItemCategory.DISH),
            dislikes = listOf(every(ItemCategory.FISH)),
        ),
        "ivy" to Tastes(
            loves = items(ItemIds.CHICKEN_SOUP, ItemIds.RUBY, ItemIds.RUBY_RING),
            likes = listOf(every(ItemCategory.DISH)) + items(ItemIds.EGG),
            dislikes = items(ItemIds.COAL),
        ),
        "paolo" to Tastes(
            loves = items(ItemIds.FRUIT_SHAKE),
            likes = listOf(every(ItemCategory.SNACK)) + items(ItemIds.BRAISED_PORK),
            dislikes = items(ItemIds.CLAY),
        ),
        "celine" to Tastes(
            loves = items(ItemIds.EGG, ItemIds.RUBY, ItemIds.RUBY_RING),
            likes = items(ItemIds.RICE, ItemIds.CORN) + every(ItemCategory.SNACK),
            dislikes = listOf(every(ItemCategory.FISH)),
        ),
        "raf" to Tastes(
            loves = items(ItemIds.GRILLED_FISH),
            likes = listOf(every(ItemCategory.FISH)) + items(ItemIds.PORK),
            dislikes = items(ItemIds.CLAY),
        ),
        "mika" to Tastes(
            loves = items(ItemIds.JADE, ItemIds.JADE_CHARM),
            likes = items(ItemIds.AMETHYST, ItemIds.QUARTZ) + every(ItemCategory.SNACK),
            dislikes = items(ItemIds.COAL),
        ),
    )

    /**
     * A child's tastes (CTL-915): loves halo-halo and bibingka, likes every snack and dish, dislikes every mined good
     * (ore, bars' ore, stone).
     */
    val CHILD: Tastes = Tastes(
        loves = items(ItemIds.HALO_HALO, ItemIds.BIBINGKA),
        likes = listOf(every(ItemCategory.SNACK), every(ItemCategory.DISH)),
        dislikes = listOf(every(ItemCategory.MINED)),
    )

    /**
     * What every villager likes unless their own tastes love or dislike it: festival snacks (CTL-889) and the sweet
     * rice cake, the design doc's "festival favorite" (CTL-924); the jeweler's gold bars and rubies (CTL-928); the whole
     * roast pig (CTL-930; Ben and Mel love it); jade (CTL-963; Pilar and Mika love it); the crafted jewelry (CTL-969;
     * a few love a piece, a child is neutral to it).
     */
    val DEFAULT_LIKES: List<Taste> = listOf(every(ItemCategory.SNACK)) +
        items(ItemIds.SWEET_RICE_CAKE, ItemIds.GOLD_BAR, ItemIds.RUBY, ItemIds.WHOLE_ROAST_PIG, ItemIds.JADE) +
        items(*CRAFTED_JEWELRY.toTypedArray())

    /** [villagerId]'s tastes; none for a villager not listed. */
    fun of(villagerId: String): Tastes = BY_ID[villagerId] ?: Tastes()
}

/**
 * How [villager] takes one [itemId] of [quality]: their own loves first (CTL-969), then jewelry is loved by a
 * romance candidate and liked by the rest (CTL-899); else disliked, then liked (their own, then
 * [VillagerTastes.DEFAULT_LIKES]), else neutral.
 */
fun reactionTo(villager: Villager, itemId: String, quality: Quality = Quality.NORMAL): GiftReaction =
    // CTL-899: jewelry is loved by the romance candidates and liked by everyone else.
    reactionTo(VillagerTastes.of(villager.id), itemId, quality, jewelryLoved = isRomanceCandidate(villager.id))

/**
 * How a child takes one [itemId] of [quality] (CTL-915): [VillagerTastes.CHILD]; jewelry is liked, but crafted jewelry
 * leaves a child neutral (CTL-969).
 */
fun childReactionTo(itemId: String, quality: Quality = Quality.NORMAL): GiftReaction = if (isCraftedJewelry(itemId)) {
    GiftReaction.NEUTRAL
} else {
    reactionTo(VillagerTastes.CHILD, itemId, quality, jewelryLoved = false)
}

private fun reactionTo(tastes: Tastes, itemId: String, quality: Quality, jewelryLoved: Boolean): GiftReaction = when {
    // CTL-969: a villager's own love wins over the jewelry rule (Pilar's, Ramon's and Rosa's crafted pieces).
    tastes.loves.any { it.matches(itemId, quality) } -> GiftReaction.LOVED

    isJewelry(itemId) -> if (jewelryLoved) GiftReaction.LOVED else GiftReaction.LIKED

    tastes.dislikes.any { it.matches(itemId, quality) } -> GiftReaction.DISLIKED

    tastes.likes.any { it.matches(itemId, quality) } -> GiftReaction.LIKED

    VillagerTastes.DEFAULT_LIKES.any { it.matches(itemId, quality) } -> GiftReaction.LIKED

    else -> GiftReaction.NEUTRAL
}

/** True for what can't be a gift: tools, bait and mining gear ([ItemCategory.TOOL]). */
fun cantGive(itemId: String): Boolean = Catalog.item(itemId).category == ItemCategory.TOOL

/**
 * A player's friendship with one villager (CTL-862): [points] 0..[FriendshipTunables.maxPoints], [met] once they
 * talked or gave a gift, the day ([com.creativegrpcx.cutetownlife.core.model.GameDate.day]) of the last talk
 * ([talkedOn]) and gift ([giftedOn]), [seen]: per item id, the reaction this player last saw, and
 * [heartEventsSeen]: the heart events' thresholds (hearts) this player has seen with them (CTL-894), and [married]
 * once this player married them (CTL-902).
 */
@Serializable
data class Friendship(
    val points: Int = 0,
    val met: Boolean = false,
    val talkedOn: Int? = null,
    val giftedOn: Int? = null,
    val seen: Map<String, GiftReaction> = emptyMap(),
    val heartEventsSeen: Set<Int> = emptySet(),
    val married: Boolean = false,
) {
    /** Whole hearts: [points] / [FriendshipTunables.pointsPerHeart]. */
    fun hearts(t: Tunables): Int = points / t.friendship.pointsPerHeart
}

/** [villagerId]'s friendship with this player; a fresh one when they never met. */
fun Player.friendshipWith(villagerId: String): Friendship = friendship[villagerId] ?: Friendship()

/**
 * What a gift did (CTL-862, [Outcome.gift]): [villagerId]'s [reaction] to [itemId], the points it changed by
 * ([pointsChange], after the clamp), whole hearts [heartsBefore] and [heartsAfter], whether it was their
 * [birthday], whether it asked them out and they said yes ([askedOut], CTL-899) and whether it was a courting gift to
 * the partner ([courting]) and whether it was a ring that proposed ([proposed], CTL-901: always a yes).
 */
@Serializable
data class GiftResult(
    val villagerId: String,
    val itemId: String,
    val reaction: GiftReaction,
    val pointsChange: Int,
    val heartsBefore: Int,
    val heartsAfter: Int,
    val birthday: Boolean,
    val askedOut: Boolean = false,
    val courting: Boolean = false,
    val proposed: Boolean = false,
)

/** The villager [villagerId] when they stand in the world, else null (unknown or not [Villager.present]). */
internal fun presentVillager(villagerId: String): Villager? = Villagers.byId(villagerId)?.takeIf { it.present }

/**
 * The day's talk with the player's child [childId] (CTL-915; CTL-918's [Action.Teach] counts as it): met, and the
 * day's first gives [FamilyTunables.childTalkPoints].
 */
internal fun Player.talkedWithChild(t: Tunables, childId: String, day: Int): Player {
    val before = friendshipWith(childId)
    val gain = if (before.talkedOn == day) 0 else t.family.childTalkPoints
    val after = before.copy(
        points = (before.points + gain).coerceIn(0, t.friendship.maxPoints),
        met = true,
        talkedOn = day,
    )
    return copy(friendship = friendship + (childId to after))
}

/** [Action.Talk]: [villagerId] met; the day's first talk gives [FriendshipTunables.talk] points. No clock. */
internal fun GameState.talk(actor: String, villagerId: String): Outcome {
    // CTL-915: one of the player's own children; the day's first talk gives FamilyTunables.childTalkPoints.
    val child = player(actor).family.children.firstOrNull { it.id == villagerId }
    if (child != null) {
        // CTL-971: not once they have moved out.
        if (child.movedOut) return reject(Rejection.MovedOut(villagerId))
        // CTL-918: not while they are at school.
        if (child.atSchool(date, player(actor).clock, tunables.family)) {
            return reject(Rejection.AtSchool(villagerId, tunables.family.schoolEnds))
        }
        return Outcome(updatePlayer(actor) { it.talkedWithChild(tunables, villagerId, date.day) })
    }
    presentVillager(villagerId) ?: return reject(Rejection.NotHere(villagerId))
    val today = date.day
    return Outcome(
        updatePlayer(actor) { player ->
            val before = player.friendshipWith(villagerId)
            val gain = if (before.talkedOn == today) 0 else tunables.friendship.talk
            val after = before.copy(points = clampPoints(before.points + gain), met = true, talkedOn = today)
            player.copy(friendship = player.friendship + (villagerId to after))
        },
    )
}

/**
 * [Action.GiveGift]: one [itemId] of [quality] from the bag (the oldest such batch) to [villagerId], once a villager
 * a day; their reaction's points (× [FriendshipTunables.birthdayPercent] on their birthday when positive), clamped.
 * No clock or stamina. CTL-899: jewelry to a romance candidate at [RelationshipTunables.askOutHearts] hearts asks them
 * out ([isAskingOut]): yes makes them the [Player.partner]; a kind no ([askOutRefusal]) is a refusal, so nothing is
 * taken or counted. Jewelry to the partner gives [RelationshipTunables.courtingGiftPercent] of its points.
 * CTL-901: a ring to the partner at [RelationshipTunables.proposeHearts] hearts proposes ([isProposing]): always yes,
 * [Player.engaged] set; the ring is taken and its courting points apply.
 */
internal fun GameState.giveGift(actor: String, villagerId: String, itemId: String, quality: Quality): Outcome {
    val player = player(actor)
    val child = player.family.children.firstOrNull { it.id == villagerId }
    // CTL-971: not once they have moved out.
    if (child != null && child.movedOut) return reject(Rejection.MovedOut(villagerId))
    // CTL-915: a baby takes no gifts; a child takes them like a villager, by their own tastes, never courting.
    if (child != null && child.stage(date) == FamilyStage.BABY) return reject(Rejection.TooYoung(villagerId))
    // CTL-918: not while they are at school.
    if (child != null && child.atSchool(date, player.clock, tunables.family)) {
        return reject(Rejection.AtSchool(villagerId, tunables.family.schoolEnds))
    }
    val villager = if (child !=
        null
    ) {
        null
    } else {
        presentVillager(villagerId) ?: return reject(Rejection.NotHere(villagerId))
    }
    val before = player.friendshipWith(villagerId)
    val held = player.inventory.batches[itemId].orEmpty().filter { it.quality == quality }.sumOf { it.quantity }
    return when {
        before.giftedOn == date.day -> reject(Rejection.AlreadyGifted(villagerId))

        Catalog.all.none { it.id == itemId } || cantGive(itemId) -> reject(Rejection.CantGive(itemId))

        held < 1 -> reject(Rejection.NotInBag(itemId, quality))

        else -> {
            val askedOut = villager != null && isAskingOut(actor, villagerId, itemId)
            if (askedOut) askOutRefusal(actor, villagerId)?.let { return reject(it) }
            val courting = isJewelry(itemId) && player.partner?.villagerId == villagerId
            val proposed = villager != null && isProposing(actor, villagerId, itemId)
            val reaction = if (villager !=
                null
            ) {
                reactionTo(villager, itemId, quality)
            } else {
                childReactionTo(itemId, quality)
            }
            val birthday = villager?.birthday?.matches(date) ?: child!!.isBirthday(date)
            val base = tunables.friendship.pointsFor(reaction)
            val birthdayPoints = if (birthday && base > 0) base * tunables.friendship.birthdayPercent / 100 else base
            val points = if (courting && birthdayPoints > 0) {
                birthdayPoints * tunables.relationships.courtingGiftPercent / 100
            } else {
                birthdayPoints
            }
            val today = date
            val after = before.copy(
                points = clampPoints(before.points + points),
                met = true,
                giftedOn = date.day,
                seen = before.seen + (itemId to reaction),
            )
            val state = updatePlayer(actor) {
                it.copy(
                    inventory = it.inventory.takeOfQuality(itemId, quality, 1),
                    friendship = it.friendship + (villagerId to after),
                    partner = if (askedOut) Partner(villagerId, since = today) else it.partner,
                    engaged = if (proposed) {
                        Engagement(villagerId, RingTier.of(itemId)!!, since = today)
                    } else {
                        it.engaged
                    },
                )
            }
            Outcome(
                state,
                gift = GiftResult(
                    villagerId = villagerId,
                    itemId = itemId,
                    reaction = reaction,
                    pointsChange = after.points - before.points,
                    heartsBefore = before.hearts(tunables),
                    heartsAfter = after.hearts(tunables),
                    birthday = birthday,
                    askedOut = askedOut,
                    courting = courting,
                    proposed = proposed,
                ),
            )
        }
    }
}

private fun GameState.clampPoints(points: Int): Int = points.coerceIn(0, tunables.friendship.maxPoints)

/** Takes [quantity] units of [itemId] of [quality] only, oldest of those first; callers checked they are held. */
internal fun Inventory.takeOfQuality(itemId: String, quality: Quality, quantity: Long): Inventory {
    val (ofQuality, others) = batches[itemId].orEmpty().partition { it.quality == quality }
    val (left, _) = splitOldest(ofQuality, quantity)
    return Inventory(batches - itemId).addAll(itemId, others + left)
}
