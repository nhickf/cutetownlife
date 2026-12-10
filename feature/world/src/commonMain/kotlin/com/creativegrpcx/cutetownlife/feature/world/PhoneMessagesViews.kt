package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.sim.NoticeFrom
import com.creativegrpcx.cutetownlife.core.ui.RECALL_KEEP
import com.creativegrpcx.cutetownlife.core.ui.RECALL_RECALL

/** Test tag of a sender's row in the Messages list. */
internal fun messagesThreadTag(from: NoticeFrom) = "phone:messages:thread:${from.name}"

/** Test tags of the council vote card and its buttons (CTL-940). */
internal const val MESSAGES_VOTE_CARD_TAG = "phone:messages:vote"
internal const val MESSAGES_VOTE_NO_TAG = "phone:messages:vote:no"
internal const val MESSAGES_VOTE_YES_TAG = "phone:messages:vote:yes"

/** Test tags of the recall card and its buttons (CTL-948). */
internal const val MESSAGES_RECALL_CARD_TAG = "phone:messages:recall"
internal const val MESSAGES_RECALL_KEEP_TAG = "phone:messages:recall:keep"
internal const val MESSAGES_RECALL_RECALL_TAG = "phone:messages:recall:recall"

/** Test tag of an opened conversation. */
internal const val MESSAGES_CONVERSATION_TAG = "phone:messages:conversation"

/** The side panel's width for Messages (art px): the threads and the conversation side by side (landscape). */
internal const val MESSAGES_SIDE_WIDTH = 340

/** From this width (art px) the threads and the conversation sit side by side. */
private const val TWO_COLUMNS_FROM = 300

private const val AVATAR_SIZE = 16

/**
 * The phone's Messages app (CTL-858, D-302) in its sheet: a row per sender, or one conversation. Back goes to the list
 * first, then home. [layout] forces one sheet layout, for the headless screenshots.
 */
@Composable
internal fun PhoneMessagesSheetView(
    messages: PhoneMessages,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    AdaptiveSheet(
        title = "Messages",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PHONE_SHEET_TAG),
        layout = layout,
        sideWidth = MESSAGES_SIDE_WIDTH,
        tabs = {
            PixelButton(
                "Back",
                {
                    onAction(
                        if (messages.open != null) WorldAction.CloseMessagesThread else WorldAction.PhoneBackToHome,
                    )
                },
                contentDescription = "Back",
            )
        },
    ) {
        PhoneMessagesView(messages, onAction)
    }
}

/** The app's content, from a pure model: the list, the opened conversation, or both side by side when wide. */
@Composable
internal fun PhoneMessagesView(messages: PhoneMessages, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    if (messages.empty != null) {
        PixelText(messages.empty, color = colors.textSecondary)
        return
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wide = maxWidth >= scale.dp(TWO_COLUMNS_FROM)
        val shown = messages.threads.firstOrNull { it.from == messages.open }
        if (wide) {
            val selected = shown ?: messages.threads.first()
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    messages.threads.forEach { ThreadRow(it, it.from == selected.from, onAction) }
                }
                Column(Modifier.weight(1.3f), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    Conversation(selected, onAction)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                if (shown != null) {
                    Conversation(shown, onAction)
                } else {
                    messages.threads.forEach { ThreadRow(it, false, onAction) }
                }
            }
        }
    }
}

@Composable
private fun ThreadRow(thread: MessageThread, selected: Boolean, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val unread = thread.unread > 0
    val highlighted = unread || selected
    Box(
        Modifier
            .fillMaxWidth()
            .background(if (highlighted) colors.selectedFill else colors.insetFill)
            .border(
                scale.dp(if (highlighted) 2 else 1),
                if (highlighted) colors.selectedBorder else colors.insetBorder,
            )
            .testTag(messagesThreadTag(thread.from))
            .clickable(onClickLabel = thread.title, role = Role.Button) {
                onAction(WorldAction.OpenMessagesThread(thread.from))
            }
            .semantics {
                contentDescription = thread.title + if (unread) ", ${thread.unread} unread" else ""
            }
            .padding(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(thread.initial, thread.from.avatarColor())
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(thread.title, Modifier.weight(1f), color = colors.textPrimary)
                    PixelText(thread.dayLabel, color = colors.textSecondary)
                }
                PixelText(
                    thread.lastLine,
                    color = if (unread) colors.textPrimary else colors.textSecondary,
                    maxLines = 2,
                )
            }
            if (unread) {
                PixelText("${thread.unread}", color = colors.statusWarning)
            }
        }
    }
}

