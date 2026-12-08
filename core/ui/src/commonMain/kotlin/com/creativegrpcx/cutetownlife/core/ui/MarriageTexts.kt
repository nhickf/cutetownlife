package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.Chore
import com.creativegrpcx.cutetownlife.core.sim.RelationshipTunables
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.weddingGuests

/** The weather a spouse's greeting answers (CTL-903), as the villagers' greetings: clear, rain, a storm warned. */
enum class GreetingWeather { CLEAR, RAINY, STORM }

/** What a spouse says about a [Chore] (CTL-903): when [asked], the morning it is [done], and when it fell [short]. */
data class ChoreLines(val asked: String, val done: String, val short: String) {
    /** Every line, for checks. */
    val all: List<String> get() = listOf(asked, done, short)
}

/**
 * The separation card (CTL-903, D-1303's "Separation"): the [title] question and the [lines] that say what happens,
 * then [cancel] / [confirm].
 */
data class SeparationCard(val title: String, val lines: List<String>, val cancel: String, val confirm: String) {
    /** Every line, for checks. */
    val all: List<String> get() = listOf(title) + lines + listOf(cancel, confirm)
}

/** A wedding place as the wedding sheet names it (CTL-903): "The plaza", "The Village Hall". */
fun WeddingPlace.title(): String = when (this) {
    WeddingPlace.PLAZA -> "The plaza"
    WeddingPlace.VILLAGE_HALL -> "The Village Hall"
}

/** One candidate's own words for the proposal, the wedding and married life. */
private class CandidateWords(
    val proposalOpening: List<SceneLine>,
    val proposalBeat: String,
    val yesSimple: String,
    val yesFine: String,
    val proposalClosing: String,
    val vow: String,
    val clear: String,
    val rainy: String,
    val storm: String,
    val water: ChoreLines,
    val feed: ChoreLines,
)

private fun them(text: String) = SceneLine(SceneSpeaker.VILLAGER, text)

private fun you(text: String) = SceneLine(SceneSpeaker.YOU, text)

private fun pilar(text: String) = SceneLine(SceneSpeaker.OFFICIANT, text)

/** The proposal's two replies, both warm (D-1303); the first opens the wedding sheet (CTL-904). */
private val PROPOSAL_REPLIES = listOf("Will you marry me?", "Every day, with you. Marry me?")

/** The wedding's two replies to "Put on the band", both warm. */
private val WEDDING_REPLIES = listOf("I'll stand by you, rain or shine.", "Every day, I choose you.")

