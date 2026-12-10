package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelParagraph
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CharacterFigure
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.FIGURE_CELL
import com.creativegrpcx.cutetownlife.core.render.PreparedLook
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.ui.SceneSpeaker

/**
 * A heart scene (CTL-896, D-1302's small scene) over the world: the world tinted ([SceneTint]), a dark band across
 * the top with the setting line, the villager and the player standing face to face in the middle, and a text box at
 * the bottom with the speaker's portrait and name. A tap (or E, Space, Enter) goes on; at a beat two reply chips (1 / 2
 * on a keyboard). The line on screen and the replies are Compose state ([HeartSceneRun], new each [HeartSceneUi.serial]);
 * after the closing line it sends [WorldAction.FinishHeartScene]. Esc / Back reach the screen's Back (leave asks).
 * [playerLook] is the player's layers ([WorldUiState.look]; empty: the default look).
 */
@Composable
internal fun HeartSceneView(
    scene: HeartSceneUi,
    atlas: Atlas,
    playerLook: List<String>,
    onAction: (WorldAction) -> Unit,
    run: HeartSceneRun = remember(scene.serial) { HeartSceneRun(scene.scene) },
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val villager = remember(atlas, scene.look) {
        atlas.prepare(CharacterLook.named(atlas, scene.look) ?: CharacterLook(listOf("look/${scene.look}")))
    }
    val you = remember(atlas, playerLook) { atlas.prepare(playerCharacterLook(atlas, playerLook)) }
    // CTL-904: a wedding's officiant, Grandma Pilar, stands between them (only when the scene has her lines).
    val hasOfficiant = remember(scene.scene) { scene.scene.hasOfficiant() }
    val pilar = remember(atlas, hasOfficiant) {
        if (hasOfficiant) {
            atlas.prepare(CharacterLook.named(atlas, OFFICIANT_LOOK) ?: CharacterLook(listOf("look/$OFFICIANT_LOOK")))
        } else {
            null
        }
    }
    val focus = remember { FocusRequester() }
    LaunchedEffect(scene.serial) { runCatching { focus.requestFocus() } }
    val finish: (List<Int>?) -> Unit = { replies -> replies?.let { onAction(WorldAction.FinishHeartScene(it)) } }
    val shown = run.shown
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .testTag(HEART_SCENE_TAG)
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown || scene.leaving) return@onKeyEvent false
                when (event.key) {
                    Key.E, Key.Spacebar, Key.Enter, Key.NumPadEnter -> finish(run.advance())
                    Key.One, Key.NumPad1 -> finish(run.reply(0))
                    Key.Two, Key.NumPad2 -> finish(run.reply(1))
                    else -> return@onKeyEvent false
                }
                true
            }
            .pointerInput(scene.serial, scene.leaving) {
                detectTapGestures { if (!scene.leaving) finish(run.advance()) }
            },
    ) {
        val sceneWidth = maxWidth
        // The world's light (D-1302): sunset from 17:00, the Dusk tint after 19:00.
        when (scene.tint) {
            SceneTint.Day -> Unit
            SceneTint.Sunset -> Canvas(Modifier.fillMaxSize()) { drawRect(SUNSET_TINT) }
            SceneTint.Dusk -> Canvas(Modifier.fillMaxSize()) { drawRect(Primitives.AlphaNight35) }
        }
        // The two of them in front of the camera's centre, face to face.
        Row(
            Modifier.align(Alignment.Center),
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
        ) {
            CharacterFigure(
                atlas,
                villager,
                Modifier.size(scale.dp(FIGURE_CELL * FIGURE_ZOOM)).testTag(HEART_SCENE_VILLAGER_TAG),
                facing = CharacterFacing.Right,
            )
            pilar?.let {
                CharacterFigure(
                    atlas,
                    it,
                    Modifier.size(scale.dp(FIGURE_CELL * FIGURE_ZOOM)).testTag(HEART_SCENE_OFFICIANT_TAG),
                    facing = CharacterFacing.Down,
                )
            }
            CharacterFigure(
                atlas,
                you,
                Modifier.size(scale.dp(FIGURE_CELL * FIGURE_ZOOM)),
                facing = CharacterFacing.Left,
            )
        }
        Column(Modifier.fillMaxSize()) {
            // The dark band with the setting.
            Box(
                Modifier.fillMaxWidth().background(Primitives.AlphaInk60).safeDrawingPadding()
                    .padding(scale.dp(Spacing.Space2)),
                contentAlignment = Alignment.Center,
            ) {
                PixelText(
                    scene.scene.setting,
                    Modifier.testTag(HEART_SCENE_SETTING_TAG),
                    color = colors.textOnButton,
                )
            }
            // CTL-904: a wedding's guests stand in rows behind the couple, nearest the place first.
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                if (scene.guests.isNotEmpty()) WeddingGuests(scene.guests, atlas, sceneWidth)
            }
            shown?.let { line ->
                Box(
                    Modifier.fillMaxWidth().safeDrawingPadding().padding(scale.dp(Spacing.Space1)),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    SceneTextBox(line, scene, villager, you, pilar, atlas, onReply = { finish(run.reply(it)) })
                }
            }
        }
        if (scene.leaving) {
            ConfirmDialog(
                title = LEAVE_SCENE_TITLE,
                message = LEAVE_SCENE_BODY,
                confirmLabel = "Leave",
                onConfirm = { onAction(WorldAction.ConfirmLeaveScene(leave = true)) },
                onDismiss = { onAction(WorldAction.ConfirmLeaveScene(leave = false)) },
                dismissLabel = "Stay",
                danger = false,
            )
        }
    }
}

