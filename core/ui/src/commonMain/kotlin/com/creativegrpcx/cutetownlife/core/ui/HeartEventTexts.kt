package com.creativegrpcx.cutetownlife.core.ui

/** Who says a line of a heart scene (CTL-895): the villager the scene is with, or the player. */
enum class SceneSpeaker { VILLAGER, YOU }

/** One line of a heart scene (CTL-895): [speaker] says [text]. */
data class SceneLine(val speaker: SceneSpeaker, val text: String)

/**
 * One beat of a heart scene (CTL-895): the villager says [line], then the player picks one of [replies] (two);
 * [better] is the index of the kinder, more attentive reply, the same as core:sim's `HeartEvent.better` for this beat.
 */
data class SceneBeat(val line: String, val replies: List<String>, val better: Int)

/**
 * The words of one heart event (CTL-895, D-1302's small scene): the [setting] line (where and when), the [opening]
 * lines, the [beats] (two), and the closing line, [closingBetter] when the last beat's reply was the better one, else
 * [closingOther] (the closing answers what the player said last). English, every line at most [MAX_LINE] characters.
 */
data class HeartScene(
    val setting: String,
    val opening: List<SceneLine>,
    val beats: List<SceneBeat>,
    val closingBetter: String,
    val closingOther: String,
) {
    /** The closing line after the player picked [replies] (one index a beat). */
    fun closing(replies: List<Int>): String =
        if (replies.lastOrNull() == beats.last().better) closingBetter else closingOther

    /** Every line, for checks. */
    val all: List<String>
        get() = listOf(setting) + opening.map { it.text } + beats.flatMap { listOf(it.line) + it.replies } +
            listOf(closingBetter, closingOther)

    companion object {
        /** The longest a line may be (as [VillagerLines.MAX_LINE]), so it fits the scene's text box. */
        const val MAX_LINE = VillagerLines.MAX_LINE
    }
}

private fun them(text: String) = SceneLine(SceneSpeaker.VILLAGER, text)

private fun you(text: String) = SceneLine(SceneSpeaker.YOU, text)

private fun beat(line: String, first: String, second: String, better: Int) =
    SceneBeat(line, listOf(first, second), better)

