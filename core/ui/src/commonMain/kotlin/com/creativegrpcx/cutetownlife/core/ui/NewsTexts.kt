package com.creativegrpcx.cutetownlife.core.ui

import com.creativegrpcx.cutetownlife.core.model.Villagers
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.Page
import com.creativegrpcx.cutetownlife.core.sim.TownLevel
import com.creativegrpcx.cutetownlife.core.sim.TownProject

// The reporter's words (CTL-942, D-1403): Nora's pitch and answers, the Notebook's lead lines, what a witness says
// when noted, and the Village Daily's headlines, bodies and byline. English, sentence case, every line at most
// NEWS_MAX_LINE characters after its templates are filled with the longest names.

/** The longest a reporter line may be (the talk box and the paper's column). */
const val NEWS_MAX_LINE = 70

/** Nora's job pitch (her talk box's Work). */
const val NORA_PITCH = "Got a nose for news? I pay for every story that runs."

/** Nora, when the player takes the job. */
const val NORA_TAKEN = "Welcome to the Daily. Bring me leads with a witness."

/** Nora, when the player quits. */
const val NORA_QUIT = "Sorry to lose you. The desk is here if you come back."

/** Nora, when a story has no evidence yet (Rejection.NotEnoughEvidence). */
const val NORA_NOT_ENOUGH = "Not enough yet. Bring one more piece."

/** Nora, when a story was filed today already (Rejection.StoryToday). */
const val NORA_ONE_A_DAY = "One story a day. Come back tomorrow."

/** The story builder's note under Bold headline. */
const val BOLD_NOTE = "Pays 20% more; a weak story costs credibility."

/**
 * Nora's answer to a filed story: "One witness, and it checks out. Page one tomorrow." or "Good. It runs inside
 * tomorrow." ([page] is where it runs; [ledger] when the evidence is the Fund book rather than a witness).
 */
fun noraFiledLine(page: Page, ledger: Boolean = false): String = when (page) {
    Page.ONE -> if (ledger) "The Fund book checks out. Page one tomorrow." else NORA_FILED_ONE
    Page.INSIDE -> NORA_FILED_INSIDE
}

private const val NORA_FILED_ONE = "One witness, and it checks out. Page one tomorrow."
private const val NORA_FILED_INSIDE = "Good. It runs inside tomorrow."

/**
 * What fills a news line's templates. [name]: the player the lead is about (a winner, a harvester, a newly-wed);
 * [project]: the town project, lower case ("road repair"); [kg]: the harvest's kg; [villager]: the villager's name
 * (a tip's); [pesos]: a scandal's skim (CTL-959). Build it with [newsFacts] (or [scandalFacts]).
 */
data class NewsFacts(
    val name: String = "",
    val project: String = "",
    val kg: Long = 0,
    val villager: String = "",
    val pesos: Long = 0,
    /** CTL-996: the village's level; from Town the seat is the Mayor's, so "Chief" in a line reads "Mayor". */
    val level: TownLevel = TownLevel.VILLAGE,
)

/**
 * The facts of a lead or story of [kind] about [subject] (core:sim's Lead.subject / Story.subject: a TownProject name, a
 * player id, or a villager id for a TIP). [playerName] turns a player id into a name; [kg] is the record harvest's kg
 * (the screen passes what it knows, at least NewsTunables.recordHarvestKg). A SCANDAL's [project] and [pesos] are the
 * lead's (or the scandal's, for a story).
 */
fun newsFacts(
    kind: LeadKind,
    subject: String,
    playerName: (String) -> String,
    kg: Long = 0,
    project: TownProject? = null,
    pesos: Long = 0,
    level: TownLevel = TownLevel.VILLAGE,
): NewsFacts = newsFactsOf(kind, subject, playerName, kg, project, pesos).copy(level = level)

private fun newsFactsOf(
    kind: LeadKind,
    subject: String,
    playerName: (String) -> String,
    kg: Long,
    project: TownProject?,
    pesos: Long,
): NewsFacts = when (kind) {
    LeadKind.PROJECT_STARTED, LeadKind.PROJECT_FINISHED ->
        NewsFacts(project = TownProject.entries.firstOrNull { it.name == subject }?.title?.lowercase() ?: "project")

    LeadKind.CONTEST_WINNER, LeadKind.WEDDING -> NewsFacts(name = playerName(subject))

    LeadKind.RECORD_HARVEST -> NewsFacts(name = playerName(subject), kg = kg)

    LeadKind.TIP -> NewsFacts(villager = Villagers.byId(subject)?.name ?: "A neighbour")

    // CTL-958: the official is a villager or a player.
    LeadKind.SCANDAL -> scandalFacts(Villagers.byId(subject)?.name ?: playerName(subject), project, pesos)
}

