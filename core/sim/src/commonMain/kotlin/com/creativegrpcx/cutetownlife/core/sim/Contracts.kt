package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import kotlinx.serialization.Serializable

/**
 * A supply contract (Design Review E4, choice a; CTL-511): [kgPerDay] units of [itemId] a night at [price] pesos a
 * unit for [days] nights, between a seller and a buyer. [offeredBy] put it up on day [offeredOn] as its [side] ([side]
 * BUY: the offerer buys), to player [to] only or, null, open on the board. Once [signedBy] accepts it, deliveries run
 * on the nights [firstDay]..[lastDay], the first [startsIn] days after the signing. [delivered] and [missed] count
 * the units so far.
 */
@Serializable
data class Contract(
    val id: Int,
    val offeredBy: String,
    val side: OrderSide,
    val itemId: String,
    val kgPerDay: Long,
    val price: Long,
    val days: Int,
    val startsIn: Int,
    val offeredOn: Int,
    val to: String? = null,
    val signedBy: String? = null,
    val firstDay: Int = 0,
    val delivered: Long = 0,
    val missed: Long = 0,
) {
    /** True once both players have signed it. */
    val signed: Boolean get() = signedBy != null

    /** Who delivers: the offerer of a sell offer, else whoever signed it (null while a buy offer is open). */
    val seller: String? get() = if (side == OrderSide.SELL) offeredBy else signedBy

    /** Who pays for the deliveries: the offerer of a buy offer, else whoever signed it. */
    val buyer: String? get() = if (side == OrderSide.BUY) offeredBy else signedBy

    /** The night of the last delivery (signed contracts). */
    val lastDay: Int get() = firstDay + days - 1
}

/** The contracts, offered or signed, with [playerId] as the seller ([OrderSide.SELL]) or the buyer: what the cap counts. */
fun GameState.contractsOf(playerId: String, side: OrderSide): List<Contract> =
    contracts.filter { (if (side == OrderSide.SELL) it.seller else it.buyer) == playerId }

/** The board fee for a contract, paid by the buyer when it is signed: [boardFee] of its whole value. */
fun Tunables.contractFee(kgPerDay: Long, price: Long, days: Int): Long = boardFee(kgPerDay * days, price)

/**
 * [Action.OfferContract]: an errand at the Village Hall. The offer is up until it is signed, taken down
 * ([Action.CancelContract]) or [Tunables.boardMaxDays] nights have passed. Nothing is paid until it is signed.
 */
internal fun GameState.offerContract(actor: String, offer: Action.OfferContract): Outcome {
    val t = tunables
    when {
        offer.itemId !in Wholesale.goods(t) -> return reject(Rejection.NotTraded(offer.itemId))

        offer.kgPerDay < 1 -> return reject(Rejection.InvalidQuantity(offer.kgPerDay))

        offer.price < 1 -> return reject(Rejection.InvalidAmount(offer.price))

        offer.days !in t.contractMinDays..t.contractMaxDays ->
            return reject(Rejection.InvalidContractDays(offer.days, t.contractMinDays, t.contractMaxDays))

        offer.startsIn !in 1..t.contractMaxStartDays ->
            return reject(Rejection.InvalidContractDays(offer.startsIn, 1, t.contractMaxStartDays))

        offer.to == actor -> return reject(Rejection.ContractWithSelf)

        offer.to != null && players.none { it.id == offer.to } -> return reject(Rejection.UnknownPlayer(offer.to))

        contractsOf(actor, offer.side).size >= t.maxContractsPerPlayer ->
            return reject(Rejection.TooManyContracts(t.maxContractsPerPlayer))
    }
    val mid = wholesaleMidPrice(actor, offer.itemId)
    if (offer.price * 100 < mid * t.boardMinPricePercent || offer.price * 100 > mid * t.boardMaxPricePercent) {
        val min = (mid * t.boardMinPricePercent + 99) / 100
        return reject(Rejection.PriceOutOfRange(offer.price, min = min, max = mid * t.boardMaxPricePercent / 100))
    }
    val contract = Contract(
        id = nextContractId,
        offeredBy = actor,
        side = offer.side,
        itemId = offer.itemId,
        kgPerDay = offer.kgPerDay,
        price = offer.price,
        days = offer.days,
        startsIn = offer.startsIn,
        offeredOn = date.day,
        to = offer.to,
    )
    return copy(contracts = contracts + contract, nextContractId = nextContractId + 1)
        .spend(t.errandCost, actor)
        .unlessRejected(this)
}