@Composable
private fun Avatar(initial: String, tone: Color) {
    val scale = CuteTown.scale
    Box(Modifier.size(scale.dp(AVATAR_SIZE)).background(tone), contentAlignment = Alignment.Center) {
        PixelText(initial, color = CuteTown.colors.textOnButton)
    }
}

/** A sender's colour from the tokens. */
@Composable
private fun NoticeFrom.avatarColor(): Color = when (this) {
    NoticeFrom.VILLAGE_HALL -> CuteTown.colors.statusInfo
    NoticeFrom.COOPERATIVE -> CuteTown.colors.statusPositive
    NoticeFrom.DAILY -> CuteTown.colors.statusWarning
    NoticeFrom.FAMILY -> CuteTown.colors.statusDanger
}

/** A thread: the title and "Notices from ...", the open vote card pinned, then each day's bubbles on the sender's side (left), newest last. */
@Composable
private fun Conversation(thread: MessageThread, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(MESSAGES_CONVERSATION_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Avatar(thread.initial, thread.from.avatarColor())
            Column {
                PixelText(thread.title)
                PixelText(thread.subtitle, color = colors.textSecondary)
            }
        }
        // CTL-940: an open council vote is pinned on top, where it is seen without scrolling.
        thread.vote?.let { VoteCard(it, onAction) }
        // CTL-948: an open recall is pinned there too, for every human.
        thread.recall?.let { RecallVoteCard(it, onAction) }
        thread.days.forEach { day ->
            PixelText(
                day.label,
                Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)),
                style = CuteTown.type.text.copy(textAlign = TextAlign.Center),
                color = colors.textSecondary,
            )
            day.bubbles.forEach { bubble ->
                Row(Modifier.fillMaxWidth()) {
                    PixelPanel(Modifier.fillMaxWidth(BUBBLE_WIDTH), style = PanelStyle.Inset) {
                        PixelText(bubble.text, color = colors.textPrimary)
                    }
                }
            }
        }
    }
}

/** The council vote card (CTL-940): its lines, then **No** / **Yes**, or "You voted yes." once voted. */
@Composable
private fun VoteCard(vote: CouncilVoteCard, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(Modifier.fillMaxWidth()) {
        PixelPanel(Modifier.fillMaxWidth(BUBBLE_WIDTH).testTag(MESSAGES_VOTE_CARD_TAG), style = PanelStyle.Inset) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                vote.lines.forEachIndexed { i, line ->
                    PixelText(line, color = if (i == 0) colors.statusInfo else colors.textPrimary)
                }
                if (vote.canVote) {
                    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                        PixelButton(
                            VOTE_NO,
                            { onAction(WorldAction.VoteOnProposal(yes = false)) },
                            Modifier.weight(1f).testTag(MESSAGES_VOTE_NO_TAG),
                        )
                        PixelButton(
                            VOTE_YES,
                            { onAction(WorldAction.VoteOnProposal(yes = true)) },
                            Modifier.weight(1f).testTag(MESSAGES_VOTE_YES_TAG),
                        )
                    }
                }
                vote.voted?.let { PixelText(it, color = colors.statusPositive) }
            }
        }
    }
}

/** The recall card (CTL-948): its lines, then **Keep** / **Recall**, or "You voted to keep." once voted. */
@Composable
private fun RecallVoteCard(card: RecallCard, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Row(Modifier.fillMaxWidth()) {
        PixelPanel(Modifier.fillMaxWidth(BUBBLE_WIDTH).testTag(MESSAGES_RECALL_CARD_TAG), style = PanelStyle.Inset) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                card.lines.forEachIndexed { i, line ->
                    PixelText(line, color = if (i == 0) colors.statusWarning else colors.textPrimary)
                }
                if (card.canVote) {
                    Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                        PixelButton(
                            RECALL_KEEP,
                            { onAction(WorldAction.VoteOnRecall(keep = true)) },
                            Modifier.weight(1f).testTag(MESSAGES_RECALL_KEEP_TAG),
                        )
                        PixelButton(
                            RECALL_RECALL,
                            { onAction(WorldAction.VoteOnRecall(keep = false)) },
                            Modifier.weight(1f).testTag(MESSAGES_RECALL_RECALL_TAG),
                        )
                    }
                }
                card.voted?.let { PixelText(it, color = colors.statusPositive) }
            }
        }
    }
}

private const val BUBBLE_WIDTH = 0.9f