private val WORDS: Map<String, CandidateWords> = mapOf(
    "dante" to CandidateWords(
        proposalOpening = listOf(
            them("You've been quiet all day. Something on your mind?"),
            you("There's something I want to ask you."),
        ),
        proposalBeat = "Go on. I'm listening. I'm not going anywhere.",
        yesSimple = "A ring? ...I'd build you a house for this. Yes.",
        yesFine = "Gold, and a ruby? You didn't have to. Yes. Yes.",
        proposalClosing = "I'm not good with words. I'll show you, every day.",
        vow = "I'll build us a life that stands. Every board, for you.",
        clear = "Morning. I fixed the creaky step. Coffee's on.",
        rainy = "Rain on the roof. I checked it, no leaks. Stay dry.",
        storm = "Storm's coming. I'll board the windows. You stay in.",
        water = ChoreLines(
            asked = "The crops? Sure. I'll water them at six.",
            done = "Watered every plot at six. The can's back by the door.",
            short = "No watering can by the door, so I couldn't water.",
        ),
        feed = ChoreLines(
            asked = "I'll feed the animals at six. They like me now.",
            done = "Fed the animals at six. The pig tried to bite me.",
            short = "Ran out of feed. Not everyone got a meal.",
        ),
    ),
    "ivy" to CandidateWords(
        proposalOpening = listOf(them("You look flushed. Are you feeling well?"), you("I'm fine. Just nervous.")),
        proposalBeat = "Nervous? Sit. Breathe. Now tell me.",
        yesSimple = "Is that... a ring? Yes. Of course yes!",
        yesFine = "Gold, and a ruby? Oh, you. Yes. Of course yes!",
        proposalClosing = "My heart's racing. Nurse's orders: hold my hand.",
        vow = "In sickness and in health. I'll look after you, always.",
        clear = "Morning, love. Did you eat? Eat first, then work.",
        rainy = "Rainy day. Take an umbrella, I mean it.",
        storm = "A storm's coming. Stay in. I've packed the first aid kit.",
        water = ChoreLines(
            asked = "I'll water the crops at six, before my shift.",
            done = "Crops watered at six. Your can could use a rest.",
            short = "I looked for the watering can. No can, no water.",
        ),
        feed = ChoreLines(
            asked = "Feed the animals at six? Easy. They're my patients.",
            done = "The animals ate well at six. Everyone's healthy.",
            short = "The feed ran out. A few of them went without.",
        ),
    ),
    "paolo" to CandidateWords(
        proposalOpening = listOf(
            them("Hold on, let me save my work. Okay. What's up?"),
            you("I have something to ask you. Something big."),
        ),
        proposalBeat = "Big? Bigger than a deadline? I'm all ears.",
        yesSimple = "A ring? Wait. Is this real? Yes! Yes, obviously!",
        yesFine = "Gold and a ruby? This is... Yes! Yes, obviously!",
        proposalClosing = "Best update of my life. And not a single bug.",
        vow = "I'll close my laptop at dinner. And love you, always.",
        clear = "Morning! I made coffee. Okay, I made two coffees.",
        rainy = "Rain means I work from home. So, same as always.",
        storm = "Storm's coming. I charged everything. Stay close.",
        water = ChoreLines(
            asked = "Water the crops at six? I'll set an alarm. Three.",
            done = "Watered the crops at six. The alarm worked. Mostly.",
            short = "Couldn't find the watering can. I'll file a bug.",
        ),
        feed = ChoreLines(
            asked = "Feed the animals at six. Got it. It's on my list.",
            done = "Fed the animals at six. The chickens like me now.",
            short = "We ran out of feed. Some of them didn't eat.",
        ),
    ),
    "celine" to CandidateWords(
        proposalOpening = listOf(
            them("I saved you the first pandesal of the batch."),
            you("Thank you. I have something for you too."),
        ),
        proposalBeat = "For me? Your hands are shaking. What is it?",
        yesSimple = "A ring? Oh! Yes. Yes, a hundred times yes!",
        yesFine = "Gold, with a ruby? Oh my. Yes, a hundred times yes!",
        proposalClosing = "I'm baking a cake tonight. A very, very big one.",
        vow = "Every morning, the first bread is yours. For always.",
        clear = "Morning! Fresh bread on the table, still warm.",
        rainy = "Rainy day. Perfect for baking. Stay a while.",
        storm = "Storm's coming. I baked extra, just in case.",
        water = ChoreLines(
            asked = "I'm up at four anyway. I'll water the crops at six.",
            done = "Watered the crops at six, between two batches.",
            short = "I couldn't find the watering can, love. No water.",
        ),
        feed = ChoreLines(
            asked = "I'll feed the animals at six. With a little treat.",
            done = "Fed the animals at six. They ate better than I did.",
            short = "The feed ran short. Not all of them got a meal.",
        ),
    ),
    "raf" to CandidateWords(
        proposalOpening = listOf(
            them("Hop on? No? You've got that look. What's up?"),
            you("Can we talk? Just for a minute."),
        ),
        proposalBeat = "Engine's off. I'm all yours. Go on.",
        yesSimple = "A ring? For me? Yes! Wait till the drivers hear!",
        yesFine = "Gold and a ruby? Whoa. Yes! Wait till they hear!",
        proposalClosing = "Free rides for life. For you, anyway.",
        vow = "Wherever the road goes, I'll take you there. Always.",
        clear = "Morning! Trike's washed. Need a ride anywhere?",
        rainy = "Rain's slow for fares. More time with you, then.",
        storm = "Storm's coming. Trike's under cover. So are we.",
        water = ChoreLines(
            asked = "Water the crops at six? Before my first fare. Done.",
            done = "Watered the crops at six. Then off to work.",
            short = "No watering can, no water. Sorry, I looked.",
        ),
        feed = ChoreLines(
            asked = "Feed the animals at six. I'll talk to them too.",
            done = "Fed the animals at six. The pig likes my jokes.",
            short = "Feed ran out. Some of them went without.",
        ),
    ),
    "mika" to CandidateWords(
        proposalOpening = listOf(
            them("I'm writing a story. Got a quote for me?"),
            you("Maybe. Put the notebook down for a second?"),
        ),
        proposalBeat = "Okay, notebook down. Now I'm really curious.",
        yesSimple = "A ring?! Yes! This is the best story of the year!",
        yesFine = "Gold and a ruby?! Yes! Front page, tomorrow!",
        proposalClosing = "Headline: local reporter says yes. I love you.",
        vow = "I'll write our story every day. You're in every line.",
        clear = "Morning! I've got a scoop: you slept in again.",
        rainy = "Rainy day. Good for writing. Stay and read it?",
        storm = "Storm coming. I'm covering it. Stay safe, okay?",
        water = ChoreLines(
            asked = "Watering at six? I'll take notes on the crops too.",
            done = "Watered every crop at six. Notes on the table.",
            short = "No watering can anywhere. That's a story, though.",
        ),
        feed = ChoreLines(
            asked = "I'll feed the animals at six and interview them.",
            done = "Fed the animals at six. No comment from the pig.",
            short = "We ran out of feed. Some went without, sorry.",
        ),
    ),
)

/** The romance candidates with marriage words (CTL-903): every one of core:model's Villagers.ROMANCE. */
val VILLAGERS_WITH_MARRIAGE_WORDS: List<String> = WORDS.keys.toList()

