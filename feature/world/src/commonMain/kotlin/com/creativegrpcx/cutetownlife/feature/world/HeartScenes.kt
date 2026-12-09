package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.creativegrpcx.cutetownlife.core.model.Clock
import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.DatePlace
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HearingResult
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.sim.RingTier
import com.creativegrpcx.cutetownlife.core.sim.WeddingPlace
import com.creativegrpcx.cutetownlife.core.sim.friendshipWith
import com.creativegrpcx.cutetownlife.core.sim.heartEventDue
import com.creativegrpcx.cutetownlife.core.ui.HeartScene
import com.creativegrpcx.cutetownlife.core.ui.SceneSpeaker
import com.creativegrpcx.cutetownlife.core.ui.heartScene

/**
 * The talk box's heart event offer (CTL-896, D-1302): the heart [line] ("Teddy looks like he wants to talk.") and
 * **Spend time · 30 min** ([button]), Disabled with [blocked] ("Too late") when the scene would end past 02:00.
 */
data class HeartOfferUi(val line: String, val button: String, val blocked: String?)

/** The world's tint behind a heart scene (D-1302): none by day, sunset from 17:00, the Dusk tint after 19:00. */
enum class SceneTint { Day, Sunset, Dusk }

/**
 * A heart scene playing (CTL-896, D-1302): [villagerId]'s ([name], their named [look]) event at [threshold] hearts
 * with the player ([playerName]), the [scene]'s words (core:ui, CTL-895) over the world in [tint]. Which line shows
 * and the replies picked so far are Compose state ([HeartSceneRun]); after the closing line the screen sends
 * [WorldAction.FinishHeartScene]. [leaving] while "Leave the scene?" asks (Back / Esc); [serial] restarts the run.
 */
data class HeartSceneUi(
    val villagerId: String,
    val name: String,
    val look: String,
    val playerName: String,
    val threshold: Int,
    val scene: HeartScene,
    val tint: SceneTint,
    val serial: Int,
    val leaving: Boolean = false,
    /** CTL-900: a date at this place instead of a heart event ([threshold] 0); null for a heart event. */
    val date: DatePlace? = null,
    /** CTL-900: the minutes to wait for the meeting time before the date is sent (0: none). */
    val waitMinutes: Int = 0,
    /**
     * CTL-904: the ring of a proposal scene (the gift was sent before it starts, so finishing it sends nothing to the
     * engine and only toasts "You and Ivy are engaged"); null for a heart event or a date.
     */
    val proposal: RingTier? = null,
    /**
     * CTL-904: the wedding's place for a wedding scene (finishing it sends HoldWedding); null otherwise.
     */
    val wedding: WeddingPlace? = null,
    /** CTL-904: the wedding's [guests] (looks and the open tiles they stand on); empty for any other scene. */
    val guests: List<WeddingGuestUi> = emptyList(),
    /** CTL-937: the oath after an election win (Rosa's scene; nothing is sent, finishing toasts); null otherwise. */
    val oath: OathUi? = null,
    /** CTL-961: the scandal's hearing for a player official (nothing is sent, finishing toasts the outcome). */
    val hearing: HearingResult? = null,
)

/** What the scene's text box shows at one step: a line, or a beat's line with its two reply chips. */
sealed interface SceneShown {
    /** Who speaks: the villager or the player. */
    val speaker: SceneSpeaker
    val text: String

    /** A line said; a tap advances. */
    data class Line(override val speaker: SceneSpeaker, override val text: String, val closing: Boolean = false) :
        SceneShown

    /** The line at beat [beat], said by [speaker] (the villager, or the officiant at a wedding); the player picks one of [replies]. */
    data class Beat(
        override val text: String,
        val beat: Int,
        val replies: List<String>,
        override val speaker: SceneSpeaker = SceneSpeaker.VILLAGER,
    ) : SceneShown
}

/**
 * What [HeartScene] shows at step [index] with [replies] picked so far: the opening lines, then a step a beat, then
 * the closing line (answering the last reply), then the [HeartScene.after] lines one a step (CTL-904: a proposal's and
 * a wedding's last words). Null past the last line.
 */
internal fun HeartScene.shownAt(index: Int, replies: List<Int>): SceneShown? {
    val beatsFrom = opening.size
    val closingAt = beatsFrom + beats.size
    return when {
        index < 0 -> null

        index < beatsFrom -> opening[index].let { SceneShown.Line(it.speaker, it.text) }

        index < closingAt -> (index - beatsFrom).let {
            SceneShown.Beat(beats[it].line, it, beats[it].replies, beats[it].speaker)
        }

        index == closingAt -> SceneShown.Line(SceneSpeaker.VILLAGER, closing(replies), closing = after.isEmpty())

        index - closingAt - 1 in after.indices -> (index - closingAt - 1).let {
            SceneShown.Line(after[it].speaker, after[it].text, closing = it == after.lastIndex)
        }

        else -> null
    }
}