// Grandma Pilar: warm, old-fashioned; the chapel and its garden, the Planting Festival and the rice harvest.
private val PILAR: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The plaza fountain, after the market closes",
        opening = listOf(
            them("Sit with me a moment, dear. My knees like this bench."),
            you("Of course, Lola."),
            them("I've watched you work. You never stop, do you?"),
        ),
        beats = listOf(
            beat(
                "Do you miss the place you came from, dear?",
                "Sometimes. But this place feels like home already.",
                "Not really. I keep busy.",
                better = 0,
            ),
            beat(
                "This village was only six houses when I came.",
                "It must have changed a lot.",
                "Tell me what it was like back then, Lola.",
                better = 1,
            ),
        ),
        closingBetter = "Next time, dear. Bring a snack and I'll tell you everything.",
        closingOther = "Ah, but the fountain was here. Some things stay, dear.",
    ),
    4 to HeartScene(
        setting = "The chapel garden, early morning",
        opening = listOf(
            them("Ay, these weeds. They grow faster than my prayers."),
            you("Can I help, Lola?"),
            them("Kneel here, dear. Pull from the root, gently."),
        ),
        beats = listOf(
            beat(
                "The children used to help me. Now they're all at school.",
                "Kids are busy these days.",
                "Then I'll come when they can't. Just call me.",
                better = 1,
            ),
            beat(
                "The rain ruined my sampaguita bed last season.",
                "We'll plant it again together. What did it need?",
                "Maybe pick a hardier flower this time.",
                better = 0,
            ),
        ),
        closingBetter = "Morning sun and patience, dear. Like everything good.",
        closingOther = "Maybe. But I'm stubborn, dear. Like my sampaguita.",
    ),
    6 to HeartScene(
        setting = "Pilar's porch, as the sun goes down",
        opening = listOf(
            them("Look, dear. My mother's jade bangle. Cracked, see?"),
            you("It's still beautiful."),
            them("It cracked the night of the big storm, when I was a girl."),
        ),
        beats = listOf(
            beat(
                "We lost our house that night. Everyone slept in the chapel.",
                "That must have been frightening. Who looked after you?",
                "Storms are worse now, they say.",
                better = 0,
            ),
            beat(
                "The whole village rebuilt our house in a week. Bayanihan.",
                "So that's why you look after everyone now.",
                "A week? That's fast work.",
                better = 0,
            ),
        ),
        closingBetter = "You understand, dear. We carry each other. Always have.",
        closingOther = "Fast, and loud. And I've carried them all since, dear.",
    ),
    8 to HeartScene(
        setting = "Pilar's kitchen, before dawn",
        opening = listOf(
            them("Shh. Come in. I've never shown anyone this, dear."),
            them("My biko recipe. Mel has asked me for years."),
            you("And you're showing me?"),
        ),
        beats = listOf(
            beat(
                "I'm getting old. Someone should know it. Will you keep it safe?",
                "Shouldn't you give it to Mel instead?",
                "I'll keep it safe, Lola. And make it for you.",
                better = 1,
            ),
            beat(
                "The secret is the coconut milk. Stir it until your arm aches.",
                "Couldn't I just use a mixer?",
                "Then my arm will ache for you, Lola.",
                better = 1,
            ),
        ),
        closingBetter = "Ha! Good. Now stir, dear, and don't tell Mel.",
        closingOther = "A mixer! My lola would faint. Stir by hand, dear.",
    ),
    10 to HeartScene(
        setting = "The chapel steps, under the evening bell",
        opening = listOf(
            them("Sit, dear. The bell will ring soon."),
            them("When you first came, you looked so tired and so lost."),
            you("I remember. You gave me rice and a blanket."),
        ),
        beats = listOf(
            beat(
                "Now look at you. The whole village knows your name.",
                "Only because you introduced me to everyone.",
                "I've worked hard for it.",
                better = 0,
            ),
            beat(
                "I don't have grandchildren here, you know. Not by blood.",
                "The village loves you, Lola.",
                "You have me, Lola. If you'll have me.",
                better = 1,
            ),
        ),
        closingBetter = "Ay, dear. I already do. Come, the bell is ringing.",
        closingOther = "They do. But it's nice to hear you say it, dear.",
    ),
)

