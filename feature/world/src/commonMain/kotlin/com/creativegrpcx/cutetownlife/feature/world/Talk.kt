package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.ItemCategory
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.NORA
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Quality
import com.creativegrpcx.cutetownlife.core.sim.Weather
import com.creativegrpcx.cutetownlife.core.sim.cantGive
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.isCraftedJewelry
import com.creativegrpcx.cutetownlife.core.sim.stormWarnings
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pilarNewGenerationGreeting
import com.creativegrpcx.cutetownlife.core.ui.villagerLines

/**
 * What a gift just did, as the talk box shows it (D-703): their [reaction], the [emote] sprite that pops over their
 * head (the screen shows it for 1.5 s, once per [serial]; nothing when the atlas lacks it), and the hearts line:
 * [heartsChange] ("+0.8", "−1"; null when the gift changed nothing), green when [gain], else red.
 */
data class ReactionUi(
    val reaction: GiftReaction,
    val emote: String,
    val serial: Int,
    val heartsChange: String?,
    val gain: Boolean,
)

/** The emote sprite for a [GiftReaction] (our art: the speech bubbles of CTL-863). */
internal fun GiftReaction.emote(): String = when (this) {
    GiftReaction.LOVED -> "Emote/Love"
    GiftReaction.LIKED -> "Emote/Smile"
    GiftReaction.NEUTRAL -> "Emote/Flat"
    GiftReaction.DISLIKED -> "Emote/Frown"
}

/**
 * A change of [points] as a share of a heart (each [pointsPerHeart] points), one decimal, ".0" dropped, with a sign:
 * "+0.8", "+1", "−1" (the real minus sign). Null for no change.
 */
internal fun heartsChangeText(points: Int, pointsPerHeart: Int): String? {
    if (points == 0) return null
    val tenths = (kotlin.math.abs(points) * 10 + pointsPerHeart / 2) / pointsPerHeart
    val whole = tenths / 10
    val text = if (tenths % 10 == 0) "$whole" else "$whole.${tenths % 10}"
    return (if (points > 0) "+" else "−") + text
}

/**
 * The talk box (D-701) for any present villager: their [villagerId], [name], [role] and named [look] (the portrait),
 * the [hearts] ("2 of 10") with [heartProgress] to the next heart (0f..1f, full at the top), the [line], whether
 * [gift] is offered (not after today's gift), and the [shop] button's label ("Shop", Mel's "Menu") at a counter's
 * [counter], else null. After a gift, [reaction] says what happened. While the gift picker is open ([WorldUiState.gift])
 * the talk box stays set and the screen shows the picker over it. CTL-866 (D-903): [give] ("Give 5 kg tomato") comes
 * first while the player took a request of theirs and the bag holds its goods ([giveRequest] its id); after handing
 * them over, [done] says what it paid. CTL-896 (D-1302): [heart] offers a due heart event (the heart line and
 * **Spend time · 30 min**), and after one [spent] shows the hearts it gave.
 */
data class TalkUi(
    val villagerId: String,
    val name: String,
    val role: String,
    val look: String,
    val counter: Counter?,
    val hearts: String,
    val heartProgress: Float,
    val line: String,
    val gift: Boolean,
    val shop: String?,
    val reaction: ReactionUi? = null,
    val give: String? = null,
    val giveRequest: Int? = null,
    val done: RequestDoneUi? = null,
    val heart: HeartOfferUi? = null,
    val spent: SpentTimeUi? = null,
    /** CTL-900: true while this villager is the player's partner ("Dating" beside the hearts, role "Nurse · dating you"). */
    val dating: Boolean = false,
    /** CTL-900: the partner's **Date** button label (opens the date sheet); null for anyone else. */
    val date: String? = null,
    /**
     * CTL-904: what sits beside the hearts for a partner: "Dating", "Engaged" (the fiance(e)) or "Married" (the
     * spouse); null for anyone else.
     */
    val bond: String? = null,
    /** CTL-904: the fiance(e)'s **Wedding** button (opens the wedding sheet), beside Date; null for anyone else. */
    val wedding: String? = null,
    /** CTL-906: the moved-in spouse's **Chore** button (opens the chore sheet), in the Date slot; null for anyone else. */
    val chore: String? = null,
    /** CTL-908: Grandma Pilar's "Take Mochi home" while the pet stays with her (its own row); null otherwise. */
    val takeHome: String? = null,
    /** CTL-908: why **Take home** is Disabled ("Needs a pet treat"); null when it works. */
    val takeHomeBlocked: String? = null,
    /**
     * CTL-917: a child's picture (CTL-977c: their atlas look, `child-girl`, `teen-boy`..., or the crib for a baby)
     * drawn as the portrait instead of [look]; null for every villager.
     */
    val figure: String? = null,
    /** CTL-919: a child's or teen's **Teach** button (opens the teach sheet); null for anyone else. */
    val teach: String? = null,
    /** CTL-943: Nora's **Work** (no reporter job: opens the pitch); null for anyone else. */
    val work: String? = null,
    /** CTL-943: Nora's **Story** (a reporter: opens the story builder); null for anyone else. */
    val story: String? = null,
    /** CTL-943: while Nora's pitch is open, **Take the job** and **Not now** replace the box's buttons. */
    val pitch: PitchUi? = null,
    /** CTL-943: **Note it** when this villager is the witness of an open lead of yours (its own row). */
    val noteIt: String? = null,
    /** CTL-972: a young adult's **Future** (opens the choice card) until they choose; null for anyone else. */
    val future: String? = null,
)

