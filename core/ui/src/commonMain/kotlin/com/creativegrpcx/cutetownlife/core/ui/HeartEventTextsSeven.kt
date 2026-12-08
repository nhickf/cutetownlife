package com.creativegrpcx.cutetownlife.core.ui

// CTL-923: the heart scenes of the last seven villagers (CTL-920's events): friendship, not romance. Each beat's
// better reply sits at core:sim's HeartEvents.better index for that villager and threshold.

private fun them(text: String) = SceneLine(SceneSpeaker.VILLAGER, text)

private fun you(text: String) = SceneLine(SceneSpeaker.YOU, text)

private fun beat(line: String, first: String, second: String, better: Int) =
    SceneBeat(line, listOf(first, second), better)

// Rosa: the long-serving Village Chief; the road she wants rebuilt, and her retirement.
internal val ROSA_SCENES: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The Village Hall, Rosa at her desk under a stack of forms",
        opening = listOf(
            them("Sit, sit. Mind the papers. They bite."),
            you("Is this all about the road?"),
            them("Twenty years of letters about one road. Yes."),
        ),
        beats = listOf(
            beat(
                "The province says 'next year'. They said that in my first term.",
                "Maybe they'll never fix it.",
                "Then we keep writing. I'll sign the next letter too.",
                better = 1,
            ),
            beat(
                "You'd sign it? A newcomer, asking for our road?",
                "It's my road now too. I use it every day.",
                "If it helps you, sure.",
                better = 0,
            ),
        ),
        closingBetter = "'My road too.' Good. I'll put that in the letter.",
        closingOther = "It helps. Every name helps. Thank you.",
    ),
    4 to HeartScene(
        setting = "The broken stretch of road past the bridge, morning",
        opening = listOf(
            them("Look at this hole. A jeep lost a wheel here last month."),
            you("It's deeper than it looks."),
            them("Everything here is. Hold the measuring tape, please."),
        ),
        beats = listOf(
            beat(
                "Forty centimetres. The province wants a photo and a number.",
                "Then let's give them both. Stand back, I'll take it.",
                "Why not just fill it with gravel?",
                better = 0,
            ),
            beat(
                "My father fixed this road with his own hands, once.",
                "He sounds like he was a lot like you.",
                "Roads were simpler then, I guess.",
                better = 0,
            ),
        ),
        closingBetter = "Stubborn, you mean. Yes. I got it from him.",
        closingOther = "Nothing was simpler. People just didn't complain.",
    ),
    6 to HeartScene(
        setting = "The plaza after a council meeting, Rosa rubbing her temples",
        opening = listOf(
            them("Ben talked for an hour. About goats. Again."),
            you("Did the council decide anything?"),
            them("That we'd meet again. We always decide that."),
        ),
        beats = listOf(
            beat(
                "Some days I wonder if I'm too old for this chair.",
                "Maybe you've earned a rest, Chief.",
                "Who else would keep the council from talking forever?",
                better = 1,
            ),
            beat(
                "Ha. Nobody. That's the trouble with being needed.",
                "You'll find someone to take over one day.",
                "Then let people help you carry it.",
                better = 1,
            ),
        ),
        closingBetter = "Help? I'm the Chief. ...Though you're right. I'll ask.",
        closingOther = "One day. Not today. But I'll look. Thank you.",
    ),
    8 to HeartScene(
        setting = "Rosa's kitchen, a pot of rice cakes cooling on the table",
        opening = listOf(
            them("My mother's recipe. I make it when I can't sleep."),
            you("Can't sleep? Is something wrong?"),
            them("I've decided. After the next harvest, I'll step down."),
        ),
        beats = listOf(
            beat(
                "Forty years as Chief. I don't know who I am without it.",
                "You're Rosa. That was always the best part.",
                "You'll have more time for cooking, at least.",
                better = 0,
            ),
            beat(
                "Don't tell Ben. He'll make a speech. A long one.",
                "He'll make one anyway. He'll miss you.",
                "Your secret is safe with me.",
                better = 1,
            ),
        ),
        closingBetter = "Good. Have a rice cake. That's how I pay for secrets.",
        closingOther = "He will. And I'll pretend I don't miss him back.",
    ),
    10 to HeartScene(
        setting = "The road past the bridge at sunset, fresh gravel underfoot",
        opening = listOf(
            them("The province sent the gravel. Twenty years. Twenty!"),
            you("Your letters worked."),
            them("Our letters. Your name was on the last five."),
        ),
        beats = listOf(
            beat(
                "When I step down, someone has to keep this village going.",
                "The council will choose well.",
                "I'll help, Chief. Whatever the village needs.",
                better = 1,
            ),
            beat(
                "Then promise me. Keep the road, the hall, the people.",
                "I promise. Especially the people.",
                "I'll do my best.",
                better = 0,
            ),
        ),
        closingBetter = "Then I can rest. The village is in good hands.",
        closingOther = "Your best is plenty. I've watched it. Thank you.",
    ),
)

