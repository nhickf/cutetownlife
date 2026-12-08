package com.creativegrpcx.cutetownlife.core.model

/**
 * A place in the village that a fix request (CTL-891, D-903) sends a player to mend: its [id] (the map object's
 * `spot`), its [name] in a sentence ("the plaza fence") and the villager id of who posts the request ([requester]).
 */
data class FixSpot(val id: String, val name: String, val requester: String)

/** The village's fix spots (CTL-891, DECISIONS 2026-12-08). Pure data, no rules. */
object FixSpots {
    /** Every fix spot, in the ticket's order. */
    val ALL: List<FixSpot> = listOf(
        FixSpot("plaza-fence", "the plaza fence", "pilar"),
        FixSpot("market-roof", "the market roof", "rudy"),
        FixSpot("bridge-rail", "the bridge rail", "joel"),
        FixSpot("hall-window", "the hall window", "teddy"),
        FixSpot("farm-fence", "the farm fence", "carmen"),
    )

    private val byId: Map<String, FixSpot> = ALL.associateBy { it.id }

    /** The fix spot with [id], or null. */
    fun byId(id: String): FixSpot? = byId[id]
}