/**
 * A heart scene just played (CTL-896): the hearts it gave ([heartsChange], "+0.6"; null for none) fill the bar, and
 * the `Emote/Love` bubble pops once per [serial].
 */
data class SpentTimeUi(val serial: Int, val heartsChange: String?)

/**
 * A request just finished in the talk box (CTL-866, D-903): the [pay] and [hearts] floats ("+₱300", "+1 heart") over
 * the requester, once per [serial], with the `Emote/Love` bubble.
 */
data class RequestDoneUi(val serial: Int, val pay: String, val hearts: String?)

/** The requester's line after a request is done. */
internal const val REQUEST_THANKS = "Just what I needed. Thank you!"

/**
 * The talk box for [villagerId] as [player] meets them, or null for a villager with no lines. The line is, in order:
 * the candidate's answer to an ask ([askLine], CTL-900), the thanks for a request just finished ([done]), the thank-you for the gift just given ([reaction]), the birthday
 * greeting, "again" after today's gift, at a
 * [counter] in its last [CLOSING_SOON_MINUTES] "We close at ...", a storm warning, a rainy day, else the clear greeting.
 */
internal fun GameState.talkUi(
    player: Player,
    villagerId: String,
    counter: Counter?,
    reaction: ReactionUi?,
    done: RequestDoneUi? = null,
    spent: SpentTimeUi? = null,
    askLine: String? = null,
    pitching: Boolean = false,
    /** CTL-974: Pilar's first talk after a retirement greets the new generation. */
    newGeneration: Boolean = false,
): TalkUi? {
    // CTL-917: a child of the house has their own talk box (Family.kt).
    if (player.family.children.any { it.id == villagerId }) return childTalkUi(player, villagerId, reaction, askLine)
    val villager = Roster.byId(villagerId) ?: return null
    val lines = villagerLines(villagerId) ?: return null
    val friend = player.friendshipWith(villagerId)
    val per = tunables.friendship.pointsPerHeart
    val closesIn = counter?.let { lastCall(it).minutes - player.clock.minutes }
    val partner = player.partner?.villagerId == villagerId
    val greeting = spouseLine(player, villagerId)
    val line = when {
        // CTL-943: Nora's pitch while it is open.
        pitching -> PITCH_LINE

        askLine != null -> askLine

        done != null -> REQUEST_THANKS

        reaction != null -> lines.reaction(reaction.reaction)

        newGeneration -> pilarNewGenerationGreeting(player.name, player.generation)

        villager.birthday.matches(date) -> lines.birthday

        friend.giftedOn == date.day -> lines.again

        closesIn != null && closesIn in 1..CLOSING_SOON_MINUTES ->
            "We close at ${lastCall(checkNotNull(counter))}. Quick, what do you need?"

        // The spouse greets you as family (CTL-906): core:ui's spouseGreeting for the day's weather.
        greeting != null -> greeting

        stormWarnings.any { it.landsOn > date } -> lines.storm

        weather == Weather.RAIN -> lines.rainy

        else -> lines.clear
    }
    val max = tunables.friendship.maxPoints
    val offer = giveOffer(player, villagerId)
    return TalkUi(
        villagerId = villagerId,
        name = villager.name,
        role = if (partner) "${villager.role} · dating you" else villager.role,
        look = villager.id,
        counter = counter,
        hearts = "${friend.hearts(tunables)} of ${max / per}",
        heartProgress = if (friend.points >= max) 1f else (friend.points % per).toFloat() / per,
        line = line,
        gift = friend.giftedOn != date.day,
        shop = counter?.let { if (it == Counter.EATERY) "Menu" else "Shop" },
        reaction = reaction,
        give = offer?.second,
        giveRequest = offer?.first,
        done = done,
        heart = heartOffer(player, villagerId),
        spent = spent,
        dating = partner,
        date = DATE_BUTTON.takeIf { partner },
        wedding = WEDDING_BUTTON.takeIf { player.engaged?.villagerId == villagerId },
        chore = CHORE_BUTTON.takeIf { player.canAskChoreOf(villagerId) },
        work = WORK_BUTTON.takeIf { villagerId == NORA && player.reporter == null },
        story = STORY_BUTTON.takeIf { villagerId == NORA && player.reporter != null },
        pitch = PitchUi().takeIf { pitching && villagerId == NORA && player.reporter == null },
        noteIt = noteItButton(player, villagerId),
        takeHome = player.takeHomeButton(villagerId),
        takeHomeBlocked = player.takeHomeBlocked().takeIf { player.takeHomeButton(villagerId) != null },
        bond = when {
            player.spouse?.villagerId == villagerId -> BOND_MARRIED
            player.engaged?.villagerId == villagerId -> BOND_ENGAGED
            partner -> BOND_DATING
            else -> null
        },
    )
}

