package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CreatorFamily
import com.creativegrpcx.cutetownlife.core.render.LookOption
import com.creativegrpcx.cutetownlife.core.render.LookRow
import com.creativegrpcx.cutetownlife.core.render.creatorRows
import com.creativegrpcx.cutetownlife.core.sim.FamilyStage
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.ui.NEW_GENERATION_OK
import com.creativegrpcx.cutetownlife.core.ui.NEW_LOOK_DONE
import com.creativegrpcx.cutetownlife.core.ui.NEW_LOOK_LINE
import com.creativegrpcx.cutetownlife.core.ui.PARENTS_RETIRED
import com.creativegrpcx.cutetownlife.core.ui.newGenerationHeadline
import com.creativegrpcx.cutetownlife.core.ui.newLookTitle
import com.creativegrpcx.cutetownlife.core.ui.retireCard

/*
 * The next generation on screen (CTL-974, D-1304): the Family card's Retire (Family.kt), the retire card, the look sheet
 * for the new generation and the new generation card. The rules are core:sim's (Family.kt there, CTL-973), the words
 * core:ui's (FamilyTexts.kt), the look logic core:render's (CreatorLooks.kt, shared with character creation).
 */

/**
 * What the retire flow remembers (not saved): the child whose [childId] retire card is open, the [look] being chosen
 * after the retirement, and whether the new generation card is up ([newGeneration]).
 */
data class RetireView(val childId: String? = null, val look: LookEdit? = null, val newGeneration: Boolean = false)

/** The look sheet's choices (CTL-974): one [LookOption] a creator option group. */
data class LookEdit(val choices: List<LookOption>)

/**
 * The retire card (CTL-974): "Retire and play as Luz?" over the child's [picture], what [passes] on and what [changes]
 * (core:ui's [retireCard]), then [notNow] / [retire].
 */
data class RetireCardUi(
    val childId: String,
    val name: String,
    val picture: String?,
    val title: String,
    val passesTitle: String,
    val passes: List<String>,
    val changesTitle: String,
    val changes: List<String>,
    val notNow: String,
    val retire: String,
)

/**
 * The look sheet for the new generation (CTL-974): the [title] ("How does Luz look?"), the [line], a [LookRow] an option
 * group, the [look] (layer ids) for the live preview and [done].
 */
data class LookSheetUi(
    val title: String,
    val line: String,
    val rows: List<LookRow>,
    val look: List<String>,
    val done: String = NEW_LOOK_DONE,
)

/** The new generation card (CTL-974): "Generation 2 · Luz", the parents' line, the player's [look] layers and [ok]. */
data class NewGenerationUi(
    val headline: String,
    val line: String,
    val look: List<String>,
    val ok: String = NEW_GENERATION_OK,
)

/** The retire card for [childId] of [player], or null when they are no child of theirs. */
internal fun GameState.retireCardUi(player: Player, childId: String): RetireCardUi? {
    val child = player.family.children.firstOrNull { it.id == childId } ?: return null
    val card = retireCard(child, tunables.family)
    return RetireCardUi(
        childId = child.id,
        name = child.name,
        picture = child.figure(FamilyStage.YOUNG_ADULT),
        title = card.title,
        passesTitle = card.passesTitle,
        passes = card.passes,
        changesTitle = card.changesTitle,
        changes = card.changes,
        notNow = card.notNow,
        retire = card.retire,
    )
}

/** The look sheet for [player] (already the new generation) choosing [edit] from [creator]. */
internal fun lookSheetUi(player: Player, creator: List<CreatorFamily>, edit: LookEdit): LookSheetUi = LookSheetUi(
    title = newLookTitle(player.name),
    line = NEW_LOOK_LINE,
    rows = creatorRows(creator, edit.choices),
    look = CharacterLook.of(creator, edit.choices).layers,
)

/** The new generation card for [player] with their saved [look]. */
internal fun newGenerationUi(player: Player, look: List<String>): NewGenerationUi = NewGenerationUi(
    headline = newGenerationHeadline(player.generation, player.name),
    line = PARENTS_RETIRED,
    look = look,
)

/** The atlas's creator and named looks, read once ([WorldViewModel]); empty without an atlas. */
internal data class CreatorData(val creator: List<CreatorFamily>, val looks: Map<String, List<String>>)