// Ben: the loud, cheerful councilor; Rosa's rival and her oldest friend.
internal val BEN_SCENES: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The plaza, Ben on an upturned crate",
        opening = listOf(
            them("Friends! Neighbours! Vote Ben! For... something!"),
            you("Is there an election?"),
            them("Not for a year! Ha! It's good to practise!"),
        ),
        beats = listOf(
            beat(
                "So, newcomer! What should the council do first?",
                "What would you do first, Councilor?",
                "Fix the road. Everyone talks about it.",
                better = 0,
            ),
            beat(
                "Me? A fiesta every month! Rosa says no. Rosa says no a lot.",
                "A fiesta every month sounds great!",
                "She keeps you honest, then.",
                better = 1,
            ),
        ),
        closingBetter = "Honest! Ha! Don't tell her you said that. She'll gloat.",
        closingOther = "See? The people want it! I'll tell Rosa you said so!",
    ),
    4 to HeartScene(
        setting = "The eatery, Ben with a plate of braised pork",
        opening = listOf(
            them("Sit! Eat! Mel's pork is the best thing on this island."),
            you("You say that about every dish."),
            them("And I'm right every time! Ha!"),
        ),
        beats = listOf(
            beat(
                "My wife says I talk too much at council.",
                "Do you? I hadn't noticed.",
                "Maybe. But you always say what people think.",
                better = 1,
            ),
            beat(
                "Somebody has to! Rosa thinks. I say. We work well.",
                "You two sound like a good team.",
                "So you two do get along?",
                better = 1,
            ),
        ),
        closingBetter = "Get along? We argue! ...It's the same thing, after forty years.",
        closingOther = "Team! Ha! Don't let her hear that word. She'll frown.",
    ),
    6 to HeartScene(
        setting = "Ben's backyard, a fruit shake in each hand",
        opening = listOf(
            them("Here. It's a shake. Pretend it's coffee. I do."),
            you("Thanks, Ben. What's the occasion?"),
            them("I lost a vote today. Seven to one. Badly!"),
        ),
        beats = listOf(
            beat(
                "A plan for a new market roof. Nobody wanted to pay for it.",
                "It was a good plan. It just needs a second try.",
                "Maybe it cost too much.",
                better = 0,
            ),
            beat(
                "Rosa voted no too. Then she sent me her own roof plan.",
                "She's helping you, in her way.",
                "That sounds like stealing your idea.",
                better = 0,
            ),
        ),
        closingBetter = "Her way. Yes. Forty years of her way. I'd miss it.",
        closingOther = "Ha! It's a better plan than mine. Don't tell her.",
    ),
    8 to HeartScene(
        setting = "The old schoolhouse steps, evening",
        opening = listOf(
            them("Rosa and I sat on these steps as kids. Arguing."),
            you("About what?"),
            them("Marbles. Then the river. Then the whole village."),
        ),
        beats = listOf(
            beat(
                "People ask why we still fight. Why we never stopped being friends.",
                "Why didn't you stop?",
                "Because you both fight for the same village.",
                better = 1,
            ),
            beat(
                "The big storm. She carried me to the chapel. Broken leg.",
                "She never told anyone, did she?",
                "That must have hurt.",
                better = 0,
            ),
        ),
        closingBetter = "Never once. So I argue with her. It's how I say thank you.",
        closingOther = "The leg? Nothing to my pride! She was nine. I was twelve!",
    ),
    10 to HeartScene(
        setting = "The Village Hall at night, Ben alone with a speech",
        opening = listOf(
            them("Rosa told you she's stepping down, didn't she?"),
            you("She asked me not to tell you."),
            them("Ha! I've known for weeks. I'm writing her a speech."),
        ),
        beats = listOf(
            beat(
                "It's forty pages. Too long?",
                "Read me the best page. Just one.",
                "Forty pages is a lot, Ben.",
                better = 0,
            ),
            beat(
                "'Rosa, you were right. Mostly.' That's the best page.",
                "That's a long speech for one line.",
                "That's the only page she needs.",
                better = 1,
            ),
        ),
        closingBetter = "One page, then. You're a good friend. To both of us.",
        closingOther = "Long? Ha! She'll read every word. She always does.",
    ),
)

