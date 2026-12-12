package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.GaugeLevel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.model.GameDate
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Rejection
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.crossMinutes
import com.creativegrpcx.cutetownlife.core.sim.fuelPrice
import com.creativegrpcx.cutetownlife.core.sim.hasCarport
import com.creativegrpcx.cutetownlife.core.sim.leasePrice
import com.creativegrpcx.cutetownlife.core.sim.mechanicPrice
import com.creativegrpcx.cutetownlife.core.sim.mechanicRefusal
import com.creativegrpcx.cutetownlife.core.sim.repairVehicleRefusal
import com.creativegrpcx.cutetownlife.core.sim.ridden
import com.creativegrpcx.cutetownlife.core.sim.vehicleRepairPrice
import com.creativegrpcx.cutetownlife.core.sim.vehicleSpec
import com.creativegrpcx.cutetownlife.core.sim.vehicleWorn
import com.creativegrpcx.cutetownlife.core.sim.withDriver
import com.creativegrpcx.cutetownlife.core.ui.BROKEN_DOWN
import com.creativegrpcx.cutetownlife.core.ui.LICENSE_NEEDED
import com.creativegrpcx.cutetownlife.core.ui.NO_LICENSE_LINE
import com.creativegrpcx.cutetownlife.core.ui.NO_VEHICLE_LINE
import com.creativegrpcx.cutetownlife.core.ui.WITH_DRIVER
import com.creativegrpcx.cutetownlife.core.ui.dayLabel
import com.creativegrpcx.cutetownlife.core.ui.firstRideLine
import com.creativegrpcx.cutetownlife.core.ui.leasedFromLine
import com.creativegrpcx.cutetownlife.core.ui.licenseLine
import com.creativegrpcx.cutetownlife.core.ui.mechanicButton
import com.creativegrpcx.cutetownlife.core.ui.parkedLine
import com.creativegrpcx.cutetownlife.core.ui.proLicenseLine
import com.creativegrpcx.cutetownlife.core.ui.repairVehicleButton
import com.creativegrpcx.cutetownlife.core.ui.title
import com.creativegrpcx.cutetownlife.core.ui.vehicleCargoLine
import com.creativegrpcx.cutetownlife.core.ui.vehicleFuelLine

// The vehicles on screen (CTL-1001, CTL-1006, D-1502): the bag's Vehicle tab, the walker's speed and the walk cadence.

/** The Ride button's label (and toast) indoors: riding is outdoors only. */
internal const val RIDE_OUTDOORS = "Ride outdoors"

/** The Vehicle tab's line for a worn vehicle. */
internal const val WORN_VEHICLE_LINE = "Worn: repair it to ride fast"

const val VEHICLE_PANEL_TAG = "vehicle-panel"
const val RIDING_CHIP_TAG = "riding-chip"

/** A card's button: its [label], whether it is [enabled], and [why] not (the engine's refusal in words). */
data class VehicleButton(val label: String, val enabled: Boolean, val why: String? = null)

/**
 * One owned (or leased) vehicle in the bag's Vehicle tab (CTL-1006): the [name], the [condition] 0..100 with its bar
 * [fraction], [conditionLine] ("Condition 86%", or [BROKEN_DOWN] with the condition) in its [tone] (amber below the
 * worn line, red when [broken]), the [fuelLine], the [cargoLine], where it is [parked] (the carport), [leasedLine] for a
 * leased one, [wornLine]; **Ride** / **Get off** ([ride]: "Ride", "Get off", or why not: [RIDE_OUTDOORS],
 * [BROKEN_DOWN], [LICENSE_NEEDED], [WITH_DRIVER]); [repair] while below 100 or broken and not leased, [mechanic] while
 * broken. CTL-1015: a tricycle's or jeepney's [driver] button (**Hire a driver · ₱250 a day**, or **Let go** while
 * [driverHired], with [driverLine] "Driver hired").
 */
data class VehicleCard(
    val kind: VehicleKind,
    val name: String,
    val condition: Int,
    val fraction: Float,
    val conditionLine: String,
    val tone: Tone,
    val fuelLine: String,
    val cargoLine: String,
    val parked: String,
    val leasedLine: String? = null,
    val worn: Boolean = false,
    val wornLine: String? = null,
    val broken: Boolean = false,
    val riding: Boolean = false,
    val ride: VehicleButton,
    val repair: VehicleButton? = null,
    val mechanic: VehicleButton? = null,
    val driver: VehicleButton? = null,
    val driverHired: Boolean = false,
    val driverLine: String? = null,
)

/**
 * The bag's Vehicle tab (CTL-1001, CTL-1006): [empty] is the "No vehicle yet" line (no [cards] then); otherwise a card
 * an owned or leased vehicle, in the table's order. [license] is the driver's license line either way.
 */