/** The scene's text box: the speaker's portrait and name, the line, and at a beat the two reply chips. */
@Composable
private fun SceneTextBox(
    shown: SceneShown,
    scene: HeartSceneUi,
    villager: PreparedLook,
    you: PreparedLook,
    pilar: PreparedLook?,
    atlas: Atlas,
    onReply: (Int) -> Unit,
) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val officiant = shown.speaker == SceneSpeaker.OFFICIANT && pilar != null
    val villagerSpeaks = shown.speaker == SceneSpeaker.VILLAGER
    PixelPanel(
        Modifier.widthIn(max = scale.dp(TALK_WIDTH)).fillMaxWidth().testTag(HEART_SCENE_BOX_TAG),
        padding = Spacing.Space2,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PixelPanel(style = PanelStyle.Inset, padding = 0) {
                    CharacterPortrait(
                        atlas,
                        if (officiant) {
                            checkNotNull(pilar)
                        } else if (villagerSpeaks) {
                            villager
                        } else {
                            you
                        },
                        Modifier.size(scale.dp(TALK_PORTRAIT)),
                    )
                }
                PixelText(
                    if (officiant) {
                        OFFICIANT_NAME
                    } else if (villagerSpeaks) {
                        scene.name
                    } else {
                        scene.playerName
                    },
                    Modifier.testTag(HEART_SCENE_SPEAKER_TAG),
                    style = CuteTown.type.title,
                )
            }
            PixelParagraph(shown.text, Modifier.testTag(HEART_SCENE_LINE_TAG))
            when (shown) {
                // A reply is up to 70 characters: an inset chip that wraps, not a one-line button.
                is SceneShown.Beat -> shown.replies.forEachIndexed { index, reply ->
                    PixelPanel(
                        Modifier.fillMaxWidth()
                            .clickable(role = Role.Button) { onReply(index) }
                            .testTag("$HEART_SCENE_REPLY_TAG-$index"),
                        style = PanelStyle.Inset,
                        padding = Spacing.Space1,
                    ) {
                        PixelParagraph("${index + 1}. $reply")
                    }
                }

                is SceneShown.Line -> PixelText(
                    if (shown.closing) "Tap to finish" else "Tap to go on",
                    Modifier.align(Alignment.End),
                    color = colors.textSecondary,
                )
            }
        }
    }
}

/**
 * The wedding's guests (CTL-904): each villager's idle figure at the world's size, in rows as wide as [width] allows,
 * in the order of the open tiles they were given (nearest the place first).
 */
@Composable
private fun WeddingGuests(guests: List<WeddingGuestUi>, atlas: Atlas, width: Dp) {
    val scale = CuteTown.scale
    val looks = remember(atlas, guests) {
        guests.map { it.look }.distinct().associateWith {
            atlas.prepare(CharacterLook.named(atlas, it) ?: CharacterLook(listOf("look/$it")))
        }
    }
    val cell = scale.dp(FIGURE_CELL)
    val perRow = (width / cell).toInt().coerceAtLeast(1)
    Column(
        Modifier.padding(top = scale.dp(Spacing.Space1)).testTag(HEART_SCENE_GUESTS_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        guests.chunked(perRow).forEach { row ->
            Row {
                row.forEach { guest ->
                    looks[guest.look]?.let {
                        CharacterFigure(atlas, it, Modifier.size(cell), facing = CharacterFacing.Down)
                    }
                }
            }
        }
    }
}

/** True when any line or beat of the scene is the officiant's (CTL-904). */
internal fun com.creativegrpcx.cutetownlife.core.ui.HeartScene.hasOfficiant(): Boolean =
    opening.any { it.speaker == SceneSpeaker.OFFICIANT } || beats.any { it.speaker == SceneSpeaker.OFFICIANT } ||
        after.any { it.speaker == SceneSpeaker.OFFICIANT }

/** The officiant at a wedding (CTL-903): Grandma Pilar, her look in the atlas and her name in the text box. */
internal const val OFFICIANT_LOOK = "pilar"
internal const val OFFICIANT_NAME = "Grandma Pilar"

/** The player's look as the world draws it (CTL-607): the layers made at creation, else the atlas's "player". */
internal fun playerCharacterLook(atlas: Atlas, look: List<String>): CharacterLook =
    look.takeIf { it.isNotEmpty() }?.let(::CharacterLook) ?: CharacterLook.named(atlas, PLAYER_LOOK)
        ?: DEFAULT_PLAYER_LOOK

/** The scene's nodes (UI tests). */
const val HEART_SCENE_TAG = "heart-scene"
const val HEART_SCENE_SETTING_TAG = "heart-scene-setting"
const val HEART_SCENE_BOX_TAG = "heart-scene-box"
const val HEART_SCENE_SPEAKER_TAG = "heart-scene-speaker"
const val HEART_SCENE_LINE_TAG = "heart-scene-line"
const val HEART_SCENE_REPLY_TAG = "heart-scene-reply"
const val HEART_SCENE_VILLAGER_TAG = "heart-scene-villager"
const val HEART_SCENE_OFFICIANT_TAG = "heart-scene-officiant"
const val HEART_SCENE_GUESTS_TAG = "heart-scene-guests"

/** The two figures are drawn at twice the world's size. */
private const val FIGURE_ZOOM = 2

/** The sunset light (D-1302): peach over the world, as faint as the night tint (a guess to tune on a device). */
private val SUNSET_TINT = Primitives.Peach400.copy(alpha = 0.35f)
