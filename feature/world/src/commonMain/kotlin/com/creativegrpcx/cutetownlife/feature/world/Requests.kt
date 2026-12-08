package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.NoticeKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Request
import com.creativegrpcx.cutetownlife.core.sim.RequestKind
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.openRequests
import com.creativegrpcx.cutetownlife.core.sim.requestsTakenBy
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos
import com.creativegrpcx.cutetownlife.core.ui.text

/** The jobs board's tabs (CTL-866, D-903): the shifts, the villagers' open requests, and the ones you took. */
enum class JobsTab { Jobs, Requests, Mine }

/**
 * One request as a card (CTL-866, D-903): the requester's [requester] id, [name] and named [look] (the portrait),
 * [title] ("Bring 5 kg tomato"), the [pay] ("₱300", green), what the bag holds of it ([have]: "You have 3"), the days
 * [left] ("Due today", "Due tomorrow", "2 days left"), and the button: [mine] cards **Drop**; open ones **Take it**,
 * or, when not [canTake], [takeBlocked] ("You have 3 requests") Disabled. [ready] once the bag holds the count.
 */
data class RequestCard(
    val requestId: Int,
    val requester: String,
    val name: String,
    val look: String,
    val title: String,
    val pay: String,
    val have: String,
    val left: String,
    val mine: Boolean,
    val ready: Boolean,
    val canTake: Boolean,
    val takeBlocked: String?,
)

/**
 * The requests as the board and the phone show them (CTL-866): the [open] ones anyone may take, the player's own
 * ([mine]), the "Mine (n)" [mineLabel], and the empty lines.
 */
data class RequestsView(
    val open: List<RequestCard>,
    val mine: List<RequestCard>,
    val mineLabel: String,
    val openEmpty: String?,
    val mineEmpty: String?,
)

internal const val NO_OPEN_REQUESTS = "No requests on the board today. Villagers post new ones each morning."
internal const val NO_MY_REQUESTS = "You haven't taken a request. Take one on the Requests tab."

/** "5 kg tomato", "1 egg", "4 eggs": how a request names its goods. */
internal fun requestAmount(itemId: String, count: Long): String {
    val name = itemName(itemId).lowercase()
    return if (Catalog.item(itemId).unit == ItemUnit.KG) {
        "$count kg $name"
    } else {
        "$count $name${if (count == 1L) "" else "s"}"
    }
}

/** The requests for [player] now: open ones (oldest first) and their own. */
internal fun GameState.requestsView(player: Player): RequestsView {
    val max = tunables.requests.maxTaken
    val taken = requestsTakenBy(player.id)
    val blocked = if (taken.size >= max) "You have $max requests" else null
    val open = openRequests().mapNotNull { requestCard(player, it, mine = false, blocked) }
    val mine = taken.mapNotNull { requestCard(player, it, mine = true, null) }
    return RequestsView(
        open = open,
        mine = mine,
        mineLabel = "Mine (${mine.size})",
        openEmpty = NO_OPEN_REQUESTS.takeIf { open.isEmpty() },
        mineEmpty = NO_MY_REQUESTS.takeIf { mine.isEmpty() },
    )
}

private fun GameState.requestCard(player: Player, request: Request, mine: Boolean, blocked: String?): RequestCard? {
    // Fix requests (CTL-891) get their cards with CTL-892; until then the board shows BRINGs only.
    if (request.kind != RequestKind.BRING) return null
    val villager = Roster.byId(request.requester) ?: return null
    val held = player.inventory.count(request.itemId)
    val days = request.dueDay - date.day
    return RequestCard(
        requestId = request.id,
        requester = villager.id,
        name = villager.name,
        look = villager.id,
        title = "Bring ${requestAmount(request.itemId, request.count)}",
        pay = pesos(request.pay),
        have = "You have $held",
        left = when {
            days <= 0 -> "Due today"
            days == 1 -> "Due tomorrow"
            else -> "$days days left"
        },
        mine = mine,
        ready = held >= request.count,
        canTake = !mine && blocked == null,
        takeBlocked = if (mine) null else blocked,
    )
}

/**
 * The villagers who carry the request mark (`Mark/Request`, D-903): the requesters of open requests while [player]
 * could take one more, and the requesters of the player's own until they are done.
 */
internal fun GameState.requestMarks(player: Player): Set<String> {
    val taken = requestsTakenBy(player.id)
    val open = if (taken.size < tunables.requests.maxTaken) openRequests().bring().map { it.requester } else emptyList()
    return (open + taken.bring().map { it.requester }).toSet()
}

/** The BRING requests among these (CTL-891: fix requests reach the screen with CTL-892). */
internal fun List<Request>.bring(): List<Request> = filter { it.kind == RequestKind.BRING }

/** The mark's sprite (our art, CTL-863's sheet). */
internal const val REQUEST_MARK = "Mark/Request"

/**
 * The talk box's **Give** (D-903): the first of [player]'s requests from [villagerId] the bag holds the goods for, as
 * (request id, "Give 5 kg tomato"); null when there is none.
 */
internal fun GameState.giveOffer(player: Player, villagerId: String): Pair<Int, String>? = requestsTakenBy(player.id)
    .bring()
    .firstOrNull { it.requester == villagerId && player.inventory.count(it.itemId) >= it.count }
    ?.let { it.id to "Give ${requestAmount(it.itemId, it.count)}" }

/** The toast after a finished request: "Request done: Mel paid ₱300." */
internal fun requestDoneToast(villagerId: String, pay: Long): String =
    "Request done: ${Roster.byId(villagerId)?.name ?: villagerId} paid ${pesos(pay)}."

/**
 * The morning card's line for each request of [player]'s that expired last night (CTL-866): the notice text, "Mel
 * found her tomato elsewhere." (one line a request, newest notices of [day]).
 */
internal fun MorningCard.withExpiredRequests(player: Player, day: Int): MorningCard {
    val lines = player.inbox.filter { it.day == day && it.kind == NoticeKind.REQUEST_EXPIRED }.map { it.text() }
    if (lines.isEmpty()) return this
    return copy(today = (lines + today).take(MORNING_LINES))
}