// Lita: the health worker who worries about everyone; Ivy's mother.
internal val LITA_SCENES: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The health station, check-up day",
        opening = listOf(
            them("Sit down. Arm out. When did you last drink water?"),
            you("This morning?"),
            them("This morning. It's three o'clock. Drink. Now."),
        ),
        beats = listOf(
            beat(
                "Farmers, fishers, miners. Nobody here drinks enough.",
                "I'm fine, really.",
                "I'll keep a bottle with me. Promise.",
                better = 1,
            ),
            beat(
                "Good. And sleep. How many hours last night?",
                "Eight. I'm careful about that.",
                "Not enough. The market starts early.",
                better = 1,
            ),
        ),
        closingBetter = "Honest. Good. Go to bed early tonight. Doctor's orders.",
        closingOther = "Hm. I'll check again next week. I always check.",
    ),
    4 to HeartScene(
        setting = "The village path, Lita with her medicine bag",
        opening = listOf(
            them("Home visits today. Carry the scale? My back hurts."),
            you("Of course. Where to first?"),
            them("Old Mang Pedro. Then the twins with the cough."),
        ),
        beats = listOf(
            beat(
                "Ivy wants to take over the visits one day. She's good.",
                "You must be proud of her.",
                "Does that worry you?",
                better = 0,
            ),
            beat(
                "Proud. And scared. She worries like me. Too much.",
                "She has to learn on her own.",
                "Then she'll care for people the way you do.",
                better = 1,
            ),
        ),
        closingBetter = "The way I do. ...I hope with more sleep, though.",
        closingOther = "On her own. Yes. I know. I'll try to let her.",
    ),
    6 to HeartScene(
        setting = "The health station after closing, a cup of tea each",
        opening = listOf(
            them("The fever went around the school this week. Nine children."),
            you("Are they all right?"),
            them("All better. I didn't sleep for three nights."),
        ),
        beats = listOf(
            beat(
                "Who looks after the health worker? Nobody asks that.",
                "You do it so well, though.",
                "I'm asking. How are you, really?",
                better = 1,
            ),
            beat(
                "Tired. Happy. Tired. Thank you for asking.",
                "Let me bring you dinner tomorrow.",
                "You should take a day off.",
                better = 0,
            ),
        ),
        closingBetter = "Dinner. Chicken soup, if you know where to find it.",
        closingOther = "A day off! Ha. Next year. Maybe. Drink your tea.",
    ),
    8 to HeartScene(
        setting = "The river path at dusk, Lita walking slowly",
        opening = listOf(
            them("Ivy said you were kind to her. She doesn't say that often."),
            you("She's easy to be kind to."),
            them("She gets that from her father. He passed when she was six."),
        ),
        beats = listOf(
            beat(
                "I became a health worker after. I couldn't help him in time.",
                "And now you help everyone else in time.",
                "That must have been very hard.",
                better = 0,
            ),
            beat(
                "I've never told Ivy why I chose this work.",
                "Maybe one day she'll want to know.",
                "I think she already knows, somehow.",
                better = 0,
            ),
        ),
        closingBetter = "Maybe. You're good to talk to. Better than tea.",
        closingOther = "Hm. She always did see more than I said.",
    ),
    10 to HeartScene(
        setting = "The health station, a new sign over the door",
        opening = listOf(
            them("Look. 'Barangay Health Station'. A real sign at last."),
            you("It looks wonderful."),
            them("The village paid for it. You paid for part of it."),
        ),
        beats = listOf(
            beat(
                "This village was so tired when you came. People were sick.",
                "Everyone pitched in, not just me.",
                "It's healthier now. You did that.",
                better = 1,
            ),
            beat(
                "No. We did. Thank you for looking after our village's health.",
                "It's what neighbours do.",
                "Thank you for looking after mine.",
                better = 1,
            ),
        ),
        closingBetter = "Always. Now drink some water. Some things never change.",
        closingOther = "Neighbours. Yes. The best medicine there is.",
    ),
)

