package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.DATE_BEATS
import com.creativegrpcx.cutetownlife.core.sim.DatePlace

/** A date place as the date sheet names it (CTL-900, D-1302). */
fun DatePlace.title(): String = when (this) {
    DatePlace.RIVERSIDE_SUNSET -> "Riverside at sunset"
    DatePlace.EATERY_DINNER -> "Dinner at the eatery"
    DatePlace.PLAZA_STROLL -> "Stroll at the plaza"
}

/** A romance candidate's yes when jewelry asks them out (D-1302). */
const val ASK_OUT_YES = "A bracelet? For me? ...Yes."

/**
 * The kind no to an ask (D-1302): the villager dates another player ([playerDates] null), or the player already dates
 * [playerDates] (their name).
 */
fun askOutNo(playerDates: String?): String =
    if (playerDates == null) "I'm seeing someone. Still friends?" else "Aren't you seeing $playerDates? Still friends."

/** What one place's date says around the partner's own replies: the setting, the opening, the beats' other replies. */
private class PlaceWords(
    val setting: String,
    val opening: List<SceneLine>,
    val beatLines: List<String>,
    val otherReplies: List<String>,
    val closingBetter: String,
    val closingOther: String,
)

private fun them(text: String) = SceneLine(SceneSpeaker.VILLAGER, text)

private fun you(text: String) = SceneLine(SceneSpeaker.YOU, text)

private val PLACES: Map<DatePlace, PlaceWords> = mapOf(
    DatePlace.RIVERSIDE_SUNSET to PlaceWords(
        setting = "The riverside, at sunset",
        opening = listOf(them("Look at the river. It's all gold tonight."), you("I'm glad you came.")),
        beatLines = listOf("So, what's on your mind tonight?", "Tell me something nice before the sun goes."),
        otherReplies = listOf("Just work, honestly.", "The river's a bit loud tonight."),
        closingBetter = "You always remember the little things. Same time soon?",
        closingOther = "Ha. Still, I'm glad we came. Same time soon?",
    ),
    DatePlace.EATERY_DINNER to PlaceWords(
        setting = "Mel's eatery, dinner for two",
        opening = listOf(them("Mel gave us the table by the window."), you("Only the best for you.")),
        beatLines = listOf("So, what are we having?", "Mel is watching us. Say something sweet."),
        otherReplies = listOf("Whatever's cheapest, I guess.", "Is she? I hadn't noticed."),
        closingBetter = "Dinner with you is my favourite part of the week.",
        closingOther = "Ha. Mel's grinning anyway. Thank you for dinner.",
    ),
    DatePlace.PLAZA_STROLL to PlaceWords(
        setting = "The plaza, an evening stroll",
        opening = listOf(them("The lamps are on. I love the plaza at night."), you("Walk with me a while?")),
        beatLines = listOf("What made you smile today?", "Shall we go round the fountain once more?"),
        otherReplies = listOf("Not much. It was a long day.", "Sure, if you're not tired."),
        closingBetter = "You make an ordinary walk feel like a festival.",
        closingOther = "One more round, then. Thank you for the walk.",
    ),
)

/**
 * Each candidate's better replies, a place's two beats each: every one names something they love or like (core:sim's
 * VillagerTastes, CTL-897: Dante stone, iron and dishes; Ivy chicken soup, dishes, eggs; Paolo the fruit shake,
 * snacks, braised pork; Celine eggs, rice, corn, snacks; Raf grilled fish, fish, pork; Mika amethyst, quartz, snacks: likes since CTL-963).
 */
