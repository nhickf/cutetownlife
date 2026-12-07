package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.CharacterPose
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PreparedLook
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.characterSprites
import com.creativegrpcx.cutetownlife.core.render.prepare
import kotlin.math.roundToInt

/**
 * The talk box of an AI neighbour (CTL-877): the talk box's layout without hearts or Gift (they are players, not
 * villagers): a portrait in their look, their name and role, today's line, and **Their orders** / **Their offer**
 * (when they have an open order or offer) beside **Bye**.
 */
@Composable
internal fun NeighbourTalkBox(
    talk: NeighbourTalkUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val look = remember(atlas, talk.playerId) { atlas.prepare(neighbourLook(atlas, talk.playerId, talk.index)) }
    PixelPanel(
        modifier.widthIn(max = scale.dp(TALK_WIDTH)).fillMaxWidth().testTag(NEIGHBOUR_TALK_TAG),
        padding = Spacing.Space2,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = 0) {
                    CharacterPortrait(atlas, look, Modifier.size(scale.dp(TALK_PORTRAIT)))
                }
                Column(Modifier.weight(1f)) {
                    PixelText(talk.name, style = CuteTown.type.title)
                    PixelText(talk.role, style = CuteTown.type.label, color = colors.textSecondary)
                }
            }
            PixelText(talk.line, modifier = Modifier.testTag(NEIGHBOUR_LINE_TAG))
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                talk.button?.let { button ->
                    val action = if (button == NeighbourButton.Orders) {
                        WorldAction.OpenNeighbourOrders
                    } else {
                        WorldAction.ShowNeighbourOffer
                    }
                    PixelButton(button.label, { onAction(action) }, Modifier.weight(1f).testTag(NEIGHBOUR_BUTTON_TAG))
                }
                PixelButton("Bye", { onAction(WorldAction.CloseSheet) }, Modifier.weight(1f))
            }
        }
    }
}

const val NEIGHBOUR_TALK_TAG = "neighbour-talk"
const val NEIGHBOUR_LINE_TAG = "neighbour-line"
const val NEIGHBOUR_BUTTON_TAG = "neighbour-button"

/** The farthest a neighbour slides in one clock change (a minute's walk, [TILES_PER_WALK_MINUTE] tiles); more is placed. */
private const val NEIGHBOUR_SLIDE_MAX_PX = TILES_PER_WALK_MINUTE * 16f

/** How long a neighbour takes to slide to its new spot when the game's clock moves, in ms. */
private const val NEIGHBOUR_TWEEN_MS = 450

/**
 * The neighbours' tweening, in Compose state (never a StateFlow per frame): each drawn neighbour's [pos] (feet, map px)
 * slides from where it was drawn to the state's spot for the new clock. A neighbour new to the map is placed, not slid.
 */
internal class NeighbourMotion {
    val pos = mutableStateMapOf<String, Offset>()
    private var from = emptyMap<String, Offset>()
    private var to = emptyMap<String, Offset>()

    fun retarget(neighbours: List<NeighbourUi>) = retarget(
        neighbours.mapNotNull { n -> n.at?.let { n.playerId to Offset(it.x.toFloat(), it.y.toFloat()) } }.toMap(),
    )

    /** Slide to [next] (an id's feet, map px): the neighbours' by player id, the villagers' by villager id (CTL-878). */
    fun retarget(next: Map<String, Offset>) {
        pos.keys.retainAll(next.keys)
        // A long jump (the clock moved many minutes at once) is placed, not slid: a straight slide would cross houses.
        for ((id, target) in next) {
            val now = pos[id]
            if (now == null || (target - now).getDistance() > NEIGHBOUR_SLIDE_MAX_PX) pos[id] = target
        }
        from = next.mapValues { (id, target) -> pos[id] ?: target }
        to = next
    }

    val moving: Boolean get() = to.any { (id, target) -> pos[id] != target }

    fun isMoving(id: String): Boolean = to[id]?.let { pos[id] != it } ?: false