// Tomas: quiet, the night patrol; knows every secret and tells none.
internal val TOMAS_SCENES: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The plaza at night, Tomas with a flashlight",
        opening = listOf(
            them("Late. You should be home."),
            you("I couldn't sleep. Can I walk with you?"),
            them("...Fine. Stay on the path. Don't talk too loud."),
        ),
        beats = listOf(
            beat(
                "Night sounds different. You hear the village breathe.",
                "I hear it. The river, the frogs.",
                "It's just quiet to me.",
                better = 0,
            ),
            beat(
                "Most people talk the whole walk.",
                "I'll stay quiet, then.",
                "Sorry. Should I go home?",
                better = 0,
            ),
        ),
        closingBetter = "...Good. Same time tomorrow, if you can't sleep.",
        closingOther = "No. Stay. Just... listen.",
    ),
    4 to HeartScene(
        setting = "The bridge at midnight, Tomas leaning on the rail",
        opening = listOf(
            them("Grilled fish. Mel saves me one. Want half?"),
            you("Thank you. Do you eat out here every night?"),
            them("Every night. Twenty-two years."),
        ),
        beats = listOf(
            beat(
                "People think the night watch is boring.",
                "Is it?",
                "I think it's important. Someone has to keep watch.",
                better = 1,
            ),
            beat(
                "Last week I found a lost goat. And a lost boy. Same night.",
                "Did they find their way home?",
                "Which one was harder to catch?",
                better = 0,
            ),
        ),
        closingBetter = "Both did. The goat first. Don't tell the boy.",
        closingOther = "The goat. The boy just wanted someone to walk him home.",
    ),
    6 to HeartScene(
        setting = "Behind the market at night, a light on in one window",
        opening = listOf(
            them("That window. Every night at two. Same light."),
            you("Whose house is it?"),
            them("Someone's. They have a reason. I know it."),
        ),
        beats = listOf(
            beat(
                "I could tell you. Most people would want to know.",
                "It's their secret. You don't have to tell me.",
                "Is it something bad?",
                better = 0,
            ),
            beat(
                "No. It's kind. Something they do for a neighbour. In secret.",
                "Then they'll tell people one day, if they want.",
                "Then I'm glad you keep it for them.",
                better = 1,
            ),
        ),
        closingBetter = "Somebody has to. ...I'm glad you didn't ask.",
        closingOther = "Maybe. Maybe never. That's theirs to choose.",
    ),
    8 to HeartScene(
        setting = "The watch hut at dawn, Tomas pouring two cups of coffee",
        opening = listOf(
            them("End of the shift. This is my favourite part."),
            you("The coffee?"),
            them("The light. The village waking up safe. Then coffee."),
        ),
        beats = listOf(
            beat(
                "I joined the watch after a fire. I was the one who saw it.",
                "You must have been very scared.",
                "And you've watched ever since.",
                better = 1,
            ),
            beat(
                "Nobody thanks the night watch. They're asleep. That's the point.",
                "Then I'm saying it. Thank you, Tomas.",
                "That doesn't seem fair.",
                better = 1,
            ),
        ),
        closingBetter = "...Hm. That's the first time. I'll remember it.",
        closingOther = "Fair enough. Sleep is the thanks. I'll take it.",
    ),
    10 to HeartScene(
        setting = "The bridge at night, the whole village dark below",
        opening = listOf(
            them("Come here. Stand where I stand."),
            you("Oh. You can see every house from here."),
            them("Every roof. Every lamp. I check them all, every night."),
        ),
        beats = listOf(
            beat(
                "I've never shown anyone this spot.",
                "Thank you for trusting me with it.",
                "Why show me now?",
                better = 0,
            ),
            beat(
                "That one's yours. The light's still on. You work too late.",
                "You keep an eye on my house too?",
                "I'll turn it off earlier. Promise.",
                better = 0,
            ),
        ),
        closingBetter = "Every night. Like the rest. You're one of mine now.",
        closingOther = "You won't. But it's good to know where you are.",
    ),
)