private val BETTER: Map<String, Map<DatePlace, List<String>>> = mapOf(
    "dante" to mapOf(
        DatePlace.RIVERSIDE_SUNSET to listOf(
            "A warm stew from Mel's after this. You love her cooking.",
            "I found good river stone for your next wall.",
        ),
        DatePlace.EATERY_DINNER to listOf(
            "The vegetable stew for you. Mel's cooking is your favourite.",
            "I brought you an iron bar. Don't laugh, it's a good one.",
        ),
        DatePlace.PLAZA_STROLL to listOf(
            "That old stone wall. You'd build it better.",
            "Let's get you something warm from Mel's after.",
        ),
    ),
    "ivy" to mapOf(
        DatePlace.RIVERSIDE_SUNSET to listOf(
            "Hot chicken soup after this. Nurse's orders.",
            "I saved you some fresh eggs from the coop.",
        ),
        DatePlace.EATERY_DINNER to listOf(
            "The chicken soup is yours. You've earned it.",
            "You look after everyone. Tonight Mel looks after you.",
        ),
        DatePlace.PLAZA_STROLL to listOf(
            "Thinking of a bowl of chicken soup for you after.",
            "I'll bring you fresh eggs tomorrow morning.",
        ),
    ),
    "paolo" to mapOf(
        DatePlace.RIVERSIDE_SUNSET to listOf(
            "I brought you a fruit shake. Your favourite.",
            "Next festival, the snacks are on me.",
        ),
        DatePlace.EATERY_DINNER to listOf(
            "A fruit shake for you, and the braised pork.",
            "Save room. I'll find you a festival snack.",
        ),
        DatePlace.PLAZA_STROLL to listOf(
            "Fruit shake first? I know you need one.",
            "The food carts come back at the festival. My treat.",
        ),
    ),
    "celine" to mapOf(
        DatePlace.RIVERSIDE_SUNSET to listOf(
            "I brought fresh eggs for your morning baking.",
            "My corn's coming in. I'll save you the best.",
        ),
        DatePlace.EATERY_DINNER to listOf(
            "The fried egg rice for you. Eggs make you happy.",
            "I'll bring you corn for that new bread of yours.",
        ),
        DatePlace.PLAZA_STROLL to listOf(
            "Fresh eggs at your bakery door tomorrow. Promise.",
            "Let's try every snack at the next festival.",
        ),
    ),
    "raf" to mapOf(
        DatePlace.RIVERSIDE_SUNSET to listOf(
            "I'll catch you a fish right here. For grilling.",
            "Grilled fish at Mel's after? My treat.",
        ),
        DatePlace.EATERY_DINNER to listOf(
            "The grilled fish, for you. Mel does it best.",
            "Order the pork too. You've driven all day.",
        ),
        DatePlace.PLAZA_STROLL to listOf(
            "Thinking of grilled fish from Mel's after our walk.",
            "I'll bring you my best catch tomorrow.",
        ),
    ),
    "mika" to mapOf(
        DatePlace.RIVERSIDE_SUNSET to listOf(
            "I found an amethyst in the cave. It's for you.",
            "The water's the colour of your amethysts.",
        ),
        DatePlace.EATERY_DINNER to listOf(
            "I'll bring you quartz for your desk. You said you liked it.",
            "Dessert's a festival snack. I saved you one.",
        ),
        DatePlace.PLAZA_STROLL to listOf(
            "A snack from the carts. Your favourite part of festivals.",
            "I found quartz today. It made me think of you.",
        ),
    ),
)

/** The romance candidates with date words (CTL-900): every one of core:model's Villagers.ROMANCE. */
val VILLAGERS_WITH_DATE_SCENES: List<String> = BETTER.keys.toList()

/**
 * The words of a date with [villagerId] at [place] (CTL-900, D-1302's small scene, as a heart scene's): the place's
 * setting and two opening lines, then [DATE_BEATS] beats whose better reply (naming something the partner loves or
 * likes) stands at the index core:sim's `dateBetter` rolled ([better], one 0/1 a beat), and the closing line that
 * answers the last reply. Null for a villager who can't be dated, or [better] of the wrong shape.
 */
fun dateScene(villagerId: String, place: DatePlace, better: List<Int>): HeartScene? {
    val own = BETTER[villagerId]?.get(place) ?: return null
    val words = PLACES.getValue(place)
    if (better.size != DATE_BEATS || better.any { it != 0 && it != 1 }) return null
    val beats = List(DATE_BEATS) { i ->
        val replies = if (better[i] ==
            0
        ) {
            listOf(own[i], words.otherReplies[i])
        } else {
            listOf(words.otherReplies[i], own[i])
        }
        SceneBeat(words.beatLines[i], replies, better[i])
    }
    return HeartScene(
        setting = words.setting,
        opening = words.opening,
        beats = beats,
        closingBetter = words.closingBetter,
        closingOther = words.closingOther,
    )
}