// Teddy: careful with money; the Hardware Store, Neighbors' Day.
private val TEDDY: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The Hardware Store, at closing time",
        opening = listOf(
            them("You again. Most people only come when something breaks."),
            you("I came to say thanks. The hoe held up."),
            them("Of course it did. I don't sell junk."),
        ),
        beats = listOf(
            beat(
                "You know why I keep the price tags so small?",
                "To fit more on the shelf?",
                "Tell me. I bet there's a reason.",
                better = 1,
            ),
            beat(
                "My father said: a fair price needs no shouting.",
                "He sounds like a wise man.",
                "Big tags sell more, though.",
                better = 0,
            ),
        ),
        closingBetter = "He was. Stingy too. I got both.",
        closingOther = "Hmph. Maybe. But I sleep fine at night.",
    ),
    4 to HeartScene(
        setting = "Behind the Hardware Store, among the crates",
        opening = listOf(
            them("Look at this. Half the nails rusted on the boat."),
            you("That's a lot of nails."),
            them("The supplier won't pay. Says it's the sea's fault."),
        ),
        beats = listOf(
            beat(
                "I can't raise prices on the farmers. Not this season.",
                "That's fair of you. They'll remember it.",
                "You could, though. Everyone needs nails.",
                better = 0,
            ),
            beat(
                "Help me sort these? Good ones left, rusty ones right.",
                "How much are you paying?",
                "Sure. Pass me a crate.",
                better = 1,
            ),
        ),
        closingBetter = "...You're all right. Free coffee on me. Once.",
        closingOther = "Ha! You learn fast. A smile's your pay.",
    ),
    6 to HeartScene(
        setting = "The Hardware Store's back step, at dusk",
        opening = listOf(
            them("Twenty years ago I built towers in Manila."),
            you("Really? I didn't know that."),
            them("Good money. Bad nights. No one knew my name."),
        ),
        beats = listOf(
            beat(
                "So I came home and opened this shop. People laughed.",
                "Well, the shop's doing fine.",
                "That took courage. Who laughed?",
                better = 1,
            ),
            beat(
                "My own brother. Said I'd be broke in a year.",
                "Does he still say that?",
                "And now the whole village builds with your tools.",
                better = 1,
            ),
        ),
        closingBetter = "...Huh. Never thought of it like that. Thanks.",
        closingOther = "He buys his nails here now. At full price.",
    ),
    8 to HeartScene(
        setting = "The Village Hall's records shelf, after hours",
        opening = listOf(
            them("Don't tell anyone you saw me here."),
            you("Teddy? Is that an envelope for the village fund?"),
            them("Every month. Since the year of the big flood."),
        ),
        beats = listOf(
            beat(
                "People think I'm tight with money. Let them.",
                "Your secret's safe with me.",
                "Why not tell them? They'd thank you.",
                better = 0,
            ),
            beat(
                "Neighbors' Day needs a new roof for the hall. Will you help?",
                "Count me in. I'll bring my hammer.",
                "Only if you put my name on it.",
                better = 0,
            ),
        ),
        closingBetter = "Good. Bring two hammers. Mine's always borrowed.",
        closingOther = "Ha. No names. That's the whole point.",
    ),
    10 to HeartScene(
        setting = "The Hardware Store's roof, looking over the village",
        opening = listOf(
            them("Come up. Mind the third rung, it wobbles."),
            them("See that roof? And that fence? Your work too now."),
            you("With your tools."),
        ),
        beats = listOf(
            beat(
                "I don't say this. So listen once. You made this place better.",
                "Just doing my part, Teddy.",
                "Coming from you, that means a lot.",
                better = 1,
            ),
            beat(
                "Here. A key to the back door. For when the shop's closed.",
                "I'll take care of it, Teddy. Thank you.",
                "Do I get a discount too?",
                better = 0,
            ),
        ),
        closingBetter = "Good. Friends don't knock. They still pay, though.",
        closingOther = "Don't push it. ...Maybe ten percent.",
    ),
)

