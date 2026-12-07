package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.ItemUnit
import com.creativegrpcx.cutetownlife.core.sim.Contract
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.OrderSide
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Wholesale
import com.creativegrpcx.cutetownlife.core.sim.catalog.Catalog
import com.creativegrpcx.cutetownlife.core.sim.contractFee
import com.creativegrpcx.cutetownlife.core.sim.contractsOf
import com.creativegrpcx.cutetownlife.core.ui.dayWeekLabel
import com.creativegrpcx.cutetownlife.core.ui.itemName
import com.creativegrpcx.cutetownlife.core.ui.pesos

/**
 * The Contracts tab's own state while the board is open (CTL-826): whether the **Offer a contract** form is [offering],
 * each open offer's Sign stepper ([parts], kg a night) and the form's choices ([form]).
 */
data class ContractsView(
    val offering: Boolean = false,
    val parts: Map<Int, Long> = emptyMap(),
    val form: OfferForm = OfferForm(),
)

/**
 * What the player has chosen on the Offer a contract form (CTL-826): the [side] (I buy: the offerer pays, I deliver:
 * the offerer sells), the good ([itemId], null: the first), [kgPerDay], the [price] a unit (null: the wholesale
 * midpoint), the [nights] and the days until the first delivery after signing ([startsIn]). Every value is kept inside
 * what the form allows when it is drawn.
 */
data class OfferForm(
    val side: OrderSide = OrderSide.BUY,
    val itemId: String? = null,
    val kgPerDay: Long = OFFER_DEFAULT_KG,
    val price: Long? = null,
    val nights: Int = OFFER_DEFAULT_NIGHTS,
    val startsIn: Int = OFFER_DEFAULT_STARTS_IN,
)

/** The form's kg a night until the player picks (a unit for goods counted by the piece). */
internal const val OFFER_DEFAULT_KG = 5L

/** The most the form offers a night: a stepper's top, not an engine rule. */
internal const val OFFER_MAX_KG = 50L

/** The form's nights until the player picks (the brains' own contracts run 14, `brainContractDays`). */
internal const val OFFER_DEFAULT_NIGHTS = 14

/** The form's days to the first delivery until the player picks: time to plant or stock up. */
internal const val OFFER_DEFAULT_STARTS_IN = 3

/**
 * Another player's open contract offer (CTL-826): what it is ([title]: "Wants 6 kg tomato a night" when the offerer
 * buys, "Delivers 6 kg tomato a night" when it sells), [who] offers it and to whom ("Ana · open" or "Ana · to you"),
 * the [terms] (price, nights, money a night), when it [starts] if signed today, the [fee] line and the [penalty] line.
 * The Sign stepper's [amount] (kg a night) runs [min]..[max] (the offer; parts from `contractMinPartKg`); [part] says
 * what stays open after a part. The [button] ("Sign · 6 kg a night" or "Sign part · 4 kg a night") while [enabled],
 * [why] not.
 */
data class ContractOfferCard(
    val contractId: Int,
    val itemId: String,
    val title: String,
    val who: String,
    val terms: String,
    val starts: String,
    val fee: String,
    val penalty: String,
    val amount: Long,
    val min: Long,
    val max: Long,
    val part: String?,
    val button: String,
    val enabled: Boolean,
    val why: String? = null,
)

/**
 * The Offer a contract form (CTL-826): the [side], the [goods] (every good the market trades; [selected]), [kgPerDay]
 * up to [maxKg], the [price] in [minPrice]..[maxPrice] (the board's band, the [band] line), [nights] in
 * [minNights]..[maxNights], [startsIn] in 1..[maxStartsIn] and its [starts] line; the [total], the [fee] and [penalty]
 * lines, the [note] (open to anyone, how long it stays up), the [button] while [enabled], [why] not, and a [warning]
 * that doesn't stop it.
 */
