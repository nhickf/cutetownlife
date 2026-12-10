package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFigure
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.FIGURE_CELL
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.prepare

/**
 * A picture drawn at its natural size (art px) and centred in a [box] x [box] square: a child's figure or the crib.
 * A figure (an atlas look, [isLookPicture]; CTL-977c) is the look's whole idle frame facing down, a [FIGURE_CELL]
 * square (the box grows to it), prepared once. A sprite the atlas lacks draws its placeholder box at 16 x 24.
 */
@Composable
internal fun FigurePicture(atlas: Atlas, name: String, box: Int, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    if (isLookPicture(name)) {
        val look = remember(atlas, name) {
            atlas.prepare(CharacterLook.named(atlas, name) ?: CharacterLook(listOf("look/$name")))
        }
        Box(modifier.size(scale.dp(maxOf(box, FIGURE_CELL))), contentAlignment = Alignment.Center) {
            CharacterFigure(atlas, look, Modifier.size(scale.dp(FIGURE_CELL)))
        }
        return
    }
    val sprite = atlas.sprites[name]
    val width = (sprite?.frameWidth ?: FIGURE_FALLBACK_WIDTH).coerceAtMost(box)
    val height = (sprite?.h ?: FIGURE_FALLBACK_HEIGHT).coerceAtMost(box)
    Box(modifier.size(scale.dp(box)), contentAlignment = Alignment.Center) {
        Sprite(atlas, name, Modifier.size(scale.dp(width), scale.dp(height)))
    }
}

/** The **Family** button above the context button at your bed (CTL-917). */
@Composable
internal fun FamilyButton(onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    PixelButton(
        FAMILY_BUTTON,
        { onAction(WorldAction.OpenFamily) },
        modifier.testTag(FAMILY_BUTTON_TAG),
    )
}

/**
 * The start-family card (CTL-917, D-1304): the title, the lines (days to a baby, days to an adopted child), then
 * **Have a baby** and **Adopt · ₱500**, each Disabled with the engine's reason under it, and **Not now**. While a child
 * is on the way it says so ("Your baby arrives in 5 days.") with **Close** only.
 */
@Composable
internal fun StartFamilyCardPanel(card: StartFamilyUi, onAction: (WorldAction) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(FAMILY_CARD_WIDTH)).fillMaxWidth().testTag(START_FAMILY_TAG),
        padding = Spacing.Space3,
    ) {
        Column(
            Modifier.verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
        ) {
            PixelText(card.title, Modifier.testTag(START_FAMILY_TITLE_TAG), style = CuteTown.type.title)
            card.lines.forEach { PixelParagraph(it, Modifier.testTag(START_FAMILY_LINE_TAG)) }
            if (card.expecting != null) {
                RetireOptions(card, onAction)
                PixelButton(
                    card.close,
                    { onAction(WorldAction.CloseFamily) },
                    Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)).testTag(START_FAMILY_CLOSE_TAG),
                )
            } else {
                if (card.canStart) {
                    Row(
                        Modifier.padding(top = scale.dp(Spacing.Space1)),
                        horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                        ) {
                            PixelButton(
                                card.haveBaby,
                                { onAction(WorldAction.HaveBaby) },
                                Modifier.fillMaxWidth().testTag(START_FAMILY_BABY_TAG),
                                enabled = card.babyBlocked == null,
                            )
                            card.babyBlocked?.let {
                                PixelText(
                                    it,
                                    Modifier.testTag(START_FAMILY_BABY_BLOCKED_TAG),
                                    color = colors.statusWarning,
                                )
                            }
                        }
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                        ) {
                            PixelButton(
                                card.adopt,
                                { onAction(WorldAction.Adopt) },
                                Modifier.fillMaxWidth().testTag(START_FAMILY_ADOPT_TAG),
                                enabled = card.adoptBlocked == null,
                            )
                            card.adoptBlocked?.let {
                                PixelText(
                                    it,
                                    Modifier.testTag(START_FAMILY_ADOPT_BLOCKED_TAG),
                                    color = colors.statusWarning,
                                )
                            }
                        }
                    }
                }
                RetireOptions(card, onAction)
                PixelButton(
                    card.notNow,
                    { onAction(WorldAction.CloseFamily) },
                    Modifier.fillMaxWidth().testTag(START_FAMILY_NOT_NOW_TAG),
                )
            }
        }
    }
}

