package com.creativegrpcx.cutetownlife.feature.world

import com.creativegrpcx.cutetownlife.core.model.Villagers as Roster
import com.creativegrpcx.cutetownlife.core.sim.GameState
import com.creativegrpcx.cutetownlife.core.sim.HearingResult
import com.creativegrpcx.cutetownlife.core.sim.Holder
import com.creativegrpcx.cutetownlife.core.sim.LeadKind
import com.creativegrpcx.cutetownlife.core.sim.Player
import com.creativegrpcx.cutetownlife.core.ui.hearingFairToast
import com.creativegrpcx.cutetownlife.core.ui.hearingPaidToast
import com.creativegrpcx.cutetownlife.core.ui.hearingScene
import com.creativegrpcx.cutetownlife.core.ui.scandalSalesToast

// The scandal's hearing on screen (CTL-961, D-1404): the scene a player official plays the night their scandal's story
// ran, after the night summary and the results and before the landfall and morning cards. The hearing itself was held
// by the night (core:sim's hearingsHeld); finishing the scene sends nothing and toasts what it cost.

/** The two toasts a finished hearing shows: the outcome, then "Villagers buy less at your stall for 7 days.". */
internal fun GameState.hearingToasts(hearing: HearingResult): List<String> = listOf(
    if (hearing.strong) {
        hearingPaidToast(
            hearing.pesos,
            hearing.fine,
            tunables.drama,
        )
    } else {
        hearingFairToast(tunables.drama)
    },
    scandalSalesToast(tunables.drama),
)

/** The hearing [player] plays: tonight's, when its official is [player] (never another player or an AI official). */
internal fun hearingFor(hearing: HearingResult?, player: Player): HearingResult? =
    hearing?.takeIf { player.human && it.official == Holder.Player(player.id) }

/** The senior councilor who reads the hearing: the first villager on the council, else Rosa. */
internal fun GameState.hearingVillager(): String =
    (offices.council.firstOrNull { it is Holder.Villager } as? Holder.Villager)?.id ?: OATH_VILLAGER

/** The hearing as a [HeartSceneUi]: the senior councilor across from the player; nothing is sent when it ends. */
internal fun GameState.hearingSceneUi(player: Player, hearing: HearingResult, serial: Int): HeartSceneUi? {
    val speaker = Roster.byId(hearingVillager()) ?: Roster.byId(OATH_VILLAGER) ?: return null
    return HeartSceneUi(
        villagerId = speaker.id,
        name = speaker.name,
        look = speaker.id,
        playerName = player.name,
        threshold = 0,
        scene = hearingScene(hearing.project, hearing.pesos, hearing.fine, hearing.strong),
        tint = SceneTint.Day,
        serial = serial,
        hearing = hearing,
    )
}

/** True on the morning a scandal story runs in the paper: the day of its hearing (HEARING_TONIGHT's morning). */
internal fun GameState.scandalStoryRunsToday(): Boolean =
    stories.any { it.day == date.day && it.leadKind == LeadKind.SCANDAL }