data class OfferSheet(
    val form: OfferForm,
    val goods: List<PostGoodRow>,
    val selected: String,
    val unit: String,
    val kgPerDay: Long,
    val maxKg: Long,
    val price: Long,
    val minPrice: Long,
    val maxPrice: Long,
    val band: String,
    val nights: Int,
    val minNights: Int,
    val maxNights: Int,
    val startsIn: Int,
    val maxStartsIn: Int,
    val starts: String,
    val total: String,
    val fee: String,
    val penalty: String,
    val note: String,
    val button: String,
    val enabled: Boolean,
    val why: String? = null,
    val warning: String? = null,
)

/**
 * The Contracts tab (CTL-826): the open [offers] other players made to anyone or to the player, the [empty] line when
 * there are none, the **Offer a contract** [offerButton] while [offerEnabled] ([offerWhy] not: every slot is taken),
 * the [slots] line, and the [form] while it is open (it replaces the list).
 */
data class ContractsTab(
    val offers: List<ContractOfferCard>,
    val empty: String?,
    val offerButton: String,
    val offerEnabled: Boolean,
    val offerWhy: String?,
    val slots: String,
    val form: OfferSheet? = null,
)

/**
 * One of the player's contracts on the Mine tab (CTL-826), signed or offered: the [title], its [lines] (nights,
 * delivered so far, nights left), [tonight]'s delivery when one is due ([short]: the bag holds less than it), and
 * **Cancel** while [cancelEnabled] (before the first delivery), [cancelWhy] not.
 */
data class MyContractCard(
    val contractId: Int,
    val title: String,
    val lines: List<String>,
    val tonight: String?,
    val short: Boolean,
    val cancelEnabled: Boolean,
    val cancelWhy: String?,
)

/** The Contracts tab with no offers. */
internal const val NO_CONTRACT_OFFERS =
    "No contract offers right now. Vendors and butchers offer them for what they sell."

private fun unitOf(itemId: String): String = if (Catalog.item(itemId).unit == ItemUnit.KG) "kg" else "pc"

/** "4 kg" for goods sold by weight, "4" for the rest. */
private fun perNight(itemId: String, count: Long): String =
    if (Catalog.item(itemId).unit == ItemUnit.KG) "$count kg" else "$count"

private fun GameState.nameOf(id: String?): String = players.firstOrNull { it.id == id }?.name ?: id.orEmpty()

/** "as the buyer" / "to deliver": a slot side as the lines say it. */
private fun sideWords(side: OrderSide): String = if (side == OrderSide.BUY) "as the buyer" else "to deliver"

/** The Contracts tab for [player] as [view] has it. */
fun GameState.contractsTab(player: Player, view: ContractsView): ContractsTab {
    val max = tunables.maxContractsPerPlayer
    val buying = contractsOf(player.id, OrderSide.BUY).size
    val selling = contractsOf(player.id, OrderSide.SELL).size
    val full = buying >= max && selling >= max
    val offers = contracts
        .filter { !it.signed && it.offeredBy != player.id && (it.to == null || it.to == player.id) }
        .sortedWith(compareBy({ itemName(it.itemId) }, { it.id }))
        .map { contractOfferCard(player, it, view.parts[it.id]) }
    return ContractsTab(
        offers = offers,
        empty = NO_CONTRACT_OFFERS.takeIf { offers.isEmpty() },
        offerButton = if (full) "Contracts full · $max of $max each side" else "Offer a contract",
        offerEnabled = !full,
        offerWhy = if (full) "You have $max contracts as the buyer and $max to deliver: the most." else null,
        slots = "Your contracts: $buying of $max as the buyer · $selling of $max to deliver",
        form = if (view.offering) offerSheet(player, view.form) else null,
    )
}