/**
 * The scene's progress in Compose state (CTL-896): the step [index] and the [replies] picked. [advance] (a tap, E,
 * Space or Enter) moves past a line, never past an unanswered beat; [reply] answers the beat on screen. Each returns
 * the replies once the closing line is passed (the scene is over: send them), else null.
 */
class HeartSceneRun(private val scene: HeartScene) {
    var index by mutableStateOf(0)
        private set
    var replies by mutableStateOf(emptyList<Int>())
        private set
    private var finished = false

    /** What shows now. */
    val shown: SceneShown? get() = scene.shownAt(index, replies)

    /** A tap: past a line; nothing at a beat. */
    fun advance(): List<Int>? {
        if (finished || shown !is SceneShown.Line) return null
        index++
        return finishedOrNull()
    }

    /** Reply [choice] (0 or 1) to the beat on screen. */
    fun reply(choice: Int): List<Int>? {
        val beat = shown as? SceneShown.Beat
        if (finished || beat == null || choice !in beat.replies.indices) return null
        replies = replies + choice
        index++
        return finishedOrNull()
    }

    private fun finishedOrNull(): List<Int>? {
        if (shown != null) return null
        finished = true
        return replies
    }
}

/** The heart line in the talk box ("Teddy looks like he wants to talk."). */
internal fun heartLine(villagerId: String, name: String): String {
    val pronoun = Roster.byId(villagerId)?.pronoun?.subject ?: "they"
    return "$name looks like $pronoun ${if (pronoun == "they") "want" else "wants"} to talk."
}

/** The offer's button. */
internal const val SPEND_TIME = "Spend time · 30 min"

/** The toast after a scene (D-1302). */
internal fun spentTimeToast(name: String): String = "Spent time with $name"

/** The scene's leave question (Back / Esc). */
internal const val LEAVE_SCENE_TITLE = "Leave the scene?"
internal const val LEAVE_SCENE_BODY = "You can see it another day."

/**
 * The heart event offer for [player] talking to [villagerId]: only while an event is due (CTL-894's heartEventDue),
 * none played today, and its words exist (CTL-895); Disabled "Too late" when its minutes would end past 02:00.
 */
internal fun GameState.heartOffer(player: Player, villagerId: String): HeartOfferUi? {
    val event = tunables.heartEventDue(player, villagerId) ?: return null
    if (player.heartEventOn == date.day) return null
    heartScene(villagerId, event.hearts, player.family.children.isNotEmpty()) ?: return null
    val name = Roster.byId(villagerId)?.name ?: return null
    val endsAt = player.clock.minutes + tunables.relationships.heartEventMinutes
    return HeartOfferUi(
        line = heartLine(villagerId, name),
        button = SPEND_TIME,
        blocked = "Too late".takeIf { endsAt > Clock.DAY_LENGTH },
    )
}

/** The tint at [clock] (D-1302): sunset from 17:00, the Dusk tint after 19:00 (and after midnight). */
internal fun sceneTint(clock: Clock): SceneTint = when {
    clock.isAfterMidnight || clock.hour >= DUSK_HOUR -> SceneTint.Dusk
    clock.hour >= SUNSET_HOUR -> SceneTint.Sunset
    else -> SceneTint.Day
}

private const val SUNSET_HOUR = 17
private const val DUSK_HOUR = 19

/** The scene for [player]'s due event with [villagerId], or null when none can be played now. */
internal fun GameState.heartSceneUi(player: Player, villagerId: String, serial: Int): HeartSceneUi? {
    heartOffer(player, villagerId)?.takeIf { it.blocked == null } ?: return null
    val event = tunables.heartEventDue(player, villagerId) ?: return null
    val scene = heartScene(villagerId, event.hearts, player.family.children.isNotEmpty()) ?: return null
    val villager = Roster.byId(villagerId) ?: return null
    return HeartSceneUi(
        villagerId = villagerId,
        name = villager.name,
        look = villager.id,
        playerName = player.name,
        threshold = event.hearts,
        scene = scene,
        tint = sceneTint(player.clock),
        serial = serial,
    )
}

/** A profile's heart event statuses (D-704, CTL-896). */
internal const val HEART_EVENT_SEEN = "Seen"
internal const val HEART_EVENT_NEXT = "Next"

/**
 * The profile's heart event rows for [player] and [villagerId]: "Seen" for each threshold seen, "Next" for the lowest
 * not seen, then locked "At 6 hearts".
 */
internal fun GameState.heartEventRows(player: Player, villagerId: String): List<HeartEventRow> {
    val seen = player.friendshipWith(villagerId).heartEventsSeen
    val thresholds = tunables.relationships.heartEventHearts.sorted()
    val next = thresholds.firstOrNull { it !in seen }
    return thresholds.map {
        val status = when {
            it in seen -> HEART_EVENT_SEEN
            it == next -> HEART_EVENT_NEXT
            else -> "At $it hearts"
        }
        HeartEventRow(it, "$it hearts", status)
    }
}
