package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.Tunables
import com.creativegrpcx.cutetownlife.core.sim.Vehicle
import com.creativegrpcx.cutetownlife.core.sim.VehicleKind
import com.creativegrpcx.cutetownlife.core.sim.ridden
import com.creativegrpcx.cutetownlife.core.sim.vehicleRepairPrice
import com.creativegrpcx.cutetownlife.core.sim.vehicleSpec
import com.creativegrpcx.cutetownlife.core.sim.vehicleWorn
import com.creativegrpcx.cutetownlife.core.ui.pesos

// The bicycle (CTL-1001, D-1502) on screen: the bag's Vehicle tab, the walker's speed and the walk cadence.

/** The Vehicle tab's text with no vehicle. */
internal const val NO_VEHICLE_LINE = "No vehicle yet. Teddy sells bicycles at the Hardware Store."

/** The Ride button's label (and toast) indoors: riding is outdoors only. */
internal const val RIDE_OUTDOORS = "Ride outdoors"

/** The Vehicle tab's line for a worn bicycle. */
internal const val WORN_VEHICLE_LINE = "Worn: repair it to ride fast"

const val VEHICLE_PANEL_TAG = "vehicle-panel"
const val RIDING_CHIP_TAG = "riding-chip"

/**
 * The bag's Vehicle tab (CTL-1001): [empty] is the "No vehicle yet" line (everything else null then); otherwise the
 * [name], the [condition] 0..100 with its bar [fraction] and [conditionLine] ("Condition 86%"), the [line] ("30 kg · 12 min
 * across the village"), [worn] and its [wornLine], the [repairLine] ("Repair at the Hardware Store · ₱120", while below
 * 100), and the **Ride** / **Get off** button: [action] is "Ride", "Get off", or [RIDE_OUTDOORS] (disabled) indoors.
 */
data class VehiclePanel(
    val empty: String? = null,
    val kind: VehicleKind? = null,
    val name: String = "",
    val condition: Int = 0,
    val fraction: Float = 0f,
    val conditionLine: String = "",
    val line: String = "",
    val worn: Boolean = false,
    val wornLine: String? = null,
    val repairLine: String? = null,
    val riding: Boolean = false,
    val action: String = "",
    val canAct: Boolean = false,
)

/** [kind]'s name on screen: "Bicycle", "Kariton", "Motorcycle", "Tricycle". */
internal fun vehicleName(kind: VehicleKind): String = kind.name.lowercase().replaceFirstChar { it.uppercase() }

/** "30 kg · 12 min across the village": [kind]'s line from its row of the vehicle table ("" when not sold). */
internal fun Tunables.vehicleLine(kind: VehicleKind): String =
    vehicleSpec(kind)?.let { "${it.cargoKg} kg · ${it.minutesAcross} min across the village" } ?: ""

/**
 * The vehicle the bag's Vehicle tab shows (CTL-1002): the one ridden, else the bicycle, else the first owned. CTL-1006
 * lists every owned vehicle.
 */
internal fun Player.shownVehicle(): Vehicle? = ridden ?: vehicles[VehicleKind.BICYCLE] ?: vehicles.values.firstOrNull()

/** [player]'s Vehicle tab; [indoors] disables Ride (a room: riding is outdoors only). */
fun GameState.vehiclePanel(player: Player, indoors: Boolean): VehiclePanel {
    val vehicle = player.shownVehicle() ?: return VehiclePanel(empty = NO_VEHICLE_LINE)
    val worn = tunables.vehicleWorn(vehicle)
    val riding = player.riding == vehicle.kind
    return VehiclePanel(
        kind = vehicle.kind,
        name = vehicleName(vehicle.kind),
        condition = vehicle.condition,
        fraction = vehicle.condition / 100f,
        conditionLine = "Condition ${vehicle.condition}%",
        line = tunables.vehicleLine(vehicle.kind),
        worn = worn,
        wornLine = WORN_VEHICLE_LINE.takeIf { worn },
        repairLine = "Repair at the Hardware Store · ${pesos(vehicleRepairPrice(vehicle.kind))}"
            .takeIf { vehicle.condition < 100 },
        riding = riding,
        action = when {
            riding -> "Get off"
            indoors -> RIDE_OUTDOORS
            else -> "Ride"
        },
        canAct = riding || !indoors,
    )
}

/** The bag's Vehicle tab: the picture-less card, the condition bar and **Ride** / **Get off**. */
@Composable
internal fun VehicleContent(panel: VehiclePanel, onAction: (WorldAction) -> Unit) {
    val colors = CuteTown.colors
    Column(
        Modifier.testTag(VEHICLE_PANEL_TAG),
        verticalArrangement = Arrangement.spacedBy(CuteTown.scale.dp(Spacing.Space1)),
    ) {
        panel.empty?.let {
            PixelText(it, color = colors.textSecondary)
            return@Column
        }
        PixelText(panel.name)
        PixelProgressBar(
            fraction = panel.fraction,
            contentDescription = panel.conditionLine,
            heightArtPx = 3,
        )
        PixelText(panel.conditionLine, color = if (panel.worn) colors.statusWarning else colors.textSecondary)
        PixelText(panel.line, color = colors.textSecondary)
        panel.wornLine?.let { PixelText(it, color = colors.statusWarning) }
        panel.repairLine?.let { PixelText(it, color = colors.textSecondary) }
        PixelButton(
            panel.action,
            { onAction(WorldAction.Ride(if (panel.riding) null else panel.kind)) },
            Modifier.fillMaxWidth(),
            enabled = panel.canAct,
        )
    }
}

/** The first ride's toast: "On the bicycle: 12 min across the village." */
internal fun firstRideToast(t: Tunables, kind: VehicleKind): String =
    "On the ${vehicleName(kind).lowercase()}: ${t.vehicleSpec(kind)?.minutesAcross} min across the village."

/** The HUD chip's words while riding (CTL-1001). */
internal const val RIDING_CHIP_TEXT = "On the bicycle"

/**
 * Tiles crossed for one `Walk(1)` minute-step (CTL-1001, CTL-1002): while riding a vehicle that isn't worn,
 * footTilesPerWalk × footCrossMinutes / its minutesAcross, rounded (the bicycle 6 × 20 / 12 = 10, the kariton 6); else on
 * foot ([VehicleTunables.footTilesPerWalk]).
 */
fun tilesPerWalk(player: Player, tunables: Tunables): Int {
    val v = tunables.government.town.vehicles
    val vehicle = player.ridden ?: return v.footTilesPerWalk
    val spec = tunables.vehicleSpec(vehicle.kind)
    if (spec == null || tunables.vehicleWorn(vehicle)) return v.footTilesPerWalk
    return (v.footTilesPerWalk * v.footCrossMinutes + spec.minutesAcross / 2) / spec.minutesAcross
}

/**
 * The walker's speed factor (CTL-1001, CTL-1002): footCrossMinutes / the ridden vehicle's minutesAcross (the bicycle
 * 20 / 12, the kariton 1) while it isn't worn, else 1. [player]'s state alone decides.
 */
fun ridingSpeedFactor(player: Player, tunables: Tunables): Float {
    val v = tunables.government.town.vehicles
    val vehicle = player.ridden ?: return 1f
    val spec = tunables.vehicleSpec(vehicle.kind)
    return if (spec != null && !tunables.vehicleWorn(vehicle)) {
        v.footCrossMinutes.toFloat() / spec.minutesAcross
    } else {
        1f
    }
}
