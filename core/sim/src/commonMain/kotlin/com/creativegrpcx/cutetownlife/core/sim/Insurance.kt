package com.creativegrpcx.cutetownlife.core.sim

import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.model.Season
import kotlinx.serialization.Serializable

/**
 * Crop insurance's numbers (CTL-843, the design doc's storm paragraph): bought at the cooperative's bank window on a
 * season's days 1–[buyByDay] for that season's [premiumPerPlot] a leased plot (after inflation); a storm's landfall pays
 * back [payoutPercent] of the harvest it took, at the wholesale middle. Nested in [Tunables.insurance].
 *
 * The premium is priced by the season's storm risk (auto-PO on PR #239): about break-even at 50%, so the policy smooths
 * a storm without being a faucet. A season without an entry has no policy ([Rejection.NoStormRisk]).
 */
@Serializable
data class InsuranceTunables(
    val premiumPerPlot: Map<Season, Long> = mapOf(Season.RAINY to 180, Season.TYPHOON to 700),
    val payoutPercent: Int = 50,
    val buyByDay: Int = 3,
)

/** The first day of [date]'s season: what [Player.insuredSeason] holds for the season it covers. */
fun seasonStart(date: GameDate): GameDate = GameDate(date.day - date.dayOfSeason + 1)

/** True when [player] holds crop insurance for the season of [date]. */
fun Player.insuredOn(date: GameDate): Boolean = insuredSeason == seasonStart(date)

/**
 * What crop insurance costs [player] today: this season's [InsuranceTunables.premiumPerPlot] after inflation × the
 * plots leased; 0 in a season without a policy.
 */
fun GameState.insurancePremium(player: Player): Long =
    inflated(tunables.insurance.premiumPerPlot[date.season] ?: 0L) * player.plots.size

/**
 * Why [player] can't buy crop insurance today (null: they can), before the cooperative's hours: a season with a policy
 * (a premium in [InsuranceTunables.premiumPerPlot]), one policy a season, only on the season's first
 * [InsuranceTunables.buyByDay] days, a field to insure and the premium in cash (no debt).
 */
fun GameState.insuranceRefusal(player: Player): Rejection? {
    val premium = insurancePremium(player)
    return when {
        player.insuredOn(date) -> Rejection.AlreadyInsured
        date.season !in tunables.insurance.premiumPerPlot -> Rejection.NoStormRisk
        date.dayOfSeason > tunables.insurance.buyByDay -> Rejection.TooLateToInsure(tunables.insurance.buyByDay)
        player.plots.isEmpty() -> Rejection.NothingToInsure
        player.cash < premium -> Rejection.NotEnoughCash(needed = premium, available = player.cash)
        else -> null
    }
}

/** [Action.BuyCropInsurance] at the bank window: an errand, the premium as [MoneyFlow.INSURANCE_PREMIUM] (a sink). */
internal fun GameState.buyCropInsurance(actor: String): Outcome {
    val player = player(actor)
    if (!tunables.cooperativeOpen(player.clock)) return reject(Rejection.CooperativeClosed)
    insuranceRefusal(player)?.let { return reject(it) }
    val premium = insurancePremium(player)
    return spend(tunables.errandCost, actor) {
        it.copy(cash = it.cash - premium, insuredSeason = seasonStart(date)).flow(MoneyFlow.INSURANCE_PREMIUM, -premium)
    }
}

/**
 * The claim [storm] leaves an insured player on landfall: per crop, the kg it took from the plots (the yield the crop
 * would have given less what is left). Empty for a player without insurance for the storm's season.
 */
internal fun Player.stormClaim(storm: Storm, after: List<Plot>): Map<String, Long> {
    if (!insuredOn(storm.landsOn)) return emptyMap()
    val claim = mutableMapOf<String, Long>()
    plots.zip(after).forEach { (before, now) ->
        val crop = before.cropOrNull() ?: return@forEach
        val lost = before.yieldOrZero() - now.yieldOrZero()
        if (lost > 0) claim[crop] = (claim[crop] ?: 0L) + lost
    }
    return claim
}

/**
 * What [player]'s pending claim ([Player.insuranceClaim]) pays tonight: [InsuranceTunables.payoutPercent] of the kg
 * × each crop's wholesale middle ([wholesaleMiddle]), rounded half up. 0 without a claim.
 */
fun GameState.insurancePayout(player: Player): Long {
    val value = player.insuranceClaim.entries.sumOf { (cropId, kg) ->
        if (cropId in wholesaleStock) kg * wholesaleMiddle(cropId) else 0L
    }
    return (value * tunables.insurance.payoutPercent + 50) / 100
}

/** The night's payout for a landfall claim, as income (debt first), [MoneyFlow.INSURANCE_PAYOUT]; the claim is settled. */
internal fun GameState.insurancePaid(player: Player): Player {
    if (player.insuranceClaim.isEmpty()) return player
    val payout = insurancePayout(player)
    return player.earn(payout).flow(MoneyFlow.INSURANCE_PAYOUT, payout).copy(insuranceClaim = emptyMap())
}

private fun Plot.cropOrNull(): String? = when (this) {
    is Plot.Growing -> cropId
    is Plot.Ready -> cropId
    Plot.Empty -> null
}

private fun Plot.yieldOrZero(): Long = when (this) {
    is Plot.Growing -> yieldUnits
    is Plot.Ready -> yieldUnits
    Plot.Empty -> 0L
}