// Iris: the librarian who loves rare finds; the museum she dreams of.
internal val IRIS_SCENES: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The library, Iris on a ladder between the shelves",
        opening = listOf(
            them("Oh! A visitor! Hand me that book? The green one."),
            you("This one? It's falling apart."),
            them("It's a hundred years old. It's allowed to."),
        ),
        beats = listOf(
            beat(
                "Most people come in to get out of the rain.",
                "I came in to get out of the rain.",
                "I came to see what you keep in here.",
                better = 1,
            ),
            beat(
                "Then look at this. A map of the village from 1920.",
                "The river was in a different place!",
                "It looks like the same village.",
                better = 0,
            ),
        ),
        closingBetter = "You see it! Come back. I have a hundred more.",
        closingOther = "Look closer. The river moved. Come back and I'll show you.",
    ),
    4 to HeartScene(
        setting = "The quarry's edge, Iris with a magnifying glass",
        opening = listOf(
            them("Don't step there! Sorry. There's a shell in that rock."),
            you("A shell? Up here?"),
            them("This was all sea, once. Isn't that wonderful?"),
        ),
        beats = listOf(
            beat(
                "The miners break these open every day. They don't look.",
                "They have work to do, I suppose.",
                "I'll keep anything odd I find for you.",
                better = 1,
            ),
            beat(
                "You'd do that? Fossils, crystals, old things?",
                "If it's not worth selling, sure.",
                "Anything that looks like it has a story.",
                better = 1,
            ),
        ),
        closingBetter = "A story. Yes! That's what makes a thing rare.",
        closingOther = "Ha. Most of the best things aren't. Thank you, though.",
    ),
    6 to HeartScene(
        setting = "The library's back room, boxes of old things",
        opening = listOf(
            them("My collection. Don't laugh."),
            you("I won't. What is all this?"),
            them("A bottle from the old pier. Coins. A carabao bell."),
        ),
        beats = listOf(
            beat(
                "I want a museum. A small one. A room the whole village owns.",
                "The village should have that. It's a lovely idea.",
                "Would people actually visit?",
                better = 0,
            ),
            beat(
                "The council says there's no money. There's never money.",
                "Then we start small. One shelf.",
                "Maybe you could sell some of it.",
                better = 0,
            ),
        ),
        closingBetter = "One shelf. ...Yes. One shelf is a museum, if you mean it.",
        closingOther = "Sell it? No. These belong to everyone. That's the point.",
    ),
    8 to HeartScene(
        setting = "The library at closing, rain on the windows",
        opening = listOf(
            them("I found a letter in an old book. From 1952."),
            you("Who wrote it?"),
            them("A girl, to her mother. She'd gone to Manila. She was scared."),
        ),
        beats = listOf(
            beat(
                "I left home for university too. I was scared. I came back.",
                "And the village is glad you did.",
                "Did you ever wish you'd stayed away?",
                better = 0,
            ),
            beat(
                "Some people here think a librarian is a waste of a degree.",
                "Does that bother you?",
                "They don't know what they'd lose.",
                better = 1,
            ),
        ),
        closingBetter = "...Thank you. I'll put the letter in the museum. First shelf.",
        closingOther = "A little. Then someone borrows a book. And I'm fine.",
    ),
    10 to HeartScene(
        setting = "The library's corner, one glass case under a lamp",
        opening = listOf(
            them("Close your eyes. Okay, open. The first display!"),
            you("Iris, it's the shell from the quarry."),
            them("And the letter, and the bell. And your amethyst."),
        ),
        beats = listOf(
            beat(
                "It's only one case. Is it silly?",
                "A little, but in a good way.",
                "It's the start of a museum. It's perfect.",
                better = 1,
            ),
            beat(
                "I wrote a card for every piece. Who found it, and where.",
                "Then the village will remember who we were.",
                "Did you put my name on one?",
                better = 0,
            ),
        ),
        closingBetter = "That's all I ever wanted. Thank you for finding it with me.",
        closingOther = "On three of them. Rare finds, all of them. Like you.",
    ),
)

/**
 * Joy: the day care teacher who will teach the player's children; the kids and the Planting Festival. Her 6 hearts
 * scene has one line in two variants: [hasChild] when the player has a child (Player.family), else without.
 */