/**
 * The Family card's retire section (CTL-974): the intro line and a button a young adult at home ([RETIRE_BUTTON] with
 * one, "Retire as Luz" with two or more), each Disabled with the engine's reason under it ("Finish your term first",
 * "A recall is open"). Nothing without a candidate.
 */
@Composable
private fun RetireOptions(card: StartFamilyUi, onAction: (WorldAction) -> Unit) {
    if (card.retire.isEmpty()) return
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        card.retireIntro?.let { PixelParagraph(it, Modifier.testTag(START_FAMILY_RETIRE_INTRO_TAG)) }
        card.retire.forEach { option ->
            PixelButton(
                option.label,
                { onAction(WorldAction.OpenRetire(option.childId)) },
                Modifier.fillMaxWidth().testTag("$START_FAMILY_RETIRE_TAG-${option.childId}"),
                enabled = option.blocked == null,
            )
            option.blocked?.let {
                PixelText(
                    it,
                    Modifier.testTag("$START_FAMILY_RETIRE_BLOCKED_TAG-${option.childId}"),
                    color = colors.statusWarning,
                )
            }
        }
    }
}

/**
 * The arrival card (CTL-917): the headline ("A baby girl! Her name is Luz."), the child's picture, the rename line, the
 * crib line, the name field (the engine's refusal under it), **Rename** and **Welcome, Luz**. Only its buttons
 * answer it.
 */
@Composable
internal fun ArrivalCardPanel(
    card: ArrivalUi,
    atlas: Atlas,
    onAction: (WorldAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(
        modifier.widthIn(max = scale.dp(FAMILY_CARD_WIDTH)).fillMaxWidth().testTag(ARRIVAL_CARD_TAG),
        padding = Spacing.Space3,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                card.picture?.let {
                    PixelPanel(style = PanelStyle.Inset, padding = Spacing.Space1) {
                        FigurePicture(atlas, it, ARRIVAL_PICTURE)
                    }
                }
                PixelText(card.headline, Modifier.weight(1f).testTag(ARRIVAL_HEADLINE_TAG), style = CuteTown.type.title)
            }
            PixelParagraph(card.rename, Modifier.testTag(ARRIVAL_RENAME_LINE_TAG))
            card.crib?.let { PixelParagraph(it, Modifier.testTag(ARRIVAL_CRIB_TAG)) }
            PixelText(CHILD_NAME_LABEL, color = colors.textSecondary)
            PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
                BasicTextField(
                    value = card.name,
                    onValueChange = { onAction(WorldAction.SetChildName(it)) },
                    singleLine = true,
                    textStyle = CuteTown.type.text.copy(color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.textPrimary),
                    modifier = Modifier.fillMaxWidth().testTag(ARRIVAL_NAME_TAG)
                        .semantics { contentDescription = CHILD_NAME_LABEL },
                )
            }
            card.error?.let { PixelText(it, Modifier.testTag(ARRIVAL_ERROR_TAG), color = colors.statusDanger) }
            Row(
                Modifier.padding(top = scale.dp(Spacing.Space1)),
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            ) {
                PixelButton(
                    card.renameButton,
                    { onAction(WorldAction.RenameChild) },
                    Modifier.weight(1f).testTag(ARRIVAL_RENAME_TAG),
                )
                PixelButton(
                    card.welcome,
                    { onAction(WorldAction.WelcomeChild) },
                    Modifier.weight(1f).testTag(ARRIVAL_WELCOME_TAG),
                )
            }
        }
    }
}

/**
 * A child's profile in the People app (CTL-917): the picture, the stage, "Born Dry 3" or "Came home Dry 3", the hearts
 * with their bar, and "Grows up on Rainy 4" (none for a young adult).
 */
