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

/** Test tag of a sender's row in the Messages list. */
internal fun messagesThreadTag(from: NoticeFrom) = "phone:messages:thread:${from.name}"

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
                    Conversation(selected)
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                if (shown != null) {
                    Conversation(shown)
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
                    PixelText(thread.dayLabel, style = CuteTown.type.label, color = colors.textSecondary)
                }
                PixelText(
                    thread.lastLine,
                    color = if (unread) colors.textPrimary else colors.textSecondary,
                    maxLines = 2,
                )
            }
            if (unread) {
                PixelText("${thread.unread}", style = CuteTown.type.label, color = colors.statusWarning)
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
}

/** A thread: the title and "Notices from ...", then each day's bubbles on the sender's side (left), newest last. */
@Composable
private fun Conversation(thread: MessageThread) {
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
                PixelText(thread.subtitle, style = CuteTown.type.label, color = colors.textSecondary)
            }
        }
        thread.days.forEach { day ->
            PixelText(
                day.label,
                Modifier.fillMaxWidth().padding(top = scale.dp(Spacing.Space1)),
                style = CuteTown.type.label.copy(textAlign = TextAlign.Center),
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

private const val BUBBLE_WIDTH = 0.9f