private fun nameOf(villagerId: String): String = Villagers.byId(villagerId)?.name ?: villagerId

/**
 * The proposal with [villagerId] and a [ring] (CTL-903, D-1303, as a heart scene): where you stand ([where], else
 * "Just the two of you" with the ring), two opening lines, one beat whose two replies are both warm (better 0), the
 * yes line as the closing (the fine ring's names it), and the partner's last line [HeartScene.after]. Null for a
 * villager who isn't a candidate.
 */
fun proposalScene(villagerId: String, ring: RingTier, where: String? = null): HeartScene? {
    val words = WORDS[villagerId] ?: return null
    val yes = when (ring) {
        RingTier.SIMPLE -> words.yesSimple
        RingTier.FINE -> words.yesFine
    }
    val inPocket = when (ring) {
        RingTier.SIMPLE -> "a ring in your pocket"
        RingTier.FINE -> "a gold ring in your pocket"
    }
    return HeartScene(
        setting = where ?: "Just the two of you, $inPocket",
        opening = words.proposalOpening,
        beats = listOf(SceneBeat(words.proposalBeat, PROPOSAL_REPLIES, better = 0)),
        closingBetter = yes,
        closingOther = yes,
        after = listOf(them(words.proposalClosing)),
    )
}

/**
 * The wedding of [villagerId] at [place] with a [ring] (CTL-903, D-1303): Grandma Pilar marries you at both places
 * (until a Chief exists). The setting counts the [guests] (the ring's, core:sim's `weddingGuests`: 12 or 24), Pilar's
 * two opening lines, her beat "Put on the band" with two warm replies (better 0), the partner's vow as the closing,
 * and Pilar's last line [HeartScene.after]. Null for a villager who isn't a candidate.
 */
fun weddingScene(
    villagerId: String,
    place: WeddingPlace,
    ring: RingTier,
    guests: Int = RelationshipTunables().weddingGuests(ring),
): HeartScene? {
    val words = WORDS[villagerId] ?: return null
    val name = nameOf(villagerId)
    val (setting, last) = when (place) {
        WeddingPlace.PLAZA ->
            "The plaza at 10:00, $guests guests" to
                "You're married! Off you go, the plaza is yours today."

        WeddingPlace.VILLAGE_HALL ->
            "The Village Hall at 10:00, $guests guests" to "You're married! Sign the book on your way out, dears."
    }
    return HeartScene(
        setting = setting,
        opening = listOf(
            pilar("Welcome, everyone. $guests of you came. How lovely."),
            pilar("$name, dear, you look wonderful. Shall we begin?"),
        ),
        beats = listOf(
            SceneBeat("Put on the band, dears. Say it in your own words.", WEDDING_REPLIES, 0, SceneSpeaker.OFFICIANT),
        ),
        closingBetter = words.vow,
        closingOther = words.vow,
        after = listOf(pilar(last)),
    )
}

/** The morning card's line the day the spouse moves in (CTL-903): "Ivy moved in. Her things are in the house." */
fun movedInLine(villagerId: String): String {
    val villager = Villagers.byId(villagerId)
    val their = villager?.pronoun?.possessive?.replaceFirstChar { it.uppercase() } ?: "Their"
    return "${nameOf(villagerId)} moved in. $their things are in the house."
}

/** What the spouse says when you talk to them at home (CTL-903): by the day's [weather]. Null for a non-candidate. */
fun spouseGreeting(villagerId: String, weather: GreetingWeather): String? {
    val words = WORDS[villagerId] ?: return null
    return when (weather) {
        GreetingWeather.CLEAR -> words.clear
        GreetingWeather.RAINY -> words.rainy
        GreetingWeather.STORM -> words.storm
    }
}

/** What the spouse says about a [chore] (CTL-903): asked, done in the morning, short. Null for a non-candidate. */
fun choreLines(villagerId: String, chore: Chore): ChoreLines? {
    val words = WORDS[villagerId] ?: return null
    return when (chore) {
        Chore.WATER_CROPS -> words.water
        Chore.FEED_ANIMALS -> words.feed
    }
}

/**
 * The separation card for a spouse (CTL-903, D-1303; DECISIONS 2026-12-08 CTL-905: no money or reputation cost, the
 * friendship kept, the spouse's plant stays in the box, they go back home).
 */
fun separationCard(villagerId: String): SeparationCard {
    val name = nameOf(villagerId)
    val their = Villagers.byId(villagerId)?.pronoun?.possessive?.replaceFirstChar { it.uppercase() } ?: "Their"
    return SeparationCard(
        title = "Separate from $name?",
        lines = listOf(
            "You stay friends. $name goes back home.",
            "No money or reputation is lost.",
            "$their plant stays in your furniture box.",
        ),
        cancel = "Not now",
        confirm = "Separate",
    )
}
