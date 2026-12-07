package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Calendar
import com.creativegrpcx.cutetownlife.core.model.ContestKind
import com.creativegrpcx.cutetownlife.core.model.Festival

/** The festival whose contest is held in the cooperative room (D-901): the Rainy Day Bazaar is indoors. */
const val INDOOR_FESTIVAL = "Rainy Day Bazaar"

/** Where [festival] is held (CTL-868): "the cooperative" for the Rainy Day Bazaar, else "the plaza". */
fun festivalVenue(festival: Festival): String = if (festival.name == INDOOR_FESTIVAL) "the cooperative" else "the plaza"

/** The festival named [name] in the calendar, or null. */
fun festivalNamed(name: String): Festival? = Calendar.festivals.firstOrNull { it.name == name }

/** "the Rice-planting race", "the Best crop contest": how a sentence names [festival]'s contest. */
fun festivalContestPhrase(festival: Festival): String {
    val contest = festival.contest
    return if (contest.kind == ContestKind.JUDGED) "the ${contest.name} contest" else "the ${contest.name}"
}

/** "Rice-planting race at the plaza, 12:00 to 18:00" (the calendar's day detail, CTL-868). */
fun festivalContestLine(festival: Festival): String =
    "${festival.contest.name} at ${festivalVenue(festival)}, 12:00 to 18:00"
