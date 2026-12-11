package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.VehicleKind

// Hauling and leasing out on screen (CTL-1016, D-1503): the Deliveries board, Load and Deliver, the cargo chip, the
// Vehicles tab's lease-out rows and the night's boundary lines. Every line ≤ VEHICLE_MAX_LINE characters (HaulTextsTest).

// ---- The requests board ----

/** The jobs board's request kind chips: every request, or only the hauls. */
const val ALL_REQUESTS: String = "All"
const val DELIVERIES: String = "Deliveries"

/** The Deliveries chips: only the hauls the ridden vehicle holds, or every haul. */
const val FITS_MY_VEHICLE: String = "Fits my vehicle"
const val ALL_DELIVERIES: String = "All"

/** A haul card's title: "Haul 120 kg rice". */
fun haulTitle(kg: Long, good: String): String = "Haul $kg kg ${good.lowercase()}"

/** A haul's from and to: "Market → Eatery". */
fun haulRoute(from: String, to: String): String = "$from → $to"

/** A haul's from or to place as it reads: the village places by name, the quarry "Quarry". */
fun haulPlace(place: String): String = if (place == "quarry") "Quarry" else place

/** A haul card's cargo line when the ridden vehicle holds it: "Fits your tricycle (150 kg)". */
fun haulFitsLine(kind: VehicleKind, cargoKg: Int): String = "Fits your ${kind.noun()} ($cargoKg kg)"

/** A haul card's cargo line when it doesn't: "Needs 120 kg of cargo". */
fun haulNeedsCargo(kg: Long): String = "Needs $kg kg of cargo"

/** A haul card's cargo line on foot, and the Load / Deliver button's reason. */
const val RIDE_A_VEHICLE: String = "Ride a vehicle"

/** The toast a too-small vehicle gets: "Needs 120 kg of cargo; your bicycle holds 30 kg." */
fun tooSmallDetail(kg: Long, kind: VehicleKind, cargoKg: Int): String =
    "${haulNeedsCargo(kg)}; your ${kind.noun()} holds $cargoKg kg."

/** The toast on foot. */
const val RIDE_TO_HAUL: String = "Ride a vehicle with room for the load."

/** A loaded haul's card line: "Loaded · deliver to the Eatery". */
fun haulLoadedLine(to: String): String = "Loaded · deliver to ${haulPlace(to)}"

/** A loaded haul's button (it can't be dropped). */
const val LOADED: String = "Loaded"

/** The Deliveries list when the board has none. */
const val NO_DELIVERIES: String = "No deliveries on the board. Villagers post one some mornings."

/** The Fits list when none fits what the player rides (or on foot). */
const val NO_DELIVERIES_FIT: String = "No delivery fits what you ride. Tap All to see them."

// ---- Load and Deliver ----

/** The toast after loading: "Loaded 120 kg rice. Take it to the Eatery." */
fun haulLoadedToast(kg: Long, good: String, to: String): String =
    "Loaded $kg kg ${good.lowercase()}. Take it to ${haulPlace(to)}."

/** The toast after delivering: "Delivered: Rosa paid ₱180. +10 Labor XP". */
fun haulDoneToast(villager: String, pay: Long, xp: Int): String =
    "Delivered: $villager paid ${pesos(pay)}. +$xp Labor XP"

/** The HUD chip while a haul is loaded: "Cargo 120 / 150 kg" riding, "Cargo 120 kg" on foot. */
fun cargoChip(kg: Long, cargoKg: Int?): String = if (cargoKg == null) "Cargo $kg kg" else "Cargo $kg / $cargoKg kg"

/** The toast when a delivery's place isn't this one: "Not here: deliver to the Eatery." */
fun notHereDetail(place: String): String = "Not here: this load goes to ${haulPlace(place)}."

// ---- Leasing out (the Hardware Store's Vehicles tab) ----