// Rudy: up at four, knows every price; the wholesale market, the Summer Fruit Fair.
private val RUDY: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The wholesale market, before dawn",
        opening = listOf(
            them("Four o'clock and you're up? Most farmers are still snoring."),
            you("I couldn't sleep."),
            them("Then help me chalk the board. Tomato's up a peso."),
        ),
        beats = listOf(
            beat(
                "Do you know why I come so early?",
                "No. Why so early, Rudy?",
                "Because the market opens at five?",
                better = 0,
            ),
            beat(
                "The first hour is quiet. I hear the village wake up.",
                "It's lovely. The roosters, the carts, the river.",
                "I'd rather hear my alarm less.",
                better = 0,
            ),
        ),
        closingBetter = "Ha! You hear it too. Come early again sometime.",
        closingOther = "Then sleep, friend. The prices will wait for you.",
    ),
    4 to HeartScene(
        setting = "The market floor, after the buyers leave",
        opening = listOf(
            them("Three crates of eggplant. Spoiled in one night."),
            you("Was it the heat?"),
            them("The truck came late. The city buyers didn't care."),
        ),
        beats = listOf(
            beat(
                "I set the price fair, and still I lost money. Again.",
                "Prices go up and down, Rudy.",
                "That's hard. You work so carefully.",
                better = 1,
            ),
            beat(
                "Maybe I'm too soft. A real trader would charge more.",
                "The farmers trust you because you're fair.",
                "Then charge more. You've earned it.",
                better = 0,
            ),
        ),
        closingBetter = "Trust. Yes. That's worth more than a crate.",
        closingOther = "Maybe. But I'd lose sleep. And I sleep little already.",
    ),
    6 to HeartScene(
        setting = "The riverbank, with two cold fruit shakes",
        opening = listOf(
            them("My father sold mangoes in Divisoria. I was nine."),
            you("In Manila? That's far."),
            them("Every price in that market, I knew by heart."),
        ),
        beats = listOf(
            beat(
                "One day a man cheated us. A whole week's money.",
                "What did your father do?",
                "Markets can be rough.",
                better = 0,
            ),
            beat(
                "He said: we stay fair, even when others aren't.",
                "That sounds expensive.",
                "And that's why you run the market the way you do.",
                better = 1,
            ),
        ),
        closingBetter = "You see it. Most people just see the chalkboard.",
        closingOther = "It was. It still is. Worth it, though.",
    ),
    8 to HeartScene(
        setting = "The market office, after closing",
        opening = listOf(
            them("Close the door. I need a favour. A quiet one."),
            you("What is it?"),
            them("This phone. The Village Daily wants my prices on it."),
        ),
        beats = listOf(
            beat(
                "I know every price, but I can't work this thing.",
                "It's easy. Just tap the screen.",
                "I'll show you. Step by step, no rush.",
                better = 1,
            ),
            beat(
                "Don't tell Joel. The whole village would know by lunch.",
                "Joel would find out anyway.",
                "Not a word. Your secret stays here.",
                better = 1,
            ),
        ),
        closingBetter = "Good. Now, which button is 'send'? This one?",
        closingOther = "Then we work fast. Show me before he walks by.",
    ),
    10 to HeartScene(
        setting = "The market, at four in the morning",
        opening = listOf(
            them("Look. I chalked a new line on the board."),
            you("'Fair price: a friend's word.' What's that one?"),
            them("That's you. You never once asked me for a deal."),
        ),
        beats = listOf(
            beat(
                "Everyone haggles with me. You just... talked.",
                "I like talking with you more than haggling.",
                "Your prices were already fair.",
                better = 0,
            ),
            beat(
                "You're the only one I'd trust to open the market for me.",
                "Me, up at four every day? No thanks.",
                "Then I'll come early. We'll chalk it together.",
                better = 1,
            ),
        ),
        closingBetter = "Ha! Bring two shakes. Four o'clock, friend.",
        closingOther = "Ha! Fair. I'll keep the chalk warm for you anyway.",
    ),
)

