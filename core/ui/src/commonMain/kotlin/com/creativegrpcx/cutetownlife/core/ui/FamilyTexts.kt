package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Pronoun
import com.creativegrpcx.cutetownlife.core.sim.Child
import com.creativegrpcx.cutetownlife.core.sim.FamilyStage
import com.creativegrpcx.cutetownlife.core.sim.FamilyTunables
import com.creativegrpcx.cutetownlife.core.sim.GiftReaction

/**
 * The start-family card (CTL-916, D-1304): the [title] question, the [lines] that say how long each way takes, then
 * [notNow] / [haveBaby] / [adopt] (the adoption fee on the button).
 */
data class StartFamilyCard(
    val title: String,
    val lines: List<String>,
    val notNow: String,
    val haveBaby: String,
    val adopt: String,
) {
    /** Every line, for checks. */
    val all: List<String> get() = listOf(title) + lines + listOf(notNow, haveBaby, adopt)
}

/**
 * The morning a child arrives (CTL-916, D-1304): the [headline] ("A baby girl! Her name is Luz." or "Tala is home.
 * Welcome to the family!"), the [rename] line, and for a baby the [crib] line (placed, or in the furniture box).
 */
data class ArrivalCard(val headline: String, val rename: String, val crib: String?) {
    /** Every line, for checks. */
    val all: List<String> get() = listOfNotNull(headline, rename, crib)
}

/** A stage as the People app and the child's talk box name it (CTL-916): Baby, Child, Teen, Young adult. */
fun FamilyStage.title(): String = when (this) {
    FamilyStage.BABY -> "Baby"
    FamilyStage.CHILD -> "Child"
    FamilyStage.TEEN -> "Teen"
    FamilyStage.YOUNG_ADULT -> "Young adult"
}

/**
 * The start-family card (CTL-916) for a player married to [spouseName]: the days from [family] (babyDays, adoptDays),
 * the adoption fee on the button ([adoptionFee], the engine's inflated fee; the tunable's when not given).
 */
fun startFamilyCard(
    spouseName: String,
    family: FamilyTunables = FamilyTunables(),
    adoptionFee: Long = family.adoptionFeePesos,
): StartFamilyCard = StartFamilyCard(
    title = "Start a family with $spouseName?",
    lines = listOf(
        "A baby arrives in ${family.babyDays} days.",
        "Or adopt through the Village Hall: a child comes home in ${family.adoptDays}.",
    ),
    notNow = "Not now",
    haveBaby = "Have a baby",
    adopt = "Adopt · ${pesos(adoptionFee)}",
)

/**
 * The arrival card for [child] (CTL-916): a baby's "A baby girl! Her name is Luz." (by the pronoun), an adopted
 * child's "Tala is home. Welcome to the family!", the rename line (until the first birthday at home, as core:sim's
 * renamable), and for a baby the crib line: "A crib was added to the house." or, when [cribBoxed], "A crib is in your
 * furniture box."
 */
fun arrivalCard(child: Child, adopted: Boolean = child.adopted, cribBoxed: Boolean = false): ArrivalCard {
    val headline = if (adopted) {
        "${child.name} is home. Welcome to the family!"
    } else {
        val kind = if (child.pronoun == Pronoun.SHE) "girl" else "boy"
        "A baby $kind! ${child.pronoun.possessive.cap()} name is ${child.name}."
    }
    val crib = when {
        adopted -> null
        cribBoxed -> "A crib is in your furniture box."
        else -> "A crib was added to the house."
    }
    return ArrivalCard(
        headline = headline,
        rename = "You can rename ${child.pronoun.objective} until ${child.pronoun.possessive} first birthday.",
        crib = crib,
    )
}

/**
 * What [child] says when you talk to them at [stage] (CTL-916), by the day's [weather] (as the spouse's greeting). A
 * baby's lines are what they do, in brackets: "(Luz giggles and reaches for you.)".
 */
fun childGreeting(child: Child, stage: FamilyStage, weather: GreetingWeather): String =
    GREETINGS.getValue(stage).getValue(weather).fill(child)