/** The lease-out row's name. */
const val LEASE_IT_OUT: String = "Lease it out"

/** The lease-out row's line. */
const val LEASE_OUT_LINE: String = "Another player rides it and pays you each night."

/** The lease-out row's button: "Offer · ₱300 a day". */
fun leaseOutButton(pesosPerDay: Long): String = "Offer · ${pesos(pesosPerDay)} a day"

/** The boundary stepper's buttons: "−₱50" / "+₱50". */
fun boundaryDown(step: Long): String = "−${pesos(step)}"
fun boundaryUp(step: Long): String = "+${pesos(step)}"

/** The boundary's allowed range: "₱200 to ₱400 a day". */
fun boundaryRangeLine(min: Long, max: Long): String = "${pesos(min)} to ${pesos(max)} a day"

/** The open offer's row: "Offered · ₱300 a day". */
fun leaseOfferedLine(pesosPerDay: Long): String = "Offered · ${pesos(pesosPerDay)} a day"

/** The open offer's button. */
const val WITHDRAW: String = "Withdraw"

/** A tricycle out with another player: "Leased to Kai · ₱300 a day". */
fun leasedToLine(lessee: String, pesosPerDay: Long): String = "Leased to $lessee · ${pesos(pesosPerDay)} a day"

/** A tricycle back from a lease, home in the morning: "Back from Kai tomorrow morning". */
fun backTomorrowLine(lessee: String): String = "Back from $lessee tomorrow morning"

/** Another player's offer as a lease row's name: "Mara's tricycle". */
fun playersVehicle(owner: String, kind: VehicleKind): String = "$owner's ${kind.noun()}"

/** Another player's offer's line: "Condition 88% · 150 kg · ₱30 fuel a day ridden". */
fun playerLeaseLine(condition: Int, cargoKg: Int, fuelPesos: Long): String =
    "Condition $condition% · $cargoKg kg · ${pesos(fuelPesos)} fuel a day ridden"

/** Leasing another player's tricycle: "Leasing · ₱250 a night to Mara". */
fun leasingFromLine(owner: String, pesosPerDay: Long): String = "Leasing · ${pesos(pesosPerDay)} a night to $owner"

/** The tricycle row once one is owned: "Buy another · ₱18,000". */
fun buyAnotherButton(price: Long): String = "Buy another · ${pesos(price)}"

/** The question before ending another player's lease: "Mara gets the tricycle back. ₱250 is still paid tonight." */
fun endPlayerLeaseMessage(owner: String, kind: VehicleKind, pesosPerDay: Long): String =
    "$owner gets the ${kind.noun()} back. ${pesos(pesosPerDay)} is still paid tonight."

/** The tricycle row's fleet note: "Fleet 2 of 3". */
fun fleetLine(owned: Int, max: Int): String = "Fleet $owned of $max"

/** The toast after offering: "Your tricycle is on offer at ₱300 a day." */
fun leaseOfferedToast(kind: VehicleKind, pesosPerDay: Long): String =
    "Your ${kind.noun()} is on offer at ${pesos(pesosPerDay)} a day."

/** The toast after withdrawing. */
const val LEASE_WITHDRAWN: String = "Your lease offer is down."

/** The toast after leasing another player's: "You lease Mara's tricycle at ₱250 a day." */
fun leasedFromToast(owner: String, kind: VehicleKind, pesosPerDay: Long): String =
    "You lease ${playersVehicle(owner, kind)} at ${pesos(pesosPerDay)} a day."

// ---- The night summary ----

/** A boundary a lessee paid the player: "Boundary from Kai". */
fun boundaryFromLine(lessee: String): String = "Boundary from $lessee"

/** A boundary the player paid an owner: "Boundary to Mara". */
fun boundaryToLine(owner: String): String = "Boundary to $owner"

/** The hauls' pay, out of the requests' pay. */
const val DELIVERIES_LINE: String = "Deliveries"
