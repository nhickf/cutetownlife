package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.sim.GiftReaction

/**
 * What one villager says (CTL-863, D-701, D-703): a greeting for a clear, a rainy and a storm-warning day, a line for
 * each way they take a gift, the [again] line after today's gift, the [birthday] greeting, and the [possessive]
 * ("Her", "His") for the gift picker's birthday banner. English, one line each, at most [MAX_LINE] characters.
 */
data class VillagerLines(
    val clear: String,
    val rainy: String,
    val storm: String,
    val loved: String,
    val liked: String,
    val neutral: String,
    val disliked: String,
    val again: String,
    val birthday: String,
    val possessive: String,
) {
    /** The line for a gift they [reaction] to. */
    fun reaction(reaction: GiftReaction): String = when (reaction) {
        GiftReaction.LOVED -> loved
        GiftReaction.LIKED -> liked
        GiftReaction.NEUTRAL -> neutral
        GiftReaction.DISLIKED -> disliked
    }

    /** Every line, for checks. */
    val all: List<String> get() = listOf(clear, rainy, storm, loved, liked, neutral, disliked, again, birthday)

    companion object {
        /** The longest a line may be, so it fits the talk box in two or three rows. */
        const val MAX_LINE = 70
    }
}

private val PILAR = VillagerLines(
    clear = "Good morning, dear. The chapel bell rang so sweetly today.",
    rainy = "Rain on the roof, dear. Come in and sit a while.",
    storm = "A storm is coming, dear. Bring in what you can.",
    loved = "Oh, my favourite! You remembered, dear.",
    liked = "Oh, that's kind of you, dear.",
    neutral = "Thank you, dear. You didn't have to.",
    disliked = "Oh... I don't really care for it. Thank you anyway.",
    again = "Thank you again, dear. One gift is plenty.",
    birthday = "You came on my birthday, dear! How lovely.",
    possessive = "Her",
)

private val TEDDY = VillagerLines(
    clear = "Tools, stalls, houses. Mind what you spend.",
    rainy = "Rain's good for business. Wet tools wear faster.",
    storm = "Storm's coming. Check your tools before it lands.",
    loved = "Iron! That's worth more than it looks. Thanks.",
    liked = "Good stuff. I can use that, and it's free.",
    neutral = "Thanks. I'll find a shelf for it.",
    disliked = "Fish? In my shop? ...Thanks, I suppose.",
    again = "Once a day is plenty. I'll be counting.",
    birthday = "My birthday? Don't spend too much on me.",
    possessive = "His",
)

private val RUDY = VillagerLines(
    clear = "Up at four, as always. Prices are fair this morning.",
    rainy = "Rain keeps the crowd small. Prices will hold.",
    storm = "Storm coming. Prices will jump. Stock up early.",
    loved = "Cold and sweet! You know me too well.",
    liked = "Fresh and good. I know a fair gift when I see one.",
    neutral = "Thanks. I'd put a price on it, but thanks.",
    disliked = "Not for me. I can't sell it, either.",
    again = "You already gave me one today. Nice try.",
    birthday = "A birthday at the market! Prices stay the same.",
    possessive = "His",
)

private val CARMEN = VillagerLines(
    clear = "A good day starts with a plan. What's yours?",
    rainy = "A wet day is a day to do the books.",
    storm = "Storm warning. Save something and insure the rest.",
    loved = "A fruit shake! That fits my plan perfectly.",
    liked = "How thoughtful. I'll put it to good use.",
    neutral = "Thank you. I'll note it in the ledger.",
    disliked = "Oh. That was not in my plans. Thank you.",
    again = "Already gifted today. It's on the schedule, dear.",
    birthday = "My birthday is in the plan. Yours too, someday.",
    possessive = "Her",
)

private val MEL = VillagerLines(
    clear = "Hungry? Sit down, the pot's still warm.",
    rainy = "Soup weather! Come in out of the wet.",
    storm = "Storm's coming. I'll cook for everyone tonight.",
    loved = "Gold! Look at that shine. I'll cook it right.",
    liked = "That'll go in the pot. Thank you!",
    neutral = "Thanks, I'll find something to cook with it.",
    disliked = "Clay? I can't cook that. Thanks, I guess.",
    again = "You've fed me enough today. Now sit and eat!",
    birthday = "My birthday! Everyone eats well today.",
    possessive = "Her",
)

private val RAMON = VillagerLines(
    clear = "Hmph. Forge is hot. Don't stand in the way.",
    rainy = "Rain. Good for the fire, bad for the knees.",
    storm = "Storm. Tie everything down. Don't make me say it twice.",
    loved = "Silver. Good. ...Thanks.",
    liked = "That'll do. Useful.",
    neutral = "Hmph. Thanks.",
    disliked = "I don't want that. Take it away. ...Fine, keep it.",
    again = "Once a day is enough. Go on.",
    birthday = "Birthday? Hmph. Don't make a fuss.",
    possessive = "His",
)

private val JOEL = VillagerLines(
    clear = "Psst. Heard the news yet? Nice weather, anyway.",
    rainy = "Rainy day, slow day. Perfect for rumours.",
    storm = "Storm's coming, and I heard it first. Don't tell anyone.",
    loved = "Grilled fish! I won't tell a soul. Much.",
    liked = "Ooh, shiny. Now that's worth a rumour.",
    neutral = "Thanks! I'd tell you what I heard, but...",
    disliked = "Pumpkin? Ugh. ...I mean, thank you.",
    again = "Two gifts a day? Now people will talk.",
    birthday = "Birthday! Free drinks for the whole village. Kidding.",
    possessive = "His",
)

private val LINES: Map<String, VillagerLines> = mapOf(
    "pilar" to PILAR,
    "teddy" to TEDDY,
    "rudy" to RUDY,
    "carmen" to CARMEN,
    "mel" to MEL,
    "ramon" to RAMON,
    "joel" to JOEL,
)

/** What [villagerId] says, or null for a villager who doesn't stand in the world yet. */
fun villagerLines(villagerId: String): VillagerLines? = LINES[villagerId]

/** The villagers with lines, in the roster's order (for checks). */
val VILLAGERS_WITH_LINES: List<String> = LINES.keys.toList()