// Carmen: believes in a plan; the cooperative and its bank window, the Rainy Day Bazaar.
private val CARMEN: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The cooperative, on a slow afternoon",
        opening = listOf(
            them("Sit down. I have five minutes in the schedule."),
            you("Only five?"),
            them("Five is generous. I usually give three."),
        ),
        beats = listOf(
            beat(
                "So. What's your plan for this year?",
                "I'm taking it day by day.",
                "I'm still working on it. Will you help me?",
                better = 1,
            ),
            beat(
                "Good. A plan starts with one small goal. What's yours?",
                "Get rich, I guess.",
                "Save enough to feel safe when storms come.",
                better = 1,
            ),
        ),
        closingBetter = "That's a real plan. I'll write it in my book.",
        closingOther = "Everyone says that. Start smaller. Write it down.",
    ),
    4 to HeartScene(
        setting = "The bank window, after the doors close",
        opening = listOf(
            them("The Santos family missed their payment again."),
            you("Is that bad?"),
            them("The rules say I mark their credit down. I hate this part."),
        ),
        beats = listOf(
            beat(
                "They lost their pigs to the fever. It wasn't laziness.",
                "Then the plan should have room for bad luck.",
                "Rules are rules, though.",
                better = 0,
            ),
            beat(
                "I could stretch their payments. More work for me.",
                "That sounds like you, Carmen. Fair and kind.",
                "Is that allowed?",
                better = 0,
            ),
        ),
        closingBetter = "Fair and kind. I'll put that on my desk. Thank you.",
        closingOther = "If I write the plan well, it is. Watch me.",
    ),
    6 to HeartScene(
        setting = "Carmen's porch, the ledger closed for once",
        opening = listOf(
            them("My mother borrowed from a five-six lender once."),
            you("The ones who take twenty percent?"),
            them("Twenty, then forty. We ate rice and salt for a year."),
        ),
        beats = listOf(
            beat(
                "That's why the cooperative matters to me. No one should...",
                "Lucky the cooperative is here now.",
                "...go through that. You make sure they don't.",
                better = 1,
            ),
            beat(
                "My first plan was a jar of coins under the bed. I was eight.",
                "And now you look after the whole village's savings.",
                "Under the bed? Was that safe?",
                better = 0,
            ),
        ),
        closingBetter = "A jar to a vault. Plans work, you see.",
        closingOther = "Not at all. Rats. That's why we have a bank now.",
    ),
    8 to HeartScene(
        setting = "The beach path, on Carmen's first day off",
        opening = listOf(
            them("I took a day off. It's not in the plan. I feel sick."),
            you("You'll be fine. It's one day."),
            them("One whole day. With no list. Help me, please."),
        ),
        beats = listOf(
            beat(
                "What do people do on days off?",
                "Whatever they like. What do you like, Carmen?",
                "Make a list of ways to relax, maybe?",
                better = 0,
            ),
            beat(
                "I used to love the sea. I haven't seen it in ten years.",
                "Ten years! You need to get out more.",
                "Then let's go now. No plan. Just walk.",
                better = 1,
            ),
        ),
        closingBetter = "No plan. Just walk. ...I can do that. With you.",
        closingOther = "I know. I know. It's on next year's list.",
    ),
    10 to HeartScene(
        setting = "The cooperative, at the day's last ledger line",
        opening = listOf(
            them("I keep a page for every member. Look at yours."),
            you("That's a lot of notes."),
            them("Deposits, loans, goals. And this line I added myself."),
        ),
        beats = listOf(
            beat(
                "'A friend I can plan with.' Is that silly?",
                "It's very tidy handwriting.",
                "Not silly at all. I'm glad you wrote it.",
                better = 1,
            ),
            beat(
                "I've never had a friend in my plans before. Only numbers.",
                "Then let's plan the next ten years. Together.",
                "Numbers are easier, though.",
                better = 0,
            ),
        ),
        closingBetter = "Ten years. I'll need a bigger book. Thank you.",
        closingOther = "They are. But you're worth the extra page.",
    ),
)