private fun joyScenes(hasChild: Boolean): Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The day care yard, small chairs everywhere",
        opening = listOf(
            them("Careful! Don't sit on that chair. It's for a four-year-old."),
            you("They're tiny! How many children come here?"),
            them("Eleven. Twelve on market days. Loud, all of them."),
        ),
        beats = listOf(
            beat(
                "Want to help? We're drawing our favourite animal.",
                "Sure. Can I draw a carabao?",
                "I'm not very good at drawing.",
                better = 0,
            ),
            beat(
                "Little Nico says your carabao looks like a potato.",
                "He's right, honestly.",
                "Tell Nico it's a very strong potato.",
                better = 1,
            ),
        ),
        closingBetter = "Ha! Nico loves it now. You're a natural. Come back!",
        closingOther = "Honest! Good. The kids respect honesty. Come back!",
    ),
    4 to HeartScene(
        setting = "The rice fields by the school, the morning before planting",
        opening = listOf(
            them("I'm running the Planting Festival this year! Me!"),
            you("That's great, Joy!"),
            them("It's terrifying. Grown-ups are harder than kids."),
        ),
        beats = listOf(
            beat(
                "I want the children to plant the first row. Is that silly?",
                "No. It's the best part of the whole festival.",
                "Won't they plant it crooked?",
                better = 0,
            ),
            beat(
                "Crooked rows, muddy feet, everyone laughing. That's the dream.",
                "Then that's what we'll make happen.",
                "As long as the rice still grows.",
                better = 0,
            ),
        ),
        closingBetter = "'We.' You said 'we'. I'm holding you to that!",
        closingOther = "It always does! Rice forgives. Like children.",
    ),
    6 to HeartScene(
        setting = "The Planting Festival, the children in the mud",
        opening = listOf(
            them("Look at them! Mud up to their knees and so happy!"),
            them(
                if (hasChild) {
                    "Next year your little one plants a row too. I've saved a spot!"
                } else {
                    "Every year I hope for a new little one in my class."
                },
            ),
            you("You love this, don't you?"),
        ),
        beats = listOf(
            beat(
                "My mother ran the day care too. She taught half the village.",
                "So you're carrying it on.",
                "She must be so proud of you.",
                better = 1,
            ),
            beat(
                "She passed before she saw me take over. I think she knows.",
                "I'm sure she'd love what you've done.",
                "I'm sure she knows, Joy. Look at them.",
                better = 1,
            ),
        ),
        closingBetter = "...Yes. Look at them. Thank you. Now help me wash them!",
        closingOther = "I hope so. Oh no, Nico's eating mud. Excuse me!",
    ),
    8 to HeartScene(
        setting = "The day care after the children go home, Joy on the floor",
        opening = listOf(
            them("Sit. The floor is the only place left. Crayons everywhere."),
            you("Long day?"),
            them("Mia's parents are moving to the city. She cried all day."),
        ),
        beats = listOf(
            beat(
                "So did I. After she left. Don't tell anyone.",
                "Is that unprofessional?",
                "It means you love them. That's the job.",
                better = 1,
            ),
            beat(
                "I give each child a drawing when they leave. For their wall.",
                "What will you draw for Mia?",
                "She'll keep it her whole life.",
                better = 0,
            ),
        ),
        closingBetter = "Our village. The river and the plaza. So she remembers us.",
        closingOther = "I hope so. I still have mine, from my mother.",
    ),
    10 to HeartScene(
        setting = "The day care, a drawing pinned at the children's height",
        opening = listOf(
            them("The children made you something. Close your eyes!"),
            you("Is that... me? With a carabao?"),
            them("A very strong potato. Nico insisted."),
        ),
        beats = listOf(
            beat(
                "They call you 'the helper'. That's a big title here.",
                "The best title I've ever had.",
                "I didn't do that much.",
                better = 0,
            ),
            beat(
                "You came when I needed hands. Every time. Thank you.",
                "That's what friends are for, Joy.",
                "I'll keep coming. Save me a tiny chair.",
                better = 1,
            ),
        ),
        closingBetter = "A tiny chair, with your name on it. Always.",
        closingOther = "Friends. Yes! The kids will be so happy. And me.",
    ),
)

internal val JOY_SCENES: Map<Int, HeartScene> = joyScenes(hasChild = false)

internal val JOY_SCENES_WITH_CHILD: Map<Int, HeartScene> = joyScenes(hasChild = true)

