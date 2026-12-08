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

// CTL-897: the six romance candidates. Friendly and warm; nothing romantic before dating (CTL-899).

private val DANTE = VillagerLines(
    clear = "Good light for sawing today. Teddy's got me on a new shed.",
    rainy = "Rain swells the wood. I'll measure twice today.",
    storm = "Storm's coming. I'll be up on roofs after it, count on it.",
    loved = "Now that's a gift a carpenter remembers. Salamat.",
    liked = "This'll come in handy. Thanks, really.",
    neutral = "Thanks. I'll find a use for it somewhere.",
    disliked = "Fish? Ah... I'll pass it to Raf. No offence.",
    again = "One gift's plenty. Save the rest for yourself.",
    birthday = "You remembered my birthday? Well, I'm touched.",
    possessive = "His",
)

private val IVY = VillagerLines(
    clear = "Morning! Drink water and wear a hat out in the field.",
    rainy = "Rainy days bring coughs. Keep dry, okay?",
    storm = "Storm warning. Stock up on water and stay indoors when it lands.",
    loved = "Chicken soup! That's exactly what I needed. Thank you.",
    liked = "Oh, this is lovely. Thank you for thinking of me.",
    neutral = "Thank you. That's kind of you.",
    disliked = "Coal? ...I'll wash my hands after. But thank you.",
    again = "You've already been kind today. Save the rest.",
    birthday = "A birthday visit! You just made my whole shift.",
    possessive = "Her",
)

private val PAOLO = VillagerLines(
    clear = "Library's wifi is up today. Small miracles, po.",
    rainy = "Rain on the roof is the best background noise for coding.",
    storm = "Storm's coming. I've backed up everything twice.",
    loved = "A fruit shake? You just fixed my whole afternoon.",
    liked = "Nice! Fuel for the next deadline. Thanks.",
    neutral = "Oh, thanks. That's thoughtful.",
    disliked = "Clay? My keyboard is scared. ...Thanks, though.",
    again = "Two gifts a day? I can't keep up with that.",
    birthday = "You came for my birthday? Okay, I'm logging off.",
    possessive = "His",
)

private val CELINE = VillagerLines(
    clear = "Pandesal's fresh! I was up at three, but it's worth it.",
    rainy = "Rainy mornings sell the most bread. Everyone wants warm.",
    storm = "Storm's coming. I'll bake extra for the evacuation centre.",
    loved = "Eggs! Fresh ones too. You know a baker's heart.",
    liked = "Ooh, I can bake with this. Thank you!",
    neutral = "Thank you! That's sweet of you.",
    disliked = "Fish near my dough? Oh no. ...Thank you, though.",
    again = "Another one? Come by tomorrow, I'll save you a roll.",
    birthday = "My birthday! Have a bun, I insist.",
    possessive = "Her",
)

private val RAF = VillagerLines(
    clear = "Need a ride? Kidding. The bridge is my office today.",
    rainy = "Rain means fares. Everyone suddenly needs a tricycle.",
    storm = "Storm's coming. I'll do one last run, then tie her down.",
    loved = "Grilled fish! You're my favourite passenger now.",
    liked = "Nice one. That's lunch sorted. Thanks!",
    neutral = "Thanks, boss. Appreciate it.",
    disliked = "Clay? My seats are clean, you know. ...Thanks.",
    again = "Easy there. One gift a day, I'm not going anywhere.",
    birthday = "You remembered! Free ride to the plaza, today only.",
    possessive = "His",
)

private val MIKA = VillagerLines(
    clear = "Any news for the Village Daily? I need a scoop by noon.",
    rainy = "Rainy days are slow news days. Tell me something good.",
    storm = "Storm's coming. I'm writing the warning for tomorrow's paper.",
    loved = "Is this amethyst? It's beautiful. Front page beautiful.",
    liked = "Ooh, thank you! That's going in my notes.",
    neutral = "Thanks! I'll mention you in the paper. Maybe.",
    disliked = "Coal... my notebook's all smudged now. Thanks?",
    again = "Two gifts? People will start writing about you.",
    birthday = "You came on my birthday! That's the headline today.",
    possessive = "Her",
)

// CTL-920: the last seven, in character (sprint-14). Their gifts: CTL-920's tastes table.
private val ROSA = VillagerLines(
    clear = "Good day. One day that road gets rebuilt, mark my words.",
    rainy = "Rain again. The road floods, and the council talks.",
    storm = "A storm is coming. Tie down what you can. The hall stays open.",
    loved = "Rice cake! Just like my mother's. Thank you, truly.",
    liked = "That's thoughtful. The Chief thanks you.",
    neutral = "Thank you. I'll put it on my desk.",
    disliked = "Raw ore? Take it to the junkshop, not the Chief.",
    again = "One gift a day is plenty. I won't be bribed.",
    birthday = "You remembered my birthday? Ben never does.",
    possessive = "Her",
)

