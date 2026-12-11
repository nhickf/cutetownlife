package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.SeasonDay
import com.creativegrpcx.cutetownlife.core.model.Villager
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.Friendship
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rank
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.caughtOut
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.ui.WONT_RUN_AGAIN
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.label
import com.creativegrpcx.cutetownlife.core.ui.title

/** The People app's tabs (CTL-864, D-704): everyone met, the shopkeepers, and the AI neighbours (later). */
enum class PeopleTab(val label: String) {
    All("All"),
    Shops("Shops"),
    AI("AI"),
}

/**
 * A met villager's row in the People app: the portrait [look], [name], [role], [birthday] ("Rainy 11"), the [hearts]
 * ("4 of 10", the level) and [heartProgress] to the next heart (0f..1f, full at the top).
 */
data class PersonRow(
    val villagerId: String,
    val name: String,
    val role: String,
    val look: String,
    val birthday: String,
    val hearts: String,
    val heartProgress: Float,
    /**
     * The bond line (CTL-900, CTL-904): "Married · since Rainy 12" for the spouse, "Engaged" for the fiance(e), "Dating
     * you" for the partner, else null.
     */
    val dating: String? = null,
)

/** A heart event's row on a profile (D-704, CTL-896): at [hearts] hearts, "Seen", "Next" or locked "At 6 hearts". */
data class HeartEventRow(val hearts: Int, val title: String, val status: String)

/**
 * A villager's profile (D-704): the [row]'s portrait, role, hearts and birthday; the gifts this player has seen them
 * take ([loved], [liked], [disliked], item names; [giftsEmpty] while none), [giftToday] ("Gift given today" or "No
 * gift today"); [day] where they stand and when today ("At the Hardware Store, 8:00 to 12:00") from
 * [THEIR_DAY_HEARTS] hearts, else [dayLocked]; the [heartEvents] (seen, next, locked; CTL-896).
 */
data class PersonProfile(
    val row: PersonRow,
    val loved: List<String>,
    val liked: List<String>,
    val disliked: List<String>,
    val giftsEmpty: String?,
    val giftToday: String,
    val day: List<String>,
    val dayLocked: String?,
    val heartEvents: List<HeartEventRow>,
    /** The partner's lines (CTL-900): "Dating you · since Rainy 4", "Last date: Rainy 9" or "No date yet". */
    val datingLines: List<String> = emptyList(),
    /** CTL-904: the **Break up** button's label for the dating or engaged partner, else null. */
    val breakUp: String? = null,
    /** CTL-906: the **Separate** button's label for the spouse, else null. */
    val separate: String? = null,
    /** CTL-961: "Won't run again" for an AI official the hearings caught twice (caughtOut), else null. */
    val caught: String? = null,
)

/** The People app (CTL-864): the [tab]'s [rows] (met villagers only), why it is [empty], or a profile [open] over it. */
data class PhonePeople(
    val tab: PeopleTab,
    val rows: List<PersonRow>,
    val empty: String?,
    val open: PersonProfile?,
    /** CTL-908: the **Family** group above the All tab's list: the spouse, then the pet; empty with neither. */
    val family: List<FamilyRowUi> = emptyList(),
    /** CTL-917: a child's profile over the list (their row in the Family group opened); null otherwise. */
    val child: ChildProfile? = null,
    /**
     * CTL-968: the player's own line on the All tab, "You · Village Watch" while they hold a post; CTL-994 adds the
     * rank past Newcomer, "You · Known at the Market · Village Watch"; else null.
     */
    val you: String? = null,
) {
    /** True while a profile (a villager's or a child's) is open over the list: Back goes to the list first. */
    val isOpen: Boolean get() = open != null || child != null
}

internal const val PEOPLE_EMPTY = "Talk to people to meet them."
internal const val PEOPLE_AI_LATER = "AI neighbours come later."
internal const val THEIR_DAY_LOCKED = "Get to know them better to learn their day."
internal const val NO_GIFTS_SEEN = "Give them something to learn what they like."
internal const val GIFT_GIVEN_TODAY = "Gift given today"
internal const val NO_GIFT_TODAY = "No gift today"

/** The hearts from which a profile shows the villager's day (D-704). */
internal const val THEIR_DAY_HEARTS = 2

/**
 * The villagers who keep a shop or a counter, for the Shops tab: the market, the Hardware Store, the cooperative,
 * the eatery, the forge and the junkshop (Grandma Pilar minds the chapel, not a shop).
 */
internal val SHOPKEEPERS = setOf("rudy", "teddy", "carmen", "mel", "ramon", "joel")

/** "Rainy 11": a birthday as the game writes a day. */
internal val SeasonDay.label: String get() = "${season.label} $day"

/** The hearts line ("4 of 10") and the bar to the next heart, as the talk box shows them. */
internal fun Friendship.heartsLine(t: Tunables): Pair<String, Float> {
    val per = t.friendship.pointsPerHeart
    val max = t.friendship.maxPoints
    val progress = if (points >= max) 1f else (points % per).toFloat() / per
    return "${hearts(t)} of ${max / per}" to progress
}

private fun GameState.personRow(player: Player, villager: Villager): PersonRow {
    val (hearts, progress) = player.friendshipWith(villager.id).heartsLine(tunables)
    return PersonRow(
        villagerId = villager.id,
        name = villager.name,
        role = roleWithOffice(villager.id, villager.role),
        look = villager.id,
        birthday = villager.birthday.label,
        hearts = hearts,
        heartProgress = progress,
        dating = bondLine(player, villager),
    )
}