/**
 * [Action.AcceptContract]: [actor] signs an open offer (one made to them, or open on the board), all of it or a part
 * of [part] kg a night (CTL-513). The buyer pays the board fee on what is signed now ([contractFee], a sink like any
 * board fee); the first delivery is [Contract.startsIn] nights on. A part is a contract of its own with the next id
 * (its own penalty and end); the rest of the offer stays open under its id until it is signed or comes down, and the
 * part counts toward [Tunables.maxContractsPerPlayer] on both sides.
 */
internal fun GameState.acceptContract(actor: String, contractId: Int, part: Long? = null): Outcome {
    val t = tunables
    val offer = contracts.firstOrNull { it.id == contractId && !it.signed }
        ?: return reject(Rejection.NoSuchContract(contractId))
    val side = if (offer.side == OrderSide.BUY) OrderSide.SELL else OrderSide.BUY
    val kg = part ?: offer.kgPerDay
    val whole = kg == offer.kgPerDay
    when {
        offer.offeredBy == actor -> return reject(Rejection.OwnContract(contractId))

        offer.to != null && offer.to != actor -> return reject(Rejection.NotOfferedToYou(contractId))

        !whole && kg !in t.contractMinPartKg until offer.kgPerDay ->
            return reject(Rejection.InvalidContractPart(kg, t.contractMinPartKg, offer.kgPerDay - 1))

        contractsOf(actor, side).size >= t.maxContractsPerPlayer ||
            (!whole && contractsOf(offer.offeredBy, offer.side).size >= t.maxContractsPerPlayer) ->
            return reject(Rejection.TooManyContracts(t.maxContractsPerPlayer))
    }
    val id = if (whole) contractId else nextContractId
    val signed = offer.copy(id = id, kgPerDay = kg, signedBy = actor, firstDay = date.day + offer.startsIn)
    val buyer = player(checkNotNull(signed.buyer))
    val fee = t.contractFee(kg, offer.price, offer.days)
    if (buyer.cash < fee) return reject(Rejection.NotEnoughCash(needed = fee, available = buyer.cash))
    val after = if (whole) {
        copy(contracts = contracts.map { if (it.id == contractId) signed else it })
    } else {
        val rest = offer.copy(kgPerDay = offer.kgPerDay - kg)
        copy(contracts = contracts.map { if (it.id == contractId) rest else it } + signed, nextContractId = id + 1)
    }
    return after
        .updatePlayer(buyer.id) { it.copy(cash = it.cash - fee).flow(MoneyFlow.BOARD_FEE, -fee) }
        .spend(t.errandCost, actor)
        .unlessRejected(this)
}

/**
 * [Action.CancelContract]: the offerer takes an open offer down, or either side ends a signed contract before its
 * first delivery day. A fee already paid stays with the Village Fund.
 */
internal fun GameState.cancelContract(actor: String, contractId: Int): Outcome {
    val contract = contracts.firstOrNull { it.id == contractId } ?: return reject(Rejection.NoSuchContract(contractId))
    if (actor != contract.offeredBy && actor != contract.signedBy) return reject(Rejection.NotYourContract(contractId))
    if (contract.signed && date.day >= contract.firstDay) return reject(Rejection.ContractStarted(contractId))
    return copy(contracts = contracts.filter { it.id != contractId })
        .spend(tunables.errandCost, actor)
        .unlessRejected(this)
}

/**
 * One signed contract's night for one of its two players (CTL-826, the night summary's contract lines): [units] of
 * [itemId] delivered for [pesos], [missing] units short and the [penalty] for them, seen by the [seller] or the buyer.
 */