// Mel: feeds the village; the eatery, the Village Fiesta.
private val MEL: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The eatery kitchen, before the lunch rush",
        opening = listOf(
            them("Come, taste this sinigang. Be honest."),
            you("Is it a new recipe?"),
            them("My mother's. But something's missing. Taste."),
        ),
        beats = listOf(
            beat(
                "So? Too sour? Not sour enough?",
                "A little more tamarind, maybe? It's close.",
                "It's great! I'd eat anything you cook.",
                better = 0,
            ),
            beat(
                "Everyone says 'great'. Nobody tells me the truth.",
                "Well, it really is great.",
                "Then I'll always tell you the truth. Promise.",
                better = 1,
            ),
        ),
        closingBetter = "Good! You're my official taster now. Unpaid.",
        closingOther = "Hmph. Flatterer. Eat, then. Eat.",
    ),
    4 to HeartScene(
        setting = "The eatery, counting coins after closing",
        opening = listOf(
            them("Pork went up again. My adobo barely pays for itself."),
            you("Will you raise your prices?"),
            them("Then the tricycle drivers can't eat here. No."),
        ),
        beats = listOf(
            beat(
                "And the school kids. I feed some of them for free.",
                "That's so generous. Do they know?",
                "Isn't that bad for business?",
                better = 0,
            ),
            beat(
                "Maybe I could cook with what farmers can't sell.",
                "I'll bring you my bruised vegetables. Free.",
                "Buy early. Rudy's prices are best at five.",
                better = 0,
            ),
        ),
        closingBetter = "Free? Then you eat free too. That's the deal.",
        closingOther = "I know Rudy's prices. I'm up at five too!",
    ),
    6 to HeartScene(
        setting = "The eatery's back bench, under the star apple tree",
        opening = listOf(
            them("I almost worked in a hotel in Dubai once."),
            you("Really? What happened?"),
            them("Nanay got sick. Someone had to run the eatery."),
        ),
        beats = listOf(
            beat(
                "I was so angry. I cried into the rice for a month.",
                "But you stayed. That's what counts.",
                "That must have been so hard. Did you tell her?",
                better = 1,
            ),
            beat(
                "No. And then she taught me everything she knew.",
                "So every dish here is a little bit of her.",
                "Hotels would have taught you fancier dishes.",
                better = 0,
            ),
        ),
        closingBetter = "Yes. Every one. Here, have some turon. Happy tears.",
        closingOther = "Fancier, maybe. Never this good. Have some turon.",
    ),
    8 to HeartScene(
        setting = "The eatery, with the shutters half down",
        opening = listOf(
            them("Psst. Shutters down. This is top secret."),
            you("What are you planning?"),
            them("A surprise feast for Lola Pilar. For her birthday."),
        ),
        beats = listOf(
            beat(
                "She feeds everyone at the chapel. No one ever feeds her.",
                "Won't Joel find out?",
                "She'd love that. What can I do?",
                better = 1,
            ),
            beat(
                "I need the best rice in the village. Gold, if you can.",
                "Gold rice is hard. Maybe silver?",
                "I'll grow it for you. My best plot.",
                better = 1,
            ),
        ),
        closingBetter = "Yes! Not a word to anyone. Especially Joel.",
        closingOther = "Silver's fine. It's the love that counts. Shh!",
    ),
    10 to HeartScene(
        setting = "The eatery, after the last customer",
        opening = listOf(
            them("Sit. I made something only for you tonight."),
            you("What is it?"),
            them("A new dish. I named it after you. Don't laugh."),
        ),
        beats = listOf(
            beat(
                "My mother said: cook for people you love, and it shows.",
                "I can taste it. Thank you, Mel.",
                "It smells amazing. What's in it?",
                better = 0,
            ),
            beat(
                "You've eaten at my table more than anyone. You're family now.",
                "Your food's the best in town.",
                "Then this is my home too. Thank you, Mel.",
                better = 1,
            ),
        ),
        closingBetter = "Good. Family washes dishes. Here's a sponge.",
        closingOther = "It is. But family eats free. Remember that.",
    ),
)