/**
 * What [child] says to a gift at [stage] (CTL-916), a line a [GiftReaction] as VillagerLines; null for a BABY (the
 * engine refuses it as TooYoung).
 */
fun childGiftLine(child: Child, stage: FamilyStage, reaction: GiftReaction): String? =
    GIFTS[stage]?.getValue(reaction)?.fill(child)

/**
 * The morning card's line the day [child] reaches [stage] (CTL-916): "Luz is a child now. She'll need a bed of her
 * own.", "Luz is a teen now.", "Luz is a young adult now."; null for BABY (a child arrives as one, no stage-up).
 */
fun stageUpLine(child: Child, stage: FamilyStage): String? = when (stage) {
    FamilyStage.BABY -> null
    FamilyStage.CHILD -> "{name} is a child now. {Sub}'ll need a bed of {pos} own.".fill(child)
    FamilyStage.TEEN -> "{name} is a teen now.".fill(child)
    FamilyStage.YOUNG_ADULT -> "{name} is a young adult now.".fill(child)
}

/**
 * The Village Hall's NEEDS_BED notice (CTL-916) for the child [name]: the notice carries only the id and the name, so
 * it reads without a pronoun.
 */
fun needsBedNotice(name: String): String = "$name is a child now and needs a bed. Teddy sells one."

/**
 * The young adult's choice (CTL-972, D-1304): the [headline] ("Luz is a young adult now."), the [question], the buttons
 * [later] / [help] / [ownLife], and the own-life confirm: [confirm] ("Luz moves out tonight. She'll write each
 * season.") with [confirmYes] / [confirmNo].
 */
data class FutureChoiceCard(
    val headline: String,
    val question: String,
    val later: String,
    val help: String,
    val ownLife: String,
    val confirm: String,
    val confirmYes: String,
    val confirmNo: String,
) {
    /** Every line, for checks. */
    val all: List<String> get() = listOf(headline, question, later, help, ownLife, confirm, confirmYes, confirmNo)
}

/** The young adult's choice for [child] (CTL-972), by the pronoun. */
fun futureChoiceCard(child: Child): FutureChoiceCard = FutureChoiceCard(
    headline = "{name} is a young adult now.".fill(child),
    question = "Stay and help at home, or a life of {pos} own in the village?".fill(child),
    later = "Later",
    help = "Help at home",
    ownLife = "Own life",
    confirm = "{name} moves out tonight. {Sub}'ll write each season.".fill(child),
    confirmYes = "Move out",
    confirmNo = "Not yet",
)

/** A helper's role in the talk box and the People app (CTL-972). */
const val HELPER_ROLE: String = "Helper"

/** The chore sheet's note for a helper (CTL-972): a helper does everything left after the spouse and the teens. */
const val HELPER_CHORE_NOTE: String = "Does every plot left"

/** The same note for feeding: "Feeds every animal left". */
const val HELPER_FEED_NOTE: String = "Feeds every animal left"

/** The toast after **Help at home** (CTL-972): "Luz will stay and help at home." */
fun helperChosenToast(child: Child): String = "{name} will stay and help at home.".fill(child)

/** The toast after the own-life confirm (CTL-972): "Luz moves out tonight." */
fun ownLifeChosenToast(child: Child): String = "{name} moves out tonight.".fill(child)

/** The profile's line for a helper (CTL-972): "Helps at home". */
const val HELPS_AT_HOME: String = "Helps at home"

/** The profile's line before the choice (CTL-972): "Not chosen yet: helper or her own life". */
fun futureUnchosenLine(child: Child): String = "Not chosen yet: helper or {pos} own life".fill(child)

/** The profile's line between the choice and the move (CTL-972): "Moves out tonight". */
const val MOVES_OUT_TONIGHT: String = "Moves out tonight"

/** A moved-out child in the People app (CTL-972): "Lives in the village · since Rainy 4". */
fun livesInVillageLine(since: String): String = "Lives in the village · since $since"