@Serializable
data class ContractNight(
    val contractId: Int,
    val itemId: String,
    val seller: Boolean,
    val units: Long,
    val pesos: Long,
    val missing: Long,
    val penalty: Long,
)

/** What [contractsOvernight] did: the state after it, each seller's pesos delivered and each player's [ContractNight]s. */
internal data class ContractsNight(
    val state: GameState,
    val sales: Map<String, Long>,
    val deliveries: Map<String, List<ContractNight>>,
)

/**
 * The contracts' night (in [NightStep.CASH_FLOWS]), oldest first. Each signed contract due tonight moves up to its
 * [Contract.kgPerDay] from the seller's inventory to the buyer's, only units that keep past tonight at both (CTL-848:
 * [Inventory.keeping] with the fewer of their [shelfExtraDays]; the rest stay and spoil with the seller), the oldest of
 * those first, paid at its price as a board trade
 * ([MoneyFlow.PLAYER_TO_PLAYER] in, [MoneyFlow.BOARD_PURCHASES] out); what the buyer's cash can't cover becomes debt.
 * A short delivery pays the buyer [Tunables.contractPenaltyPercent] of the missing value
 * ([MoneyFlow.CONTRACT_PENALTY]; debt too when the seller's cash is short). A seller an animal disease keeps from
 * selling the good delivers nothing and owes nothing that night. Contracts end after their last night, and offers
 * nobody signed come down after [Tunables.boardMaxDays] nights. Returns the state, each seller's pesos delivered and
 * each player's deliveries ([ContractsNight]).
 */
internal fun GameState.contractsOvernight(night: GameDate): ContractsNight {
    val t = tunables
    val sales = mutableMapOf<String, Long>()
    val deliveries = mutableMapOf<String, MutableList<ContractNight>>()
    var state = this
    val kept = contracts.mapNotNull { contract ->
        if (!contract.signed) return@mapNotNull contract.takeIf { it.offeredOn + t.boardMaxDays - 1 > night.day }
        if (night.day < contract.firstDay) return@mapNotNull contract
        val seller = checkNotNull(contract.seller)
        val buyer = checkNotNull(contract.buyer)
        val after = if (state.salesBlocked(seller, contract.itemId)) {
            contract
        } else {
            // Only units that keep tonight both where they are and where they go (CTL-848).
            val extra = minOf(state.player(seller).shelfExtraDays(t), state.player(buyer).shelfExtraDays(t))
            val stock = state.player(seller).inventory
            val units = minOf(contract.kgPerDay, stock.keeping(contract.itemId, night, extra))
            val (left, taken) = stock.takeKeeping(contract.itemId, units, night, extra)
            val pesos = units * contract.price
            val missing = contract.kgPerDay - units
            val penalty = roundDiv(missing * contract.price * t.contractPenaltyPercent, 100)
            state = state
                .updatePlayer(seller) {
                    it.copy(inventory = left).earn(pesos).flow(MoneyFlow.PLAYER_TO_PLAYER, pesos)
                        .charge(penalty, unpaidRent = false).flow(MoneyFlow.CONTRACT_PENALTY, -penalty)
                }
                .updatePlayer(buyer) {
                    it.copy(inventory = it.inventory.addAll(contract.itemId, taken))
                        .charge(pesos, unpaidRent = false).flow(MoneyFlow.BOARD_PURCHASES, -pesos)
                        .earn(penalty).flow(MoneyFlow.CONTRACT_PENALTY, penalty)
                }
            sales[seller] = (sales[seller] ?: 0L) + pesos
            val delivery = ContractNight(contract.id, contract.itemId, seller = true, units, pesos, missing, penalty)
            deliveries.getOrPut(seller) { mutableListOf() } += delivery
            deliveries.getOrPut(buyer) { mutableListOf() } += delivery.copy(seller = false)
            contract.copy(delivered = contract.delivered + units, missed = contract.missed + missing)
        }
        after.takeIf { it.lastDay > night.day }
    }
    return ContractsNight(state.copy(contracts = kept), sales, deliveries)
}