// Ramon: gruff; the forge, ore and bars, the jewelry he made before tools.
private val RAMON: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The forge, the fire banked low",
        opening = listOf(
            them("Hmph. You're still here."),
            you("I wanted to watch you work."),
            them("Watch, then. Don't touch."),
        ),
        beats = listOf(
            beat(
                "This blade. My grandfather's. Needs a new edge.",
                "Want me to hold it?",
                "I'll stay quiet and watch.",
                better = 1,
            ),
            beat(
                "...You have steady eyes. Most people fidget.",
                "Your work is worth watching.",
                "I fidget on the inside.",
                better = 0,
            ),
        ),
        closingBetter = "Hmph. Come back tomorrow. Bring coal.",
        closingOther = "Ha. Honest. Fine. Come back sometime.",
    ),
    4 to HeartScene(
        setting = "The forge, on a hot afternoon",
        opening = listOf(
            them("Bad bar. Cracked in the fire. Third time this week."),
            you("Is it the quarry's ore?"),
            them("No. My arm's slower. The heat's not right anymore."),
        ),
        beats = listOf(
            beat(
                "Forty years at this anvil. Maybe I should stop.",
                "Maybe you should rest a bit.",
                "Teach me to work the bellows. Your arm can rest.",
                better = 1,
            ),
            beat(
                "Hmph. You'd stand in this heat? For an old man?",
                "Only for an hour.",
                "For a friend. Show me where to stand.",
                better = 1,
            ),
        ),
        closingBetter = "...Left of the anvil. Pump slow. Slower. Good.",
        closingOther = "An hour's something. Pump slow. Don't burn yourself.",
    ),
    6 to HeartScene(
        setting = "The forge, after the fire goes out",
        opening = listOf(
            them("That box. On the shelf. Bring it here."),
            you("It's heavy. What's inside?"),
            them("Rings. Bracelets. I made jewelry before tools."),
        ),
        beats = listOf(
            beat(
                "My wife wore the first ring I ever made. Crooked thing.",
                "She must have loved it, crooked or not.",
                "You must have improved since then.",
                better = 0,
            ),
            beat(
                "She's been gone nine years. I stopped making pretty things.",
                "Maybe it's time to sell these?",
                "These are beautiful, Ramon. She'd want you to make more.",
                better = 1,
            ),
        ),
        closingBetter = "...Maybe. A bracelet. For the young ones. Maybe.",
        closingOther = "Not for sale. Put the box back. ...Gently.",
    ),
    8 to HeartScene(
        setting = "Outside the forge, at first light",
        opening = listOf(
            them("Take this. Don't read it."),
            you("A letter? Who's it for?"),
            them("My son. In Cebu. We haven't spoken in years."),
        ),
        beats = listOf(
            beat(
                "Post it for me. My hands shake at the hall.",
                "I'll take it today, Ramon. First thing.",
                "Why don't you call him instead?",
                better = 0,
            ),
            beat(
                "If he doesn't write back... that's fine. Hmph.",
                "Whatever happens, you tried. That matters.",
                "He'll write back. Everyone does.",
                better = 0,
            ),
        ),
        closingBetter = "...Yes. Thank you. Go, before I change my mind.",
        closingOther = "Hmph. We'll see. Go, before I change my mind.",
    ),
    10 to HeartScene(
        setting = "The forge, a new fire lit",
        opening = listOf(
            them("My son wrote back. He's coming for Christmas."),
            you("Ramon! That's wonderful."),
            them("Hmph. Yes. Because you took the letter."),
        ),
        beats = listOf(
            beat(
                "I made you something. Don't make a fuss.",
                "Is it a new hoe?",
                "A little iron horse? Ramon, it's beautiful.",
                better = 1,
            ),
            beat(
                "My wife used to say: a forge is warm, but friends are warmer.",
                "She was right. Thank you, Ramon.",
                "The forge is pretty warm, though.",
                better = 0,
            ),
        ),
        closingBetter = "Hmph. Don't tell anyone I said that. Go on.",
        closingOther = "Ha! It is. Now go. Before I get soft.",
    ),
)

