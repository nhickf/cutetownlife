package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PanelStyle
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelProgressBar
import com.creativegrpcx.cutetownlife.core.designsystem.PixelTabs
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.SheetLayout
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPortrait
import com.creativegrpcx.cutetownlife.core.render.Sprite
import com.creativegrpcx.cutetownlife.core.render.prepare

/** Test tag of a villager's row in the People app. */
internal fun personRowTag(villagerId: String) = "phone:people:row:$villagerId"

/** Test tag of an opened profile. */
internal const val PERSON_PROFILE_TAG = "phone:people:profile"

/** Test tag of the partner's "Dating you" lines (CTL-900). */
internal const val PERSON_DATING_TAG = "phone:people:dating"
internal const val PERSON_CAUGHT_TAG = "phone:people:caught"

/** Test tag of the profile's Break up button (CTL-904). */
internal const val PERSON_BREAK_UP_TAG = "phone:people:break-up"
internal const val PERSON_SEPARATE_TAG = "phone:people:separate"

/**
 * The phone's People app (CTL-864, D-704) in its sheet: tabs All · Shops · AI and a row per met villager, or a
 * villager's profile (no tabs then). Back goes to the list first, then home. [layout] forces one sheet layout, for the
 * headless screenshots.
 */
@Composable
internal fun PhonePeopleSheetView(
    people: PhonePeople,
    atlas: Atlas = Atlas.Placeholder,
    layout: SheetLayout? = null,
    onAction: (WorldAction) -> Unit,
) {
    val scale = CuteTown.scale
    AdaptiveSheet(
        title = people.open?.row?.name ?: people.child?.name ?: "People",
        onDismiss = { onAction(WorldAction.CloseSheet) },
        modifier = Modifier.testTag(PHONE_SHEET_TAG),
        layout = layout,
        tabs = {
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton(
                    "Back",
                    {
                        onAction(if (people.isOpen) WorldAction.OpenPerson(null) else WorldAction.PhoneBackToHome)
                    },
                    contentDescription = "Back",
                )
                if (!people.isOpen) {
                    PixelTabs(
                        PeopleTab.entries.map { it.label },
                        people.tab.ordinal,
                        { onAction(WorldAction.SelectPeopleTab(PeopleTab.entries[it])) },
                    )
                }
            }
        },
    ) {
        PhonePeopleView(people, atlas, onAction)
    }
}

/** The app's content, from a pure model: the opened profile, or the tab's list. */
@Composable
internal fun PhonePeopleView(people: PhonePeople, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val open = people.open
    if (people.child != null) {
        ChildProfileView(people.child, atlas)
    } else if (open != null) {
        ProfileView(open, atlas, onAction)
    } else {
        // CTL-968: your own line ("You · Village Watch") while you hold a post.
        people.you?.let { PixelText(it, Modifier.testTag(PEOPLE_YOU_TAG), color = CuteTown.colors.textSecondary) }
        FamilyGroup(people.family, atlas, onAction)
        people.empty?.let { PixelText(it, color = CuteTown.colors.textSecondary) }
        people.rows.forEach { row -> PersonRowView(row, atlas) { onAction(WorldAction.OpenPerson(row.villagerId)) } }
    }
}

/**
 * The Family group (CTL-908): the heading and a row each for the spouse (a tap opens their profile) and the pet (its
 * picture, name, kind and how long since it was cared for).
 */