/** The MOVED_OUT notice for [child] (CTL-972): "Luz moved into her own home in the village." */
fun movedOutNotice(child: Child): String = "{name} moved into {pos} own home in the village.".fill(child)

/** The FAMILY_LETTER notice for [child] (CTL-972): "A letter from Luz with ₱300. She sends her love." */
fun familyLetterNotice(child: Child, pesos: Long): String =
    "A letter from {name} with ${pesos(pesos)}. {Sub} sends {pos} love.".fill(child)

/** The morning card's line for [child]'s letter (CTL-972): "A letter from Luz with ₱300." */
fun letterMorningLine(child: Child, pesos: Long): String = "A letter from ${child.name} with ${pesos(pesos)}."

/** The night summary's line for [name]'s letter (CTL-972): "Letter from Luz". */
fun letterNightLine(name: String): String = "Letter from $name"

/** The stages with gift lines: every one but BABY. */
val STAGES_WITH_GIFT_LINES: List<FamilyStage> = FamilyStage.entries - FamilyStage.BABY

private fun String.cap(): String = replaceFirstChar { it.uppercase() }

/** {name}, {sub} / {Sub} (she, he), {obj} (her, him), {pos} / {Pos} (her, his) from [child]. */
private fun String.fill(child: Child): String {
    val p = child.pronoun
    return replace("{name}", child.name)
        .replace("{Sub}", p.subject.cap())
        .replace("{sub}", p.subject)
        .replace("{obj}", p.objective)
        .replace("{Pos}", p.possessive.cap())
        .replace("{pos}", p.possessive)
}

private val GREETINGS: Map<FamilyStage, Map<GreetingWeather, String>> = mapOf(
    FamilyStage.BABY to mapOf(
        GreetingWeather.CLEAR to "({name} giggles and reaches for you.)",
        GreetingWeather.RAINY to "({name} watches the rain and claps {pos} hands.)",
        GreetingWeather.STORM to "({name} hides {pos} face in your shoulder.)",
    ),
    FamilyStage.CHILD to mapOf(
        GreetingWeather.CLEAR to "Can we go to the plaza later? Please?",
        GreetingWeather.RAINY to "It's raining! Can I jump in the puddles?",
        GreetingWeather.STORM to "The wind is so loud. Can I stay close to you?",
    ),
    FamilyStage.TEEN to mapOf(
        GreetingWeather.CLEAR to "Morning. I'm meeting friends at the plaza, okay?",
        GreetingWeather.RAINY to "Rain again. I'll be in my room, reading.",
        GreetingWeather.STORM to "Storm's coming. I'll help bring things in.",
    ),
    FamilyStage.YOUNG_ADULT to mapOf(
        GreetingWeather.CLEAR to "Morning! Need a hand with anything today?",
        GreetingWeather.RAINY to "Rainy day. I'll cook tonight, you rest.",
        GreetingWeather.STORM to "A storm's coming. I'll check the roof and the animals.",
    ),
)

private val GIFTS: Map<FamilyStage, Map<GiftReaction, String>> = mapOf(
    FamilyStage.CHILD to mapOf(
        GiftReaction.LOVED to "For me?! This is the best day ever!",
        GiftReaction.LIKED to "Yay, thank you! Can I have it now?",
        GiftReaction.NEUTRAL to "Oh. Thank you. What is it for?",
        GiftReaction.DISLIKED to "Eww. Do I have to? ...Thank you, I guess.",
    ),
    FamilyStage.TEEN to mapOf(
        GiftReaction.LOVED to "No way. You remembered? Thanks. Really.",
        GiftReaction.LIKED to "Oh, nice. Thanks.",
        GiftReaction.NEUTRAL to "Thanks, I guess. I'll put it somewhere.",
        GiftReaction.DISLIKED to "Um. That's... not really my thing.",
    ),
    FamilyStage.YOUNG_ADULT to mapOf(
        GiftReaction.LOVED to "You still know what I love. Thank you.",
        GiftReaction.LIKED to "That's sweet of you. Thanks.",
        GiftReaction.NEUTRAL to "Thanks. You didn't have to.",
        GiftReaction.DISLIKED to "Ah. I'll pass this one on, if that's okay.",
    ),
)