/** The words of a lead kind: the Notebook's line, the witness's line, the paper's two headlines and two-line body. */
private data class KindTexts(
    val notebook: String,
    val witness: String,
    val headline: String,
    val boldHeadline: String,
    val body: List<String>,
)

private val KIND_TEXTS: Map<LeadKind, KindTexts> = mapOf(
    LeadKind.PROJECT_STARTED to KindTexts(
        notebook = "The {project} starts",
        witness = "Yes, the {project} is on its way. You may quote me.",
        headline = "{Project} begins",
        boldHeadline = "{PROJECT} AT LAST!",
        body = listOf(
            "The village starts on the {project} this week.",
            "Chief Rosa asks everyone to give what they can.",
        ),
    ),
    LeadKind.PROJECT_FINISHED to KindTexts(
        notebook = "The {project} is finished",
        witness = "The {project} is done, and the Fund paid every peso.",
        headline = "{Project} is finished",
        boldHeadline = "{PROJECT} OPENS!",
        body = listOf(
            "The builders finished the {project} last night.",
            "Chief Rosa thanks every donor.",
        ),
    ),
    LeadKind.CONTEST_WINNER to KindTexts(
        notebook = "{name} wins the contest",
        witness = "I ran it myself. {name} won fair and square.",
        headline = "{name} wins the contest",
        boldHeadline = "{NAME} TAKES FIRST PRIZE!",
        body = listOf(
            "{name} took first place at the festival.",
            "The crowd cheered the winner home.",
        ),
    ),
    LeadKind.RECORD_HARVEST to KindTexts(
        notebook = "Record harvest at {name}'s",
        witness = "I saw the baskets myself, dear. {kg} kg in one day!",
        headline = "{name} picks {kg} kg in a day",
        boldHeadline = "{kg} KG IN ONE DAY!",
        body = listOf(
            "{name} brought in {kg} kg of crops in one day.",
            "Grandma Pilar saw the baskets herself.",
        ),
    ),
    LeadKind.WEDDING to KindTexts(
        notebook = "{name}'s wedding",
        witness = "I led the vows myself, dear. Such a lovely day.",
        headline = "{name} is married",
        boldHeadline = "WEDDING BELLS FOR {NAME}!",
        body = listOf(
            "{name} married in front of the village.",
            "Grandma Pilar led the vows.",
        ),
    ),
    LeadKind.TIP to KindTexts(
        notebook = "{villager}'s news",
        witness = "It's true, all of it. Write it down.",
        headline = "{villager} has news",
        boldHeadline = "BIG NEWS FROM {VILLAGER}!",
        body = listOf(
            "{villager} told the Daily all about it.",
            "Ask {villager} yourself next time you pass.",
        ),
    ),
    // CTL-959: a scandal's fair story (two pieces); the strong one is STRONG_SCANDAL.
    LeadKind.SCANDAL to KindTexts(
        notebook = "The {project} fund",
        witness = "I saw the Chief carry {pesos} out of the Hall. Write it down.",
        headline = "Questions over {pesos} from the {project} fund",
        boldHeadline = "WHERE DID THE {PROJECT} MONEY GO?",
        body = listOf(
            "{pesos} left the {project} fund with no receipt.",
            "Two pieces of evidence point to Chief {name}.",
        ),
    ),
)

/** A scandal's strong story (CTL-959: three pieces; the hearing claws the money back). */
private val STRONG_SCANDAL = KindTexts(
    notebook = "The {project} fund",
    witness = "I saw the Chief carry {pesos} out of the Hall. Write it down.",
    headline = "Chief {name} skimmed {pesos} from the {project} fund",
    boldHeadline = "CHIEF {NAME} SKIMMED THE {PROJECT} FUND!",
    body = listOf(
        "Chief {name} took {pesos} from the {project} fund.",
        "The ledger, a witness and a photo at the Hall show it.",
    ),
)