@Composable
internal fun ChildProfileView(profile: ChildProfile, atlas: Atlas) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(CHILD_PROFILE_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelPanel(style = PanelStyle.Inset, padding = 0) {
                FigurePicture(atlas, profile.sprite, TALK_PORTRAIT)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PixelText(profile.stage, Modifier.testTag(CHILD_PROFILE_STAGE_TAG), color = colors.textSecondary)
                PixelText(profile.birthday, Modifier.testTag(CHILD_PROFILE_BIRTHDAY_TAG), color = colors.textSecondary)
                Row(
                    Modifier.semantics(mergeDescendants = true) { contentDescription = "Hearts ${profile.hearts}" },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if ("Icon/Heart" in atlas.sprites) {
                        Sprite(atlas, "Icon/Heart", Modifier.size(scale.dp(CHILD_HEART_SIZE)))
                        Spacer(Modifier.size(scale.dp(Spacing.Space1)))
                    }
                    PixelText(profile.hearts, Modifier.testTag(CHILD_PROFILE_HEARTS_TAG), maxLines = 1)
                }
                PixelProgressBar(profile.heartProgress, "Next heart", widthArtPx = CHILD_HEART_BAR_WIDTH)
            }
        }
        profile.growsUp?.let {
            PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
                PixelText(it, Modifier.testTag(CHILD_PROFILE_GROWS_TAG))
            }
        }
        profile.school?.let { SchoolProfileView(it) }
    }
}

private const val FIGURE_FALLBACK_WIDTH = 16
private const val FIGURE_FALLBACK_HEIGHT = 24
private const val FAMILY_CARD_WIDTH = 220
private const val ARRIVAL_PICTURE = 32
private const val CHILD_HEART_SIZE = 10
private const val CHILD_HEART_BAR_WIDTH = 48

/** The family screens' nodes (UI tests, screenshots). */
const val FAMILY_BUTTON_TAG = "family-button"
const val START_FAMILY_TAG = "start-family"
const val START_FAMILY_TITLE_TAG = "start-family-title"
const val START_FAMILY_LINE_TAG = "start-family-line"
const val START_FAMILY_BABY_TAG = "start-family-baby"
const val START_FAMILY_ADOPT_TAG = "start-family-adopt"
const val START_FAMILY_BABY_BLOCKED_TAG = "start-family-baby-blocked"
const val START_FAMILY_ADOPT_BLOCKED_TAG = "start-family-adopt-blocked"
const val START_FAMILY_NOT_NOW_TAG = "start-family-not-now"
const val START_FAMILY_CLOSE_TAG = "start-family-close"

/** CTL-974: the retire buttons are `<prefix>-<child id>`, the reasons under them `<blocked prefix>-<child id>`. */
const val START_FAMILY_RETIRE_TAG = "start-family-retire"
const val START_FAMILY_RETIRE_BLOCKED_TAG = "start-family-retire-blocked"
const val START_FAMILY_RETIRE_INTRO_TAG = "start-family-retire-intro"
const val ARRIVAL_CARD_TAG = "arrival-card"
const val ARRIVAL_HEADLINE_TAG = "arrival-headline"
const val ARRIVAL_RENAME_LINE_TAG = "arrival-rename-line"
const val ARRIVAL_CRIB_TAG = "arrival-crib"
const val ARRIVAL_NAME_TAG = "arrival-name"
const val ARRIVAL_ERROR_TAG = "arrival-error"
const val ARRIVAL_RENAME_TAG = "arrival-rename"
const val ARRIVAL_WELCOME_TAG = "arrival-welcome"
const val TALK_FIGURE_TAG = "talk-figure"
const val CHILD_PROFILE_TAG = "phone:people:child"
const val CHILD_PROFILE_STAGE_TAG = "phone:people:child:stage"
const val CHILD_PROFILE_BIRTHDAY_TAG = "phone:people:child:birthday"
const val CHILD_PROFILE_HEARTS_TAG = "phone:people:child:hearts"
const val CHILD_PROFILE_GROWS_TAG = "phone:people:child:grows"
const val PEOPLE_FAMILY_CHILD_TAG = "phone:people:family:child"