data class VehiclePanel(
    val empty: String? = null,
    val license: String = "",
    val cards: List<VehicleCard> = emptyList(),
)

/** [kind]'s name on screen: "Bicycle", "Kariton", "Motorcycle", "Tricycle". */
internal fun vehicleName(kind: VehicleKind): String = kind.title()

/** "30 kg · 12 min across the village": [kind]'s line from its row of the vehicle table ("" when not sold). */
internal fun Tunables.vehicleLine(kind: VehicleKind): String =
    vehicleSpec(kind)?.let { "${it.cargoKg} kg · ${it.minutesAcross} min across the village" } ?: ""

/** The driver's license line (CTL-1006): "Driver's license · since Rainy 4" or "No license: test at the Village Hall". */
internal fun Player.licenseText(): String = license?.let {
    val since = GameDate(it.sinceDay).dayLabel
    // CTL-1015: the professional license (the jeepney's) names itself.
    if (it.professional) proLicenseLine(since) else licenseLine(since)
} ?: NO_LICENSE_LINE

/** [player]'s Vehicle tab; [indoors] disables Ride (a room: riding is outdoors only). */
fun GameState.vehiclePanel(player: Player, indoors: Boolean): VehiclePanel {
    val license = player.licenseText()
    if (player.vehicles.isEmpty()) return VehiclePanel(empty = NO_VEHICLE_LINE, license = license)
    val carport = tunables.hasCarport(player)
    val cards = VehicleKind.entries.mapNotNull { kind ->
        player.vehicles[kind]?.let { vehicleCard(player, it, indoors, carport) }
    }
    return VehiclePanel(license = license, cards = cards)
}

private fun GameState.vehicleCard(player: Player, vehicle: Vehicle, indoors: Boolean, carport: Boolean): VehicleCard {
    val kind = vehicle.kind
    val spec = tunables.vehicleSpec(kind)
    val worn = tunables.vehicleWorn(vehicle) && !vehicle.broken
    val riding = player.riding == kind
    val needsLicense = (spec?.needsLicense == true && player.license == null) ||
        (spec?.professional == true && player.license?.professional != true)
    val ride = when {
        riding -> VehicleButton("Get off", enabled = true)

        player.withDriver(date.day) == kind ->
            VehicleButton(WITH_DRIVER, enabled = false, why = Rejection.WithDriver(kind).message())

        vehicle.broken -> VehicleButton(BROKEN_DOWN, enabled = false, why = Rejection.Broken(kind).message())

        needsLicense -> VehicleButton(LICENSE_NEEDED, enabled = false, why = Rejection.NeedsLicense(kind).message())

        indoors -> VehicleButton(RIDE_OUTDOORS, enabled = false)

        else -> VehicleButton("Ride", enabled = true)
    }
    val repair = if (!vehicle.leased && (vehicle.condition < 100 || vehicle.broken)) {
        val refusal = repairVehicleRefusal(player.id, kind)
        VehicleButton(repairVehicleButton(vehicleRepairPrice(kind)), refusal == null, refusal?.message())
    } else {
        null
    }
    val mechanic = if (vehicle.broken && !vehicle.leased) {
        val refusal = mechanicRefusal(player.id, kind)
        VehicleButton(mechanicButton(mechanicPrice(kind)), refusal == null, refusal?.message())
    } else {
        null
    }
    return VehicleCard(
        kind = kind,
        name = vehicleName(kind),
        condition = vehicle.condition,
        fraction = vehicle.condition / 100f,
        conditionLine = if (vehicle.broken) {
            "$BROKEN_DOWN · condition ${vehicle.condition}%"
        } else {
            "Condition ${vehicle.condition}%"
        },
        tone = when {
            vehicle.broken -> Tone.Danger
            worn -> Tone.Warning
            else -> Tone.Info
        },
        fuelLine = vehicleFuelLine(fuelPrice(kind)),
        cargoLine = spec?.let { vehicleCargoLine(it.cargoKg, it.minutesAcross) } ?: "",
        parked = parkedLine(carport),
        leasedLine = if (vehicle.leased) leasedFromLine(leasePrice(kind)) else null,
        worn = worn,
        wornLine = WORN_VEHICLE_LINE.takeIf { worn },
        broken = vehicle.broken,
        riding = riding,
        ride = ride,
        repair = repair,
        mechanic = mechanic,
        driver = driverButton(player, vehicle),
        driverHired = player.driver?.kind == kind,
        driverLine = player.driverLine(vehicle),
    )
}