private val BEN = VillagerLines(
    clear = "Morning! Great day for a vote. Any vote! Ha!",
    rainy = "Rain! Good for the rice, bad for my speeches!",
    storm = "Storm's coming! Rosa's worried. I'm worried too. Quietly.",
    loved = "Ha! My favourite! You'd win any election with this.",
    liked = "Pork! Now that's a gift a councilor can respect.",
    neutral = "Well, thank you! I'll mention you at the next meeting.",
    disliked = "Pumpkin? Don't tell Rosa I made this face.",
    again = "Another one? People will say you're buying my vote!",
    birthday = "My birthday! Tell Rosa. Loudly. She'll pretend to forget.",
    possessive = "His",
)

private val LITA = VillagerLines(
    clear = "Morning! Have you eaten? Drink water, it's warm today.",
    rainy = "Rainy day. Stay dry, or you'll catch a cold.",
    storm = "A storm is coming. Stock rice, water and candles, please.",
    loved = "Chicken soup! Now who's taking care of whom? Thank you.",
    liked = "That's good food. Eat some yourself too, okay?",
    neutral = "Thank you, dear. Are you sleeping enough?",
    disliked = "Fried food? Not good for the heart. Yours or mine.",
    again = "You gave me something already. Save it for yourself.",
    birthday = "My birthday? Ivy forgot, but you didn't. Thank you.",
    possessive = "Her",
)

private val TOMAS = VillagerLines(
    clear = "Morning. Quiet night. Mostly.",
    rainy = "Rain hides footsteps. I hear them anyway.",
    storm = "Storm's coming. I'll walk the river tonight.",
    loved = "Grilled fish. ...Thank you. That means a lot.",
    liked = "Good. I'll have it on my rounds.",
    neutral = "Hm. Thanks.",
    disliked = "Sweets. Not for me. I won't say who likes them.",
    again = "One is enough. I'll remember you gave it.",
    birthday = "Who told you? ...Thank you. I won't ask.",
    possessive = "His",
)

private val IRIS = VillagerLines(
    clear = "Hello! The library's open. Quiet voices, big ideas.",
    rainy = "Rain is the best reading weather. Want a book?",
    storm = "A storm is coming. I'm wrapping the old books in plastic.",
    loved = "Oh! Is this real? I have to catalogue it right away!",
    liked = "How kind. I'll read better with a full stomach.",
    neutral = "Thank you. I'll find a shelf for it.",
    disliked = "Oh. I'm not sure what to file this under.",
    again = "Another one? Borrowing limit is one a day, I'm afraid.",
    birthday = "You found my birthday? You'd make a fine researcher.",
    possessive = "Her",
)

private val JOY = VillagerLines(
    clear = "Good morning! The little ones are singing already.",
    rainy = "Rainy day! We're painting puddles at day care.",
    storm = "A storm's coming. The children stay with family tonight.",
    loved = "A shake! Tastes like mangoes. You made my whole day!",
    liked = "Ooh, a treat! I'll share it. Maybe. Some of it.",
    neutral = "Thank you! The kids will want to see it.",
    disliked = "Coal? The children would draw all over the walls!",
    again = "Another one? Even the kids only get one sticker a day!",
    birthday = "My birthday! The kids made me a card. And now this!",
    possessive = "Her",
)

private val NORA = VillagerLines(
    clear = "Morning. Facts first, coffee second. I need both.",
    rainy = "Rain. Fine. The paper still goes out at five.",
    storm = "Storm warning's on the front page. Read it, please.",
    loved = "Coffee! Well, near enough. You've earned a good mention.",
    liked = "That's honest food. I like honest things.",
    neutral = "Thank you. Noted.",
    disliked = "Hm. I'll print a polite thank you. Off the record: no.",
    again = "Twice in one day? That's a story. Don't make it one.",
    birthday = "My birthday? Who's your source? Thank you, though.",
    possessive = "Her",
)

private val LINES: Map<String, VillagerLines> = mapOf(
    "pilar" to PILAR,
    "teddy" to TEDDY,
    "rudy" to RUDY,
    "carmen" to CARMEN,
    "mel" to MEL,
    "ramon" to RAMON,
    "joel" to JOEL,
    "rosa" to ROSA,
    "ben" to BEN,
    "lita" to LITA,
    "tomas" to TOMAS,
    "iris" to IRIS,
    "joy" to JOY,
    "nora" to NORA,
    "dante" to DANTE,
    "ivy" to IVY,
    "paolo" to PAOLO,
    "celine" to CELINE,
    "raf" to RAF,
    "mika" to MIKA,
)

/** What [villagerId] says, or null for a villager who doesn't stand in the world yet. */
fun villagerLines(villagerId: String): VillagerLines? = LINES[villagerId]

/** The villagers with lines, in the roster's order (for checks). */
val VILLAGERS_WITH_LINES: List<String> = LINES.keys.toList()