// The next generation (CTL-974, D-1304, the doc's Long game).

/** The Family card's button to retire into a young adult at home (CTL-974). */
const val RETIRE_BUTTON: String = "Retire"

/** The Family card's retire picker's button for [child] when there are two or more: "Retire as Luz". */
fun retireAsButton(child: Child): String = "Retire as ${child.name}"

/** The Family card's line over the retire buttons (CTL-974). */
const val RETIRE_INTRO: String = "You can retire and keep playing as a grown child."

/** Why Retire is disabled (CTL-974): the engine's InOffice. */
const val RETIRE_IN_OFFICE: String = "Finish your term first"

/** Why Retire is disabled (CTL-974): the engine's RecallOpen. */
const val RETIRE_RECALL_OPEN: String = "A recall is open"

/**
 * The retire card (CTL-974): the [title] question, what [passes] on, what [changes], then [notNow] / [retire].
 */
data class RetireCard(
    val title: String,
    val passesTitle: String,
    val passes: List<String>,
    val changesTitle: String,
    val changes: List<String>,
    val notNow: String,
    val retire: String,
) {
    /** Every line, for checks. */
    val all: List<String> get() = listOf(title, passesTitle, changesTitle, notNow, retire) + passes + changes
}

/** The retire card for playing on as [child] (CTL-974), the shares from [tunables] (a quarter, half). */
fun retireCard(child: Child, tunables: FamilyTunables = FamilyTunables()): RetireCard = RetireCard(
    title = "Retire and play as {name}?".fill(child),
    passesTitle = "Passes on",
    passes = listOf(
        "The house, its furniture and the chest",
        "Your money, savings and loans",
        "Your business: plots, animals, tools, stall",
        "The collection book, plaques and the album",
    ),
    changesTitle = "Changes",
    changes = listOf(
        "Skills: {name}'s, plus ${shareWords(tunables.inheritPercent)} of yours".fill(child),
        "Friends remember the family: ${shareWords(tunables.retireFriendshipPercent)} the hearts",
        "Reputation: ${shareWords(tunables.retireReputationPercent)} of yours",
        "Your spouse retires with you; a reporter job ends",
    ),
    notNow = "Not now",
    retire = RETIRE_BUTTON,
)

/** A share in words: 25 "a quarter", 50 "half", else "N%". */
private fun shareWords(percent: Int): String = when (percent) {
    25 -> "a quarter"
    50 -> "half"
    75 -> "three quarters"
    else -> "$percent%"
}

/** The look sheet's title after retiring (CTL-974): "How does Luz look?" */
fun newLookTitle(name: String): String = "How does $name look?"

/** The look sheet's line (CTL-974). */
const val NEW_LOOK_LINE: String = "Starts from your look. Change what you like."

/** The look sheet's button (CTL-974). */
const val NEW_LOOK_DONE: String = "Done"

/** The new generation card's headline (CTL-974): "Generation 2 · Luz". */
fun newGenerationHeadline(generation: Int, name: String): String = "Generation $generation · $name"

/** The new generation card's line (CTL-974). */
const val PARENTS_RETIRED: String = "Your parents retired to the old house."

/** The new generation card's button (CTL-974). */
const val NEW_GENERATION_OK: String = "OK"

/** The People app's line for the retired parents (CTL-974): "Retired" or "Retired · with Ivy". */
fun eldersLine(spouseName: String?): String = if (spouseName == null) "Retired" else "Retired · with $spouseName"

/** A sibling's role in the People app's Family group after retiring (CTL-974): "Sibling · Teen". */
fun siblingLine(stage: FamilyStage): String = "Sibling · ${stage.title()}"

/**
 * Grandma Pilar's greeting to a new generation (CTL-974), her first after the retirement: "Luz, generation 2! Your
 * parents must be proud."
 */
fun pilarNewGenerationGreeting(name: String, generation: Int): String =
    "$name, generation $generation! Your parents must be proud."