/** The hearts row's words for a partner (CTL-900, CTL-904). */
internal const val BOND_DATING = "Dating"
internal const val BOND_ENGAGED = "Engaged"
internal const val BOND_MARRIED = "Married"

/** The partner's button in the talk box (CTL-900). */
internal const val DATE_BUTTON = "Date"

/** The gift picker's tabs (D-703: the bag's, as the grid sorts what is held). */
enum class GiftTab(val label: String) {
    /** Crops, eggs, meat and fish (and any crafted good or ready-made gift). */
    Goods("Goods"),

    /** Mel's dishes, the festival snacks and the whole roast pig (CTL-931). */
    Food("Food"),

    /** What the quarry gives: stone, ores, bars, gems; and the forge's crafted jewelry (CTL-970). */
    Mining("Mining"),

    /** Tools, bait and mining gear: shown, never given. */
    Tools("Tools"),
    ;

    internal fun holds(category: ItemCategory, itemId: String? = null): Boolean = when {
        itemId != null && isCraftedJewelry(itemId) -> this == Mining
        else -> byCategory(category)
    }

    private fun byCategory(category: ItemCategory): Boolean = when (category) {
        ItemCategory.DISH, ItemCategory.SNACK, ItemCategory.ROAST -> this == Food
        ItemCategory.MINED -> this == Mining
        ItemCategory.TOOL -> this == Tools
        else -> this == Goods
    }
}

/** One item of one [quality] the bag holds ([count]), a cell in the picker; [enabled] false for what can't be given. */
data class GiftCell(val itemId: String, val quality: Quality, val name: String, val count: Long, val enabled: Boolean)

/**
 * The gift picker (D-703), "A gift for <name>": the [tab]'s [cells], the [selected] one (null when the tab is empty
 * or holds nothing giftable), the birthday [banner] ("Her birthday today: a gift counts double"), the [seen] line for
 * the selected item ("Loved last time"; null when never seen), and why the tab is [empty].
 */
data class GiftPicker(
    val villagerId: String,
    val title: String,
    val tab: GiftTab,
    val cells: List<GiftCell>,
    val selected: GiftCell?,
    val banner: String?,
    val seen: String?,
    val empty: String?,
) {
    /** Give works on a selected cell that can be given. */
    val canGive: Boolean get() = selected?.enabled == true
}

/** What a reaction seen before reads as under the selected cell. */
internal fun GiftReaction.seenLine(): String = when (this) {
    GiftReaction.LOVED -> "Loved last time"
    GiftReaction.LIKED -> "Liked last time"
    GiftReaction.NEUTRAL -> "Just a thank-you last time"
    GiftReaction.DISLIKED -> "Disliked last time"
}

/**
 * The picker for [villagerId] on [tab], with the item [selected] as (item id, quality) as the player chose it (null,
 * or not in this tab: the first giftable cell). Null for a villager with no lines.
 */
internal fun GameState.giftPicker(
    player: Player,
    villagerId: String,
    tab: GiftTab,
    selected: Pair<String, Quality>?,
): GiftPicker? {
    val child = player.family.children.firstOrNull { it.id == villagerId }
    val villager = Roster.byId(villagerId)
    val lines = villagerLines(villagerId)
    if (child == null && (villager == null || lines == null)) return null
    val cells = Catalog.all.filter { tab.holds(it.category, it.id) }.flatMap { item ->
        val held = player.inventory.batches[item.id].orEmpty()
        Quality.entries.mapNotNull { quality ->
            val count = held.filter { it.quality == quality }.sumOf { it.quantity }
            if (count > 0) GiftCell(item.id, quality, itemName(item.id), count, enabled = !cantGive(item.id)) else null
        }
    }
    val chosen = cells.firstOrNull { it.itemId == selected?.first && it.quality == selected.second }
        ?: cells.firstOrNull { it.enabled }
    return GiftPicker(
        villagerId = villagerId,
        title = "A gift for ${child?.name ?: villager?.name}",
        tab = tab,
        cells = cells,
        selected = chosen,
        banner = when {
            child != null && child.isBirthday(date) ->
                "${child.pronoun.possessive.replaceFirstChar { it.uppercase() }} birthday today: a gift counts double"

            villager != null && lines != null && villager.birthday.matches(date) ->
                "${lines.possessive} birthday today: a gift counts double"

            else -> null
        },
        seen = chosen?.let { player.friendshipWith(villagerId).seen[it.itemId]?.seenLine() },
        empty = if (cells.isEmpty()) "Nothing here in your bag." else null,
    )
}
