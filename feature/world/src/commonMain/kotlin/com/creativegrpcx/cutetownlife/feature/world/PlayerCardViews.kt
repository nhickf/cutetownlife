package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterFigure
import com.creativegrpcx.cutetownlife.core.render.prepare

/** The card's and Players' nodes (UI tests). */
const val PLAYER_CARD_TAG = "player-card"
const val PLAYER_CARD_WAVE_TAG = "player-card:wave"
const val PLAYER_CARD_MUTE_TAG = "player-card:mute"
const val PLAYER_CARD_KICK_TAG = "player-card:kick"
const val PLAYER_CARD_BAN_TAG = "player-card:ban"
const val PLAYER_CARD_CONFIRM_TAG = "player-card:confirm"
const val PLAYERS_TAG = "pause:players"
const val PLAYERS_ROW_TAG = "pause:players:row"
const val PAUSE_PLAYERS_TAG = "pause:players-button"

/** The card's and the list's width, art px. */
private const val CARD_WIDTH = 230

/** The picture's square, art px. */
private const val CARD_FIGURE = 32

/**
 * A player's card over a scrim (CTL-992, D-1004): the picture, name, role and skill, since when, plaques, their board
 * orders (the board's cards), then Wave / Mute and the host's Kick / Ban; the host's question replaces the buttons.
 */
@Composable
internal fun PlayerCardOverlay(card: PlayerCardUi, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(CuteTown.colors.overlayScrim)
            .pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            PlayerCardPanel(card, atlas, onAction)
        }
    }
}

@Composable
internal fun PlayerCardPanel(card: PlayerCardUi, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(Modifier.widthIn(max = scale.dp(CARD_WIDTH)).testTag(PLAYER_CARD_TAG), padding = Spacing.Space3) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val look = remember(atlas, card.look) { atlas.prepare(playerCharacterLook(atlas, card.look)) }
                Box(
                    Modifier
                        .size(scale.dp(CARD_FIGURE))
                        .background(colors.insetFill)
                        .border(scale.dp(1), colors.insetBorder),
                    contentAlignment = Alignment.Center,
                ) {
                    CharacterFigure(atlas, look, Modifier.size(scale.dp(CARD_FIGURE)))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(scale.dp(1))) {
                    PixelText(card.name, style = CuteTown.type.title)
                    PixelText(listOfNotNull(card.role, card.skill).joinToString(" · "))
                    PixelText(card.since, color = colors.textSecondary)
                }
            }
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            ) {
                PixelText("Hall of Fame", color = colors.textSecondary)
                card.plaques.forEach { PixelText("· $it") }
                card.noPlaques?.let { PixelText(it, color = colors.textSecondary) }
                if (!card.you) {
                    PixelText("Board orders", color = colors.textSecondary)
                    card.orders.forEach { order ->
                        OrderCardView(
                            order,
                            onAmount = { onAction(WorldAction.SetCardOrderAmount(order.orderId, it)) },
                            onFill = { onAction(WorldAction.FillCardOrder(order.orderId)) },
                        )
                    }
                    card.noOrders?.let { PixelText(it, color = colors.textSecondary) }
                }
            }
            val confirm = card.confirm
            if (confirm != null) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(colors.insetFill)
                        .border(scale.dp(1), colors.statusDanger)
                        .padding(scale.dp(Spacing.Space1))
                        .testTag(PLAYER_CARD_CONFIRM_TAG),
                    verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                ) {
                    PixelText(confirm.title, style = CuteTown.type.title)
                    PixelText(confirm.message)
                    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                        PixelButton("Keep", { onAction(WorldAction.AnswerHostMove(false)) }, Modifier.weight(1f))
                        PixelButton(
                            confirm.confirm,
                            { onAction(WorldAction.AnswerHostMove(true)) },
                            Modifier.weight(1f),
                            labelColor = colors.statusDanger,
                        )
                    }
                }
                return@Column
            }
            if (card.canWave || card.canMute) {
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    if (card.canWave) {
                        PixelButton(
                            "Wave",
                            { onAction(WorldAction.WaveAtPlayer) },
                            Modifier.weight(1f).testTag(PLAYER_CARD_WAVE_TAG),
                        )
                    }
                    if (card.canMute) {
                        PixelButton(
                            if (card.muted) "Unmute" else "Mute",
                            { onAction(WorldAction.ToggleMutePlayer) },
                            Modifier.weight(1f).testTag(PLAYER_CARD_MUTE_TAG),
                        )
                    }
                }
            }
            if (card.hostTools) {
                Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                    PixelButton(
                        "Kick",
                        { onAction(WorldAction.AskHostMove(HostMove.KICK)) },
                        Modifier.weight(1f).testTag(PLAYER_CARD_KICK_TAG),
                    )
                    PixelButton(
                        "Ban",
                        { onAction(WorldAction.AskHostMove(HostMove.BAN)) },
                        Modifier.weight(1f).testTag(PLAYER_CARD_BAN_TAG),
                        labelColor = colors.statusDanger,
                    )
                }
            }
            PixelButton("Close", { onAction(WorldAction.ClosePlayerCard) }, Modifier.fillMaxWidth())
        }
    }
}

/**
 * Players in the pause menu (CTL-992, D-1004): everyone with role and what they are doing, then the AI neighbours; a
 * row opens the card; the host's **Host screen**; Back.
 */
@Composable
internal fun PlayersPanel(players: PlayersUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    PixelPanel(Modifier.widthIn(max = scale.dp(CARD_WIDTH)).testTag(PLAYERS_TAG), padding = Spacing.Space3) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelText(PLAYERS_TITLE, style = CuteTown.type.title)
            Column(
                Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            ) {
                players.rows.forEach { PlayerRow(it, onAction) }
                if (players.neighbours.isNotEmpty()) {
                    PixelText(AI_NEIGHBOURS_TITLE, color = colors.textSecondary)
                    players.neighbours.forEach { PlayerRow(it, onAction) }
                }
            }
            if (players.hostScreen) {
                PixelButton(HOST_SCREEN, { onAction(WorldAction.OpenHostScreen) }, Modifier.fillMaxWidth())
            }
            PixelButton("Back", { onAction(WorldAction.Back) }, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PlayerRow(row: PlayerRowUi, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (row.you) colors.selectedFill else colors.insetFill)
            .border(scale.dp(1), if (row.you) colors.selectedBorder else colors.insetBorder)
            .clickable(role = Role.Button, onClickLabel = "Open ${row.name}'s card") {
                onAction(WorldAction.OpenPlayerCard(row.playerId))
            }
            .padding(scale.dp(Spacing.Space1))
            .testTag(PLAYERS_ROW_TAG),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            PixelText(if (row.you) "${row.name} (you)" else row.name)
            PixelText(
                if (row.muted) "${row.role} · muted" else row.role,
                color = colors.textSecondary,
            )
        }
        PixelText(row.activity)
    }
}