    /** The way [id] heads, from where this slide began to where it ends. */
    fun heading(id: String): CharacterFacing? {
        val start = from[id] ?: return null
        val end = to[id] ?: return null
        return if (start == end) null else facingOf(end - start)
    }

    fun tick(elapsedMs: Long) {
        val f = (elapsedMs / NEIGHBOUR_TWEEN_MS.toFloat()).coerceIn(0f, 1f)
        for ((id, target) in to) {
            val start = from[id] ?: target
            pos[id] =
                if (f >= 1f) target else Offset(start.x + (target.x - start.x) * f, start.y + (target.y - start.y) * f)
        }
    }
}

/**
 * The neighbours drawn on [map] as actors (they join the depth sort, as clerks do; walk frames while sliding, the
 * idle frame standing). Each look is prepared once (recoloured creator layers, CTL-610), not per frame.
 */
@Composable
internal fun neighbourActors(map: TiledMap, neighbours: List<NeighbourUi>, atlas: Atlas): List<MapSprite> {
    val motion = remember(map) { NeighbourMotion() }
    LaunchedEffect(neighbours, map) {
        motion.retarget(neighbours)
        if (!motion.moving) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (motion.moving) withFrameMillis { now -> motion.tick(now - start) }
    }
    val looks = remember(atlas, neighbours.map { it.playerId }) {
        neighbours.associate { it.playerId to atlas.prepare(neighbourLook(atlas, it.playerId, it.index)) }
    }
    return neighbours.flatMap { n ->
        val look = looks[n.playerId] ?: return@flatMap emptyList()
        val at = n.at ?: return@flatMap emptyList()
        val shown = motion.pos[n.playerId]
        val feet = if (shown == null) at else PixelPoint(shown.x.roundToInt(), shown.y.roundToInt())
        val moving = motion.isMoving(n.playerId)
        characterSprites(
            -NEIGHBOUR_SPRITE_BASE - n.index,
            n.name,
            look,
            if (moving) CharacterPose.Walk else CharacterPose.Idle,
            if (moving) motion.heading(n.playerId) ?: n.facing else n.facing,
            feet,
        )
    }
}

/** Neighbour sprites take ids from here down, clear of the player's (-1) and the clerks' (-2 and down). */
private const val NEIGHBOUR_SPRITE_BASE = 1000

/**
 * The villagers standing on [map] outside a counter (CTL-878) as actors: they slide between the spots their schedule
 * gives at each clock change as the neighbours do (walk frames while sliding or while [ClerkUi.walking], facing the way
 * they go). [looks] are the prepared looks by named look; sprite ids start at [firstId] and go down. The villagers in
 * [marks] carry the request mark over their head (CTL-866), its sprite ids from [markFirstId] down.
 */
@Composable
internal fun villagerActors(
    map: TiledMap,
    villagers: List<ClerkUi>,
    looks: Map<String, PreparedLook>,
    firstId: Int,
    marks: Set<String> = emptySet(),
    markFirstId: Int = 0,
): List<MapSprite> {
    val motion = remember(map) { NeighbourMotion() }
    LaunchedEffect(villagers, map) {
        motion.retarget(villagers.associate { it.villagerId to Offset(it.at.x.toFloat(), it.at.y.toFloat()) })
        if (!motion.moving) return@LaunchedEffect
        val start = withFrameMillis { it }
        while (motion.moving) withFrameMillis { now -> motion.tick(now - start) }
    }
    return villagers.flatMapIndexed { index, v ->
        val look = looks[v.look] ?: return@flatMapIndexed emptyList()
        val shown = motion.pos[v.villagerId]
        val feet = if (shown == null) v.at else PixelPoint(shown.x.roundToInt(), shown.y.roundToInt())
        val sliding = motion.isMoving(v.villagerId)
        characterSprites(
            firstId - index,
            v.name,
            look,
            if (sliding || v.walking) CharacterPose.Walk else CharacterPose.Idle,
            if (sliding) motion.heading(v.villagerId) ?: v.facing else v.facing,
            feet,
        ) + listOfNotNull(requestMarkSprite(v.villagerId in marks, feet, markFirstId - index))
    }
}