// Joel: knows every rumour; the tricycle terminal and the junkshop.
private val JOEL: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The tricycle terminal, between rides",
        opening = listOf(
            them("Psst. Want to know what everyone says about you?"),
            you("Should I be worried?"),
            them("Relax. Mostly good. Mostly."),
        ),
        beats = listOf(
            beat(
                "Rudy says you're honest. Mel says you eat too fast.",
                "Ha! Mel's right. What do you think of me?",
                "What else do they say?",
                better = 0,
            ),
            beat(
                "Me? Nobody ever asks what I think.",
                "Well, I'm asking. I'd like to know.",
                "You're the one with the news, though.",
                better = 0,
            ),
        ),
        closingBetter = "...I think you're all right. Don't spread it.",
        closingOther = "True. News is my job. Come back for more.",
    ),
    4 to HeartScene(
        setting = "The junkshop yard, among the scrap",
        opening = listOf(
            them("Two drivers fought over the morning route. Again."),
            you("Over passengers?"),
            them("Over the market run. It's the only one that pays."),
        ),
        beats = listOf(
            beat(
                "I'm the dispatcher. They both blame me.",
                "Just pick one and move on.",
                "That's not fair on you. What happened?",
                better = 1,
            ),
            beat(
                "Maybe they could take turns? Odd days, even days?",
                "That's a good idea, Joel. Try it.",
                "They'd still fight, probably.",
                better = 0,
            ),
        ),
        closingBetter = "Yeah? Okay. Odd days, even days. I'll try it.",
        closingOther = "Probably. But I'll try anyway. Thanks.",
    ),
    6 to HeartScene(
        setting = "The bridge, watching the river at dusk",
        opening = listOf(
            them("I studied journalism once. In the city. One year."),
            you("You'd make a great reporter."),
            them("Ha. My brothers needed school fees more than I did."),
        ),
        beats = listOf(
            beat(
                "So now I spread rumours instead of news. Funny, right?",
                "Rumours are kind of news.",
                "It's not funny. You gave up a lot for them.",
                better = 1,
            ),
            beat(
                "Two of them are teachers now. One's a nurse.",
                "Teachers don't earn much, though.",
                "That's your story, Joel. And it's a good one.",
                better = 1,
            ),
        ),
        closingBetter = "...Huh. Nobody ever called it a story. Thanks.",
        closingOther = "Ha! True. But they're happy. That's the news.",
    ),
    8 to HeartScene(
        setting = "Behind the junkshop, under a tarp",
        opening = listOf(
            them("Promise you won't tell? This one's real."),
            you("I promise. What's under the tarp?"),
            them("The old village jeepney. I'm rebuilding it."),
        ),
        beats = listOf(
            beat(
                "Piece by piece. Three years now. For the Fiesta.",
                "Three years! Can I help?",
                "Does it actually run?",
                better = 0,
            ),
            beat(
                "First secret I ever kept. It feels strange.",
                "Strange good or strange bad?",
                "Then I'll keep it with you. Two of us now.",
                better = 1,
            ),
        ),
        closingBetter = "Two of us. Okay. Pass me that wrench, partner.",
        closingOther = "Good strange. I think. Pass me that wrench.",
    ),
    10 to HeartScene(
        setting = "The jeepney, rolling down the village road",
        opening = listOf(
            them("Hop in! First ride. You get the front seat."),
            you("It runs! Joel, it really runs!"),
            them("Couldn't have finished it without you."),
        ),
        beats = listOf(
            beat(
                "You know what the village says about us now?",
                "What do they say?",
                "Whatever it is, you started it.",
                better = 0,
            ),
            beat(
                "They say Joel finally has a best friend. True?",
                "You have lots of friends, Joel.",
                "True. Tell everyone. That one's not a rumour.",
                better = 1,
            ),
        ),
        closingBetter = "Ha! Front page news. Hold on, here's the hill!",
        closingOther = "Maybe. But you're the one in the front seat.",
    ),
)

private val SCENES: Map<String, Map<Int, HeartScene>> = mapOf(
    "pilar" to PILAR,
    "teddy" to TEDDY,
    "rudy" to RUDY,
    "carmen" to CARMEN,
    "mel" to MEL,
    "ramon" to RAMON,
    "joel" to JOEL,
)

/** The words of [villagerId]'s heart event at [hearts] hearts (CTL-895), or null when none is written. */
fun heartScene(villagerId: String, hearts: Int): HeartScene? = SCENES[villagerId]?.get(hearts)

/** The villagers with heart scenes written, in the roster's order (for checks). */
val VILLAGERS_WITH_HEART_SCENES: List<String> = SCENES.keys.toList()