/** The bag's Vehicle tab: the license line, then a card a vehicle (condition bar, lines, Ride / Get off, repair). */
@Composable
internal fun VehicleContent(panel: VehiclePanel, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    val scale = CuteTown.scale
    Column(
        Modifier.testTag(VEHICLE_PANEL_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        PixelText(panel.license, color = colors.textSecondary)
        panel.empty?.let {
            PixelText(it, color = colors.textSecondary)
            return@Column
        }
        panel.cards.forEach { card ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.insetFill)
                    .border(scale.dp(1), colors.insetBorder)
                    .padding(scale.dp(Spacing.Space1)),
                verticalArrangement = Arrangement.spacedBy(scale.dp(1)),
            ) {
                PixelText(card.name)
                PixelProgressBar(
                    fraction = card.fraction,
                    contentDescription = card.conditionLine,
                    heightArtPx = 3,
                    // Amber below the worn line, red when broken (CTL-1006), else the usual gauge.
                    level = when (card.tone) {
                        Tone.Info -> GaugeLevel.of(card.fraction).takeIf { it == GaugeLevel.High } ?: GaugeLevel.Mid
                        Tone.Warning -> GaugeLevel.Low
                        Tone.Danger -> GaugeLevel.Critical
                    },
                )
                PixelText(
                    card.conditionLine,
                    color = if (card.tone == Tone.Info) colors.textSecondary else card.tone.color(),
                )
                PixelText(card.cargoLine, color = colors.textSecondary)
                PixelText(card.fuelLine, color = colors.textSecondary)
                PixelText(card.parked, color = colors.textSecondary)
                card.leasedLine?.let { PixelText(it, color = colors.textSecondary) }
                card.wornLine?.let { PixelText(it, color = colors.statusWarning) }
                PixelButton(
                    card.ride.label,
                    { onAction(WorldAction.Ride(if (card.riding) null else card.kind)) },
                    Modifier.fillMaxWidth(),
                    enabled = card.ride.enabled,
                )
                card.driverLine?.let { PixelText(it, color = colors.statusPositive) }
                listOfNotNull(
                    card.repair?.let { it to WorldAction.RepairVehicle(card.kind) },
                    card.mechanic?.let { it to WorldAction.CallMechanic(card.kind) },
                    card.driver?.let {
                        it to if (card.driverHired) WorldAction.FireDriver else WorldAction.HireDriver(card.kind)
                    },
                ).forEach { (button, action) ->
                    button.why?.takeUnless { button.enabled }?.let { PixelText(it, color = colors.textSecondary) }
                    PixelButton(button.label, { onAction(action) }, Modifier.fillMaxWidth(), enabled = button.enabled)
                }
            }
        }
    }
}

/** The first ride's toast for [kind]: "On the bicycle: 12 min across the village." */
internal fun firstRideToast(t: Tunables, kind: VehicleKind): String =
    firstRideLine(kind, t.vehicleSpec(kind)?.minutesAcross ?: t.government.town.vehicles.footCrossMinutes)

/**
 * Tiles crossed for one `Walk(1)` minute-step (CTL-1001, CTL-1002): while riding a vehicle that isn't worn,
 * footTilesPerWalk × footCrossMinutes / its minutes across, rounded (the bicycle 6 × 20 / 12 = 10, the kariton 6); else on
 * foot ([VehicleTunables.footTilesPerWalk]). CTL-1022: on a [wet] day a rain-slowed vehicle's minutes across are the
 * rain's (the bicycle 18: 7 tiles, the kariton 30: 4).
 */
fun tilesPerWalk(player: Player, tunables: Tunables, wet: Boolean = false): Int {
    val v = tunables.government.town.vehicles
    val vehicle = player.ridden ?: return v.footTilesPerWalk
    if (tunables.vehicleWorn(vehicle)) return v.footTilesPerWalk
    val across = tunables.crossMinutes(vehicle.kind, wet) ?: return v.footTilesPerWalk
    return (v.footTilesPerWalk * v.footCrossMinutes + across / 2) / across
}

/**
 * The walker's speed factor (CTL-1001, CTL-1002): footCrossMinutes / the ridden vehicle's minutes across (the bicycle
 * 20 / 12, the kariton 1) while it isn't worn, else 1. CTL-1022: on a [wet] day the rain's minutes (the bicycle 20 / 18).
 */
fun ridingSpeedFactor(player: Player, tunables: Tunables, wet: Boolean = false): Float {
    val v = tunables.government.town.vehicles
    val vehicle = player.ridden ?: return 1f
    val across = tunables.crossMinutes(vehicle.kind, wet)
    return if (across != null && !tunables.vehicleWorn(vehicle)) {
        v.footCrossMinutes.toFloat() / across
    } else {
        1f
    }
}

/** Whether [player]'s ride is slowed by the rain today (CTL-1022): a rain-slowed vehicle, not worn, on a [wet] day. */
fun rainSlowsRide(player: Player, tunables: Tunables, wet: Boolean): Boolean {
    val vehicle = player.ridden ?: return false
    return wet && !tunables.vehicleWorn(vehicle) && tunables.vehicleSpec(vehicle.kind)?.rainSlowed == true
}