/** The words of [kind]'s story: a [strong] scandal's are its own. */
private fun kindTexts(kind: LeadKind, strong: Boolean): KindTexts =
    if (kind == LeadKind.SCANDAL && strong) STRONG_SCANDAL else KIND_TEXTS.getValue(kind)

/** A villager's tip: what the Notebook calls it, the two headlines, and what they say when noted (their voice). */
private data class TipTexts(val topic: String, val headline: String, val boldHeadline: String, val witness: String)

/** Every villager's tip (a TIP lead's subject is any present villager). */
private val TIPS: Map<String, TipTexts> = mapOf(
    "pilar" to TipTexts(
        "Pilar's early roses",
        "Pilar's roses bloom early",
        "ROSES IN THE RAIN!",
        "My roses opened a week early, dear. Write that down.",
    ),
    "teddy" to TipTexts(
        "Teddy's new shelves",
        "The Hardware Store adds shelves",
        "SHELVES GALORE!",
        "New shelves, more stock. Tell them to come and look.",
    ),
    "rudy" to TipTexts(
        "Rudy's first mangoes",
        "First mangoes reach the market",
        "MANGO SEASON IS HERE!",
        "First crate of mangoes came in. Sweetest I've seen.",
    ),
    "carmen" to TipTexts(
        "Carmen's double yolk",
        "Carmen's hen lays a double yolk",
        "DOUBLE YOLK WONDER!",
        "Two yolks in one egg. I kept the shell to prove it.",
    ),
    "mel" to TipTexts(
        "Mel's new dish",
        "Mel adds a dish to the menu",
        "NEW DISH AT MEL'S!",
        "New dish on the menu. Taste it first, then write.",
    ),
    "ramon" to TipTexts(
        "Ramon's new anvil",
        "The forge gets a new anvil",
        "NEW ANVIL RINGS OUT!",
        "New anvil. You can hear it from the bridge.",
    ),
    "joel" to TipTexts(
        "Joel's lucky find",
        "Joel finds a radio that still works",
        "JUNK TO TREASURE!",
        "Found an old radio in the pile. It still plays!",
    ),
    "lita" to TipTexts(
        "Lita's new recipe",
        "Lita shares a healthy recipe",
        "LITA'S SECRET RECIPE!",
        "A soup that's good for you and tastes good too.",
    ),
    "tomas" to TipTexts(
        "Tomas's quiet nights",
        "A month of quiet nights",
        "NOT ONE BREAK-IN!",
        "Not one break-in this month. I walked every night.",
    ),
    "nora" to TipTexts(
        "Nora's new press",
        "The Daily gets a new press",
        "THE DAILY GROWS!",
        "A new press for the Daily. Yes, I'm my own witness.",
    ),
    "rosa" to TipTexts(
        "Rosa's clean-up day",
        "Chief Rosa plans a clean-up day",
        "CLEAN-UP DAY CALLED!",
        "A clean-up day this week. Everyone is welcome.",
    ),
    "ben" to TipTexts(
        "Ben's kite day",
        "Councilor Ben wants a kite day",
        "KITES OVER THE VILLAGE?",
        "A kite day by the river. I'll bring the string.",
    ),
    "iris" to TipTexts(
        "Iris's new books",
        "The library gets new books",
        "BOOKS, BOOKS, BOOKS!",
        "A box of new books came in. Come and borrow one.",
    ),
    "joy" to TipTexts(
        "Joy's class garden",
        "Day care starts a garden",
        "LITTLE FARMERS!",
        "The children planted beans. They check them daily.",
    ),
    "dante" to TipTexts(
        "Dante's new bench",
        "A new bench by the fountain",
        "SIT DOWN, VILLAGE!",
        "Made a bench for the plaza. Sit on it, then write.",
    ),
    "ivy" to TipTexts(
        "Ivy's health check",
        "Free health checks this week",
        "FREE CHECK-UPS!",
        "Free checks this week. Tell everyone to come by.",
    ),
    "paolo" to TipTexts(
        "Paolo's village app",
        "Paolo builds a village app",
        "THE VILLAGE GOES ONLINE!",
        "I'm building an app for the village. It's in beta.",
    ),
    "celine" to TipTexts(
        "Celine's new bread",
        "Celine bakes a new bread",
        "FRESH FROM THE OVEN!",
        "A new pandesal recipe. Softer than ever.",
    ),
    "raf" to TipTexts(
        "Raf's new route",
        "Raf adds a tricycle route",
        "NEW RIDE IN TOWN!",
        "A new route to the quarry road. Same fare.",
    ),
    "mika" to TipTexts(
        "Mika's first scoop",
        "Mika files her first scoop",
        "A STAR REPORTER IS BORN!",
        "My first scoop! Well, it's yours now. Be kind.",
    ),
)