@Composable
private fun FamilyGroup(family: List<FamilyRowUi>, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    if (family.isEmpty()) return
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    Column(
        Modifier.fillMaxWidth().testTag(PEOPLE_FAMILY_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        PixelText("Family", color = colors.textSecondary)
        family.forEach { row ->
            val spouse = row.villagerId
            val child = row.childId
            PixelPanel(
                Modifier
                    .fillMaxWidth()
                    .testTag(
                        when (row.kind) {
                            FamilyKind.Spouse -> PEOPLE_FAMILY_SPOUSE_TAG
                            FamilyKind.Child -> PEOPLE_FAMILY_CHILD_TAG
                            FamilyKind.Pet -> PEOPLE_FAMILY_PET_TAG
                            FamilyKind.Elders -> PEOPLE_FAMILY_ELDERS_TAG
                        },
                    )
                    .then(
                        // The spouse's and a child's rows open a profile (CTL-917); the pet's has none.
                        if (spouse != null || child != null) {
                            Modifier.clickable(
                                onClickLabel = row.title,
                                role = Role.Button,
                                onClick = { onAction(WorldAction.OpenPerson(spouse ?: child)) },
                            )
                        } else {
                            Modifier
                        },
                    )
                    .semantics { contentDescription = "${row.title}, ${row.line}" },
                style = PanelStyle.Inset,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (spouse != null) {
                        CharacterPortrait(
                            atlas,
                            rememberPortrait(atlas, spouse),
                            Modifier.size(scale.dp(PEOPLE_PORTRAIT)),
                        )
                    } else if (row.sprite != null && (row.sprite in atlas.sprites || row.sprite in atlas.looks)) {
                        // CTL-977c: a child's picture is an atlas look; the crib and the pet are sprites.
                        FigurePicture(atlas, row.sprite, if (child != null) PEOPLE_CHILD_SIZE else PEOPLE_PET_SIZE)
                    }
                    Column(Modifier.weight(1f)) {
                        PixelText(row.title, maxLines = 1)
                        PixelText(
                            row.line,
                            color = if (spouse != null) colors.statusPositive else colors.textSecondary,
                        )
                        row.status?.let {
                            PixelText(
                                it,
                                Modifier.testTag(PEOPLE_FAMILY_STATUS_TAG),
                                color = if (it == PET_CARED_TODAY) colors.statusPositive else colors.textSecondary,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun rememberPortrait(atlas: Atlas, look: String) = remember(atlas, look) {
    atlas.prepare(CharacterLook.named(atlas, look) ?: CharacterLook(listOf("look/$look")))
}

/** The heart and "4 of 10", as the talk box draws them. */
@Composable
private fun HeartsCount(row: PersonRow, atlas: Atlas) {
    val scale = CuteTown.scale
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "Hearts ${row.hearts}" },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if ("Icon/Heart" in atlas.sprites) {
            Sprite(atlas, "Icon/Heart", Modifier.size(scale.dp(PEOPLE_HEART_SIZE)))
            Spacer(Modifier.size(scale.dp(Spacing.Space1)))
        }
        PixelText(row.hearts, maxLines = 1)
    }
}

/** The bar to the next heart. */
@Composable
private fun HeartBar(row: PersonRow) {
    PixelProgressBar(row.heartProgress, "Next heart", widthArtPx = PEOPLE_HEART_BAR_WIDTH)
}

/**
 * A row: the portrait, then the name with the hearts on its right, the role, and the birthday with the bar to the next
 * heart on its right (so a long role or birthday keeps the full width on a phone).
 */
@Composable
private fun PersonRowView(row: PersonRow, atlas: Atlas, onClick: () -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val look = rememberPortrait(atlas, row.look)
    PixelPanel(
        Modifier
            .fillMaxWidth()
            .testTag(personRowTag(row.villagerId))
            .clickable(onClickLabel = row.name, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${row.name}, ${row.role}, hearts ${row.hearts}" },
        style = PanelStyle.Inset,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CharacterPortrait(atlas, look, Modifier.size(scale.dp(PEOPLE_PORTRAIT)))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(row.name, Modifier.weight(1f), maxLines = 1)
                    HeartsCount(row, atlas)
                }
                PixelText(row.role, color = colors.textSecondary)
                row.dating?.let { PixelText(it, Modifier.testTag(PERSON_DATING_TAG), color = colors.statusPositive) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(row.birthday, Modifier.weight(1f), color = colors.textSecondary, maxLines = 1)
                    HeartBar(row)
                }
            }
        }
    }
}

@Composable
private fun ProfileSection(title: String) {
    PixelText(title, Modifier.padding(top = CuteTown.scale.dp(Spacing.Space1)), color = CuteTown.colors.textSecondary)
}

@Composable
private fun ProfileView(profile: PersonProfile, atlas: Atlas, onAction: (WorldAction) -> Unit) {
    val scale = CuteTown.scale
    val colors = CuteTown.colors
    val row = profile.row
    val look = rememberPortrait(atlas, row.look)
    Column(
        Modifier.fillMaxWidth().testTag(PERSON_PROFILE_TAG),
        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PixelPanel(style = PanelStyle.Inset, padding = 0) {
                CharacterPortrait(atlas, look, Modifier.size(scale.dp(TALK_PORTRAIT)))
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                PixelText(row.role, color = colors.textSecondary)
                PixelText("Birthday ${row.birthday}", color = colors.textSecondary)
                HeartsCount(row, atlas)
                HeartBar(row)
            }
        }

        profile.caught?.let {
            PixelText(it, Modifier.testTag(PERSON_CAUGHT_TAG), color = colors.statusWarning)
        }

        if (profile.datingLines.isNotEmpty()) {
            PixelPanel(Modifier.fillMaxWidth().testTag(PERSON_DATING_TAG), style = PanelStyle.Inset) {
                Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                    profile.datingLines.forEachIndexed { index, line ->
                        PixelText(line, color = if (index == 0) colors.statusPositive else colors.textSecondary)
                    }
                }
            }
        }

        profile.breakUp?.let {
            PixelButton(
                it,
                { onAction(WorldAction.AskBreakUp(row.villagerId)) },
                Modifier.fillMaxWidth().testTag(PERSON_BREAK_UP_TAG),
            )
        }

        profile.separate?.let {
            PixelButton(
                it,
                { onAction(WorldAction.AskSeparate(row.villagerId)) },
                Modifier.fillMaxWidth().testTag(PERSON_SEPARATE_TAG),
            )
        }

        ProfileSection("Gifts")
        PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                if (profile.loved.isNotEmpty()) {
                    PixelText("Loves: ${profile.loved.joinToString(", ")}", color = colors.statusPositive)
                }
                if (profile.liked.isNotEmpty()) PixelText("Likes: ${profile.liked.joinToString(", ")}")
                if (profile.disliked.isNotEmpty()) {
                    PixelText("Dislikes: ${profile.disliked.joinToString(", ")}", color = colors.statusDanger)
                }
                profile.giftsEmpty?.let { PixelText(it, color = colors.textSecondary) }
                PixelText(profile.giftToday, color = colors.textSecondary)
            }
        }

        ProfileSection("Their day")
        PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
            Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
                profile.day.forEach { PixelText(it) }
                profile.dayLocked?.let { PixelText(it, color = colors.textSecondary) }
            }
        }

        ProfileSection("Heart events")
        // Seen in green, the next one in the text colour, the rest locked (CTL-896).
        profile.heartEvents.forEach { event ->
            val tone = when (event.status) {
                HEART_EVENT_SEEN -> colors.statusPositive
                HEART_EVENT_NEXT -> colors.textPrimary
                else -> colors.textDisabled
            }
            PixelPanel(Modifier.fillMaxWidth(), style = PanelStyle.Inset) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PixelText(
                        event.title,
                        Modifier.weight(1f),
                        color = if (event.status == HEART_EVENT_SEEN || event.status == HEART_EVENT_NEXT) {
                            colors.textPrimary
                        } else {
                            colors.textDisabled
                        },
                    )
                    PixelText(event.status, color = tone)
                }
            }
        }
    }
}

private const val PEOPLE_PORTRAIT = 24
private const val PEOPLE_PET_SIZE = 16
private const val PEOPLE_CHILD_SIZE = 32

/** The People app's Family group and its rows (CTL-908; UI tests, screenshots). */
const val PEOPLE_FAMILY_TAG = "phone:people:family"
const val PEOPLE_YOU_TAG = "phone:people:you"
const val PEOPLE_FAMILY_SPOUSE_TAG = "phone:people:family:spouse"
const val PEOPLE_FAMILY_PET_TAG = "phone:people:family:pet"
const val PEOPLE_FAMILY_ELDERS_TAG = "phone:people:family:elders"
const val PEOPLE_FAMILY_STATUS_TAG = "phone:people:family:status"
private const val PEOPLE_HEART_SIZE = 10
private const val PEOPLE_HEART_BAR_WIDTH = 48