/** The People app's partner lines (CTL-900, D-1302). */
internal const val DATING_YOU = "Dating you"

/** The player's own line (CTL-968, CTL-994): the rank past Newcomer and the post, or null with neither. */
private fun youLine(player: Player): String? {
    val parts = listOfNotNull(player.rank.takeIf { it > Rank.NEWCOMER }?.title(), player.post?.title)
    return if (parts.isEmpty()) null else (listOf("You") + parts).joinToString(" · ")
}
internal const val NO_DATE_YET = "No date yet"

/** The People app's married and engaged words (CTL-904). */
internal const val ENGAGED = "Engaged"

/** The row's bond line: the spouse first, then the fiance(e), then the partner. */
private fun bondLine(player: Player, villager: Villager): String? = when {
    player.spouse?.villagerId == villager.id -> "Married · since ${player.spouse?.since?.dayLabel}"
    player.engaged?.villagerId == villager.id -> ENGAGED
    player.partner?.villagerId == villager.id -> DATING_YOU
    else -> null
}

/** [villager]'s lines when they are [player]'s spouse, fiance(e) or partner: since when, and the last date. */
private fun datingLines(player: Player, villager: Villager): List<String> {
    player.spouse?.takeIf {
        it.villagerId == villager.id
    }?.let { return listOf("Married · since ${it.since.dayLabel}", it.profileChoreLine()) }
    val partner = player.partner?.takeIf { it.villagerId == villager.id } ?: return emptyList()
    val engaged = player.engaged?.takeIf { it.villagerId == villager.id }
    return listOf(
        if (engaged !=
            null
        ) {
            "$ENGAGED · since ${engaged.since.dayLabel}"
        } else {
            "$DATING_YOU · since ${partner.since.dayLabel}"
        },
        partner.lastDate?.let { "Last date: ${it.dayLabel}" } ?: NO_DATE_YET,
    )
}

/**
 * Where [villagerId] stands today and when, a line a stop away from home ([scheduleOf] for today's [dayKind]):
 * "At the Hardware Store, 8:00 to 12:00"; the day's last stop "from 17:00". Empty for one with no schedule.
 */
internal fun GameState.theirDay(villagerId: String): List<String> {
    val stops = scheduleOf(villagerId, dayKind()) ?: return emptyList()
    return stops.mapIndexedNotNull { index, stop ->
        if (stop.haunt == Haunt.HOME) return@mapIndexedNotNull null
        val place = "At ${stop.haunt.dest.label}"
        val next = stops.getOrNull(index + 1)
        if (next != null) "$place, ${stop.at.short()} to ${next.at.short()}" else "$place, from ${stop.at.short()}"
    }
}

/** [player]'s profile of [villager] (met or not; the list only offers met ones). */
internal fun GameState.personProfile(player: Player, villager: Villager): PersonProfile {
    val friend = player.friendshipWith(villager.id)
    fun seen(reaction: GiftReaction) = friend.seen.filterValues { it == reaction }.keys.map { itemName(it) }.sorted()
    val loved = seen(GiftReaction.LOVED)
    val liked = seen(GiftReaction.LIKED)
    val disliked = seen(GiftReaction.DISLIKED)
    val knows = friend.hearts(tunables) >= THEIR_DAY_HEARTS
    return PersonProfile(
        row = personRow(player, villager),
        loved = loved,
        liked = liked,
        disliked = disliked,
        giftsEmpty = NO_GIFTS_SEEN.takeIf { loved.isEmpty() && liked.isEmpty() && disliked.isEmpty() },
        giftToday = if (friend.giftedOn == date.day) GIFT_GIVEN_TODAY else NO_GIFT_TODAY,
        day = if (knows) theirDay(villager.id) else emptyList(),
        dayLocked = THEIR_DAY_LOCKED.takeIf { !knows },
        heartEvents = heartEventRows(player, villager.id),
        datingLines = datingLines(player, villager),
        breakUp = BREAK_UP.takeIf { player.canBreakUpWith(villager.id) },
        separate = SEPARATE.takeIf { player.spouse?.villagerId == villager.id },
        caught = WONT_RUN_AGAIN.takeIf { caughtOut(Holder.Villager(villager.id)) },
    )
}

/**
 * The People app for [player] on [tab], with the met villager [open]'s profile over the list (an unmet or unknown
 * id shows the list). Rows only for met villagers, in the roster's order; the AI tab is empty until neighbours show.
 */
internal fun GameState.phonePeople(player: Player, tab: PeopleTab, open: String?): PhonePeople {
    // The spouse first (CTL-904), then the partner (CTL-900), then the roster's order.
    val met = Roster.ALL.filter { player.friendshipWith(it.id).met }
        .sortedBy {
            when (it.id) {
                player.spouse?.villagerId -> 0
                player.partner?.villagerId -> 1
                else -> 2
            }
        }
    val shown = when (tab) {
        PeopleTab.All -> met
        PeopleTab.Shops -> met.filter { it.id in SHOPKEEPERS }
        PeopleTab.AI -> emptyList()
    }
    val empty = when {
        tab == PeopleTab.AI -> PEOPLE_AI_LATER
        shown.isEmpty() -> PEOPLE_EMPTY
        else -> null
    }
    return PhonePeople(
        tab = tab,
        rows = shown.map { personRow(player, it) },
        empty = empty,
        open = met.firstOrNull { it.id == open }?.let { personProfile(player, it) },
        family = if (tab == PeopleTab.All) familyRows(player) else emptyList(),
        child = open?.let { childProfile(player, it) },
        you = youLine(player).takeIf { tab == PeopleTab.All },
    )
}