private fun tip(villagerId: String): TipTexts? = TIPS[villagerId]

/**
 * The Notebook's line for a lead: "Record harvest at Juan's · easy", "The road repair starts · easy", "Lita's new
 * recipe · easy" ([villagerId]: a TIP's subject). Every good-news lead is easy (one piece of evidence).
 */
fun leadNotebookLine(kind: LeadKind, facts: NewsFacts, villagerId: String? = null): String {
    val topic = if (kind == LeadKind.TIP) villagerId?.let(::tip)?.topic else null
    val effort = if (kind == LeadKind.SCANDAL) "hard" else "easy"
    return "${topic ?: fill(KIND_TEXTS.getValue(kind).notebook, facts)} · $effort"
}

/**
 * What [witnessId] says when the reporter notes them on a lead of [kind]: Rosa for projects, Pilar for harvests and
 * weddings (in their voices), the organiser for a contest, and a tip's villager in their own voice.
 */
fun witnessLine(kind: LeadKind, witnessId: String, facts: NewsFacts): String {
    if (kind == LeadKind.TIP) tip(witnessId)?.let { return mayorWords(it.witness, facts.level) }
    return fill(KIND_TEXTS.getValue(kind).witness, facts)
}

/**
 * The paper's headline: facts only ("Road repair begins") or [bold] ("ROAD REPAIR AT LAST!"). A SCANDAL's depends on
 * its strength: [strong] (three pieces, [scandalStrong]) "Chief Rosa skimmed ₱1,500 from the road repair fund", else
 * "Questions over ₱1,500 from the road repair fund".
 */
fun storyHeadline(
    kind: LeadKind,
    bold: Boolean,
    facts: NewsFacts,
    villagerId: String? = null,
    strong: Boolean = false,
): String {
    val tip = if (kind == LeadKind.TIP) villagerId?.let(::tip) else null
    val texts = kindTexts(kind, strong)
    return when {
        tip != null -> mayorWords(if (bold) tip.boldHeadline else tip.headline, facts.level)
        else -> fill(if (bold) texts.boldHeadline else texts.headline, facts)
    }
}

/** The story's two lines under the headline; a scandal's name its evidence ([strong] as in [storyHeadline]). */
fun storyBody(kind: LeadKind, facts: NewsFacts, strong: Boolean = false): List<String> =
    kindTexts(kind, strong).body.map { fill(it, facts) }

/** "By Juan". */
fun storyByline(reporter: String): String = "By $reporter"

/** What the STORY_RUNS notice says the story was about: "the road repair", "the record harvest", "Lita's tip". */
internal fun storyTopic(kind: LeadKind, subject: String): String = when (kind) {
    LeadKind.PROJECT_STARTED, LeadKind.PROJECT_FINISHED ->
        "the " + (TownProject.entries.firstOrNull { it.name == subject }?.title?.lowercase() ?: "town project")

    LeadKind.CONTEST_WINNER -> "the contest winner"

    LeadKind.RECORD_HARVEST -> "the record harvest"

    LeadKind.WEDDING -> "the wedding"

    LeadKind.TIP -> (Villagers.byId(subject)?.name?.let { "$it's" } ?: "a") + " tip"

    LeadKind.SCANDAL -> "the skimmed fund"
}

/** [text] with the seat's title for [level] ("Chief" before Town, "Mayor" from it). */
private fun mayorWords(text: String, level: TownLevel): String =
    if (level >= TownLevel.TOWN) text.replace("Chief", chiefTitle(level)) else text

private fun fill(template: String, facts: NewsFacts): String {
    val project = facts.project
    return mayorWords(template, facts.level)
        .replace("{name}", facts.name)
        .replace("{NAME}", facts.name.uppercase())
        .replace("{project}", project)
        .replace("{Project}", project.replaceFirstChar { it.uppercase() })
        .replace("{PROJECT}", project.uppercase())
        .replace("{kg}", facts.kg.toString())
        .replace("{villager}", facts.villager)
        .replace("{VILLAGER}", facts.villager.uppercase())
        .replace("{pesos}", pesos(facts.pesos))
}