private fun GameState.contractOfferCard(player: Player, offer: Contract, chosen: Long?): ContractOfferCard {
    val t = tunables
    val unit = unitOf(offer.itemId)
    val offererBuys = offer.side == OrderSide.BUY
    val mySide = if (offererBuys) OrderSide.SELL else OrderSide.BUY
    val name = nameOf(offer.offeredBy)
    val canPart = offer.kgPerDay > t.contractMinPartKg
    val min = if (canPart) t.contractMinPartKg else offer.kgPerDay
    val amount = (chosen ?: offer.kgPerDay).coerceIn(min, offer.kgPerDay)
    val whole = amount == offer.kgPerDay
    val fee = t.contractFee(amount, offer.price, offer.days)
    val buyer = if (offererBuys) players.first { it.id == offer.offeredBy } else player
    val first = GameDate(date.day + offer.startsIn)
    val why = when {
        contractsOf(player.id, mySide).size >= t.maxContractsPerPlayer ->
            "You have ${t.maxContractsPerPlayer} contracts ${sideWords(mySide)}: the most."

        !whole && contractsOf(offer.offeredBy, offer.side).size >= t.maxContractsPerPlayer ->
            "$name has no room for another contract: sign all of it."

        buyer.cash < fee -> if (buyer.id == player.id) {
            "The fee is ${pesos(fee)}; you have ${pesos(player.cash)}."
        } else {
            "$name can't pay the ${pesos(fee)} fee now."
        }

        else -> null
    }
    return ContractOfferCard(
        contractId = offer.id,
        itemId = offer.itemId,
        title = "${if (offererBuys) "Wants" else "Delivers"} ${amountOf(offer.itemId, offer.kgPerDay)} a night",
        who = "$name · ${if (offer.to == null) "open" else "to you"}",
        terms = "${pesos(offer.price)}/$unit · ${offer.days} nights · ${pesos(offer.kgPerDay * offer.price)} a night",
        starts = "First delivery ${first.dayWeekLabel} (in ${offer.startsIn} " +
            "${if (offer.startsIn == 1) "day" else "days"}) if signed today",
        fee = "Fee ${pesos(fee)} (${t.boardFeePercent}%), paid by " +
            if (buyer.id == player.id) "you when you sign" else name,
        penalty = penaltyLine(t.contractPenaltyPercent),
        amount = amount,
        min = min,
        max = offer.kgPerDay,
        part = if (whole) null else "The other ${amountOf(offer.itemId, offer.kgPerDay - amount)} a night stay open.",
        button = "${if (whole) "Sign" else "Sign part"} · ${perNight(offer.itemId, amount)} a night",
        enabled = why == null,
        why = why,
    )
}

/** "A short delivery pays 20% of what's missing." */
internal fun penaltyLine(percent: Int): String = "A short delivery pays $percent% of what's missing."

/** The Offer a contract form for [player] as [form] has it (CTL-826). */
fun GameState.offerSheet(player: Player, form: OfferForm): OfferSheet {
    val t = tunables
    val traded = Wholesale.goods(t).sortedBy { itemName(it) }
    val chosen = form.itemId?.takeIf { it in traded } ?: traded.first()
    val goods = traded.map { itemId ->
        PostGoodRow(
            itemId = itemId,
            name = itemName(itemId),
            line = "market middle ${pesos(priceBand(player, itemId).first)}/${unitOf(itemId)} today",
            selected = itemId == chosen,
        )
    }
    val unit = unitOf(chosen)
    val (mid, min, max) = priceBand(player, chosen)
    val price = (form.price ?: mid).coerceIn(min, max)
    val kg = form.kgPerDay.coerceIn(1, OFFER_MAX_KG)
    val nights = form.nights.coerceIn(t.contractMinDays, t.contractMaxDays)
    val startsIn = form.startsIn.coerceIn(1, t.contractMaxStartDays)
    val buying = form.side == OrderSide.BUY
    val fee = t.contractFee(kg, price, nights)
    val taken = contractsOf(player.id, form.side).size
    val full = taken >= t.maxContractsPerPlayer
    return OfferSheet(
        form = OfferForm(form.side, chosen, kg, price, nights, startsIn),
        goods = goods,
        selected = chosen,
        unit = unit,
        kgPerDay = kg,
        maxKg = OFFER_MAX_KG,
        price = price,
        minPrice = min,
        maxPrice = max,
        band = "Allowed ${pesos(min)} to ${pesos(max)} · market middle ${pesos(mid)}",
        nights = nights,
        minNights = t.contractMinDays,
        maxNights = t.contractMaxDays,
        startsIn = startsIn,
        maxStartsIn = t.contractMaxStartDays,
        starts = "First delivery $startsIn ${if (startsIn == 1) "night" else "nights"} after it is signed",
        total = "${pesos(kg * price)} a night · ${pesos(kg * price * nights)} over $nights nights",
        fee = "Fee ${pesos(fee)} (${t.boardFeePercent}%) when it is signed, paid by " +
            if (buying) "you" else "the buyer",
        penalty = penaltyLine(t.contractPenaltyPercent),
        note = "Open to anyone on the board. It comes down after ${t.boardMaxDays} days if nobody signs; " +
            "nothing is paid until then.",
        button = if (full) "Full · ${t.maxContractsPerPlayer} contracts ${sideWords(form.side)}" else "Offer contract",
        enabled = !full,
        why = if (full) "You have ${t.maxContractsPerPlayer} contracts ${sideWords(form.side)}: the most." else null,
        warning = if (buying && player.cash < fee) {
            "You'll need ${pesos(fee)} for the fee when it is signed; you have ${pesos(player.cash)}."
        } else {
            null
        },
    )
}