// Nora: the Village Daily's editor; facts first, hates being lied to; the paper.
internal val NORA_SCENES: Map<Int, HeartScene> = mapOf(
    2 to HeartScene(
        setting = "The Village Daily's office, the press clattering",
        opening = listOf(
            them("You. Did you sell tomatoes yesterday at nine pesos?"),
            you("Yes, at the stall. Why?"),
            them("Somebody told me eight. Thank you. Facts matter."),
        ),
        beats = listOf(
            beat(
                "Most people guess. Then they swear it's true.",
                "I could've guessed too, to be fair.",
                "I'd rather tell you I don't know than guess.",
                better = 1,
            ),
            beat(
                "Good. Then you can check my market column. Every morning.",
                "Every morning? That's a lot.",
                "I'd be glad to. Facts first.",
                better = 1,
            ),
        ),
        closingBetter = "Facts first. Coffee second. You learn fast.",
        closingOther = "It is. That's why I asked someone honest. Think it over.",
    ),
    4 to HeartScene(
        setting = "The press room before dawn, a cup of fruit shake on the desk",
        opening = listOf(
            them("It's not coffee. Joy keeps bringing shakes. I'm adapting."),
            you("Is the paper late?"),
            them("The paper is never late. My reporter is late."),
        ),
        beats = listOf(
            beat(
                "Mika writes twelve pages for every story. I cut ten.",
                "Maybe she should learn to write shorter.",
                "She just cares about getting it all down.",
                better = 1,
            ),
            beat(
                "I was the same at her age. My editor cut me to pieces.",
                "So you're hard on her because you were taught that way.",
                "And now you're the editor.",
                better = 0,
            ),
        ),
        closingBetter = "Hard? I'm fair. ...Fine. I'll leave her three pages.",
        closingOther = "And now I'm the editor. Hm. Maybe I'll cut eight, not ten.",
    ),
    6 to HeartScene(
        setting = "The plaza, Nora handing out the morning paper",
        opening = listOf(
            them("Here. Front page. 'Market prices up after the storm'."),
            you("Prices really went up that much?"),
            them("Every number checked. Twice. That's the job."),
        ),
        beats = listOf(
            beat(
                "A councilor asked me to say they went down. Nicer story.",
                "What did you tell them?",
                "That would be lying.",
                better = 0,
            ),
            beat(
                "I said no. Twenty years, I've never printed a lie.",
                "It must cost you sometimes.",
                "That's why people trust the paper.",
                better = 1,
            ),
        ),
        closingBetter = "Trust. Yes. Took twenty years. A lie would take a day.",
        closingOther = "It does. Friends, now and then. Worth it. Mostly.",
    ),
    8 to HeartScene(
        setting = "The Village Daily's office at night, one lamp on",
        opening = listOf(
            them("I have a story. True, checked, front page. I won't print it."),
            you("Why not?"),
            them("Because it would hurt someone who doesn't deserve it."),
        ),
        beats = listOf(
            beat(
                "I hate secrets. But this one isn't mine to tell.",
                "Then it's the right choice not to print it.",
                "Isn't the truth more important?",
                better = 0,
            ),
            beat(
                "You won't ask me what it is?",
                "No. I trust you with it.",
                "Not if you don't want to tell me.",
                better = 0,
            ),
        ),
        closingBetter = "...Hm. That's what I'd want, too. Thank you.",
        closingOther = "Good. You understand. Fewer people do than you'd think.",
    ),
    10 to HeartScene(
        setting = "The press room at dawn, a fresh paper still warm",
        opening = listOf(
            them("Page four. Read it. Out loud, if you can stand to."),
            you("'People of the village: a newcomer who never lied to us.'"),
            them("A profile. You. Every fact checked. Twice."),
        ),
        beats = listOf(
            beat(
                "I don't write nice stories. They're usually not true.",
                "That's a lot to put in print, Nora.",
                "Then I'm honoured you wrote this one.",
                better = 1,
            ),
            beat(
                "You told me the truth. Even when it cost you. I noticed.",
                "You taught me facts come first.",
                "I'd rather lose a sale than lie to you.",
                better = 0,
            ),
        ),
        closingBetter = "Facts first. Friends second. Close second. Thank you.",
        closingOther = "I know. It's in the article. Paragraph three.",
    ),
)