/** [player]'s contracts, signed and offered, for the Mine tab (CTL-826), oldest first. */
fun GameState.myContracts(player: Player): List<MyContractCard> = contracts
    .filter { it.offeredBy == player.id || it.signedBy == player.id }
    .sortedBy { it.id }
    .map { myContractCard(player, it) }

private fun GameState.myContractCard(player: Player, c: Contract): MyContractCard {
    val unit = unitOf(c.itemId)
    val perNight = amountOf(c.itemId, c.kgPerDay)
    if (!c.signed) {
        val lastUp = GameDate(c.offeredOn + tunables.boardMaxDays - 1)
        val verb = if (c.side == OrderSide.BUY) "you buy" else "you deliver"
        return MyContractCard(
            contractId = c.id,
            title = "Offered: $verb $perNight a night at ${pesos(c.price)}/$unit",
            lines = listOf(
                "${c.days} nights · first delivery ${c.startsIn} ${if (c.startsIn == 1) "night" else "nights"} after signing",
                "${if (c.to == null) "Open to anyone" else "To ${nameOf(c.to)}"} · up until ${lastUp.dayWeekLabel}",
                "Not signed yet",
            ),
            tonight = null,
            short = false,
            cancelEnabled = true,
            cancelWhy = null,
        )
    }
    val selling = c.seller == player.id
    val other = nameOf(if (selling) c.buyer else c.seller)
    val started = date.day >= c.firstDay
    val nightsLeft = if (started) c.lastDay - date.day + 1 else c.days
    val lines = buildList {
        add("${GameDate(c.firstDay).dayWeekLabel} to ${GameDate(c.lastDay).dayWeekLabel} · ${c.days} nights")
        add(
            "Delivered ${c.delivered} of ${amountOf(c.itemId, c.kgPerDay * c.days)} · " +
                "$nightsLeft ${if (nightsLeft == 1) "night" else "nights"} left",
        )
        if (c.missed > 0) add("Short so far: ${perNight(c.itemId, c.missed)}")
    }
    val due = date.day in c.firstDay..c.lastDay
    val have = player.inventory.count(c.itemId)
    val tonight = when {
        !due -> null
        selling -> "Tonight: $perNight · you have $have"
        else -> "Tonight: $perNight · ${pesos(c.kgPerDay * c.price)} from your cash"
    }
    return MyContractCard(
        contractId = c.id,
        title = if (selling) {
            "Delivering $perNight a night to $other at ${pesos(c.price)}/$unit"
        } else {
            "Buying $perNight a night from $other at ${pesos(c.price)}/$unit"
        },
        lines = lines,
        tonight = tonight,
        short = due && selling && have < c.kgPerDay,
        cancelEnabled = !started,
        cancelWhy = if (started) "Deliveries have started: it runs to ${GameDate(c.lastDay).dayWeekLabel}." else null,
    )
}
