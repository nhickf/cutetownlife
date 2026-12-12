package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateSetOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.data.ChatSay
import com.creativegrpcx.cutetownlife.core.designsystem.ConfirmDialog
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.ToastHost
import com.creativegrpcx.cutetownlife.core.designsystem.ToastState
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.BOX_H
import com.creativegrpcx.cutetownlife.core.render.CharacterFacing
import com.creativegrpcx.cutetownlife.core.render.CharacterLook
import com.creativegrpcx.cutetownlife.core.render.CharacterPose
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.cameraOrigin
import com.creativegrpcx.cutetownlife.core.render.characterSprites
import com.creativegrpcx.cutetownlife.core.render.prepare
import com.creativegrpcx.cutetownlife.core.ui.PhotoPose
import com.creativegrpcx.cutetownlife.core.ui.PhotoSaveResult
import com.creativegrpcx.cutetownlife.core.ui.rememberPhotoSaver
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The world of [key]'s slot; [onLeave] goes back to the title once the game is saved and closed. [onQuitToDesktop]
 * (desktop only) closes the app after the pause menu's Quit to desktop saved the game; without it the row hides.
 * [backPresses] are the system Back (Android; the app's NavDisplay sends them here): each is the pause menu's Esc
 * (D-802).
 */
@Composable
fun WorldRoute(
    key: WorldKey,
    onLeave: () -> Unit,
    onQuitToDesktop: (() -> Unit)? = null,
    backPresses: Flow<Unit> = emptyFlow(),
    onOpenSettings: () -> Unit = {},
    leftHanded: Boolean = false,
    onHostStopped: (host: String) -> Unit = { onLeave() },
    onOpenHostScreen: () -> Unit = {},
) {
    val viewModel: WorldViewModel = koinViewModel(key = "world-${key.slot}") { parametersOf(key.slot) }
    val resources = koinInject<WorldResources>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.left) {
        val stopped = state.hostStopped
        if (state.left) {
            if (stopped != null) {
                onHostStopped(stopped)
            } else if (state.exit && onQuitToDesktop != null) {
                onQuitToDesktop()
            } else {
                onLeave()
            }
        }
    }
    LaunchedEffect(backPresses) { backPresses.collect { viewModel.onAction(WorldAction.Back) } }
    LaunchedEffect(state.openSettings) {
        if (state.openSettings) {
            onOpenSettings()
            viewModel.onAction(WorldAction.SettingsOpened)
        }
    }
    // The pause menu's Host screen (CTL-992): the hosting screen, which stays under the world.
    LaunchedEffect(state.openHostScreen) {
        if (state.openHostScreen) {
            onOpenHostScreen()
            viewModel.onAction(WorldAction.HostScreenOpened)
        }
    }
    // Save and Share (CTL-954): the ViewModel asks, this runs the device's saver (with the Mark when it is on).
    val saver = rememberPhotoSaver()
    val measurer = rememberTextMeasurer()
    val markStyle = CuteTown.type.text
    val request = state.photo?.album?.request
    LaunchedEffect(request?.serial) {
        val asked = request ?: return@LaunchedEffect
        val png = if (asked.mark) markedPng(asked.png, measurer, markStyle) ?: asked.png else asked.png
        val name = "cute-town-life-${asked.photoId}"
        val done: (PhotoSaveResult) -> Unit = {
            viewModel.onAction(WorldAction.PhotoFileDone(asked.serial, it, desktop = !saver.canShare))
        }
        when (asked.kind) {
            PhotoFileKind.SAVE -> saver.save(png, name, done)
            PhotoFileKind.SHARE -> saver.share(png, name, done)
        }
    }
    WorldScreen(
        state,
        viewModel::onAction,
        loadAtlas = { Atlas.load(read = { resources.read(it) }) },
        quitToDesktop = onQuitToDesktop != null,
        leftHanded = leftHanded,
        canSharePhotos = saver.canShare,
    )
}

/**
 * The one lock on walking (CTL-869): the night cards' overlays (pass-out, summary, late-sleep notice), the talk boxes
 * (a villager's and a neighbour's, CTL-877), a
 * haggler, a cast or its catch card, the shift card, the cave (its floor and a cave-in) and the pause menu. Each is a
 * field of the state, so the lock goes when the last of them closes; nothing else holds the joystick. A heart scene
 * (CTL-896) holds it too.
 */
internal val WorldUiState.holdsWalking: Boolean
    get() = night != null || wake != null || lateSleep != null || talk != null || neighbourTalk != null ||
        haggle != null ||
        casting != null || catchCard != null || shift != null || caveIn != null || cave != null || pause != null ||
        contest?.play != null || heartScene != null || stray != null || startFamily != null || childArrival != null ||
        futureChoice != null || retire != null || lookSheet != null || newGeneration != null ||
        photo != null || sickCard != null || scorchedCard != null || licenseTest != null || breakdown != null ||
        tradesCourse != null ||
        franchiseCard != null || passengerCard != null || routeFranchiseCard != null || jeepneyTrip != null ||
        sleeping != null ||
        connectionLost != null ||
        cantReach != null || awayCard != null || chat.tray != null || playerCard != null

/**
 * The world screen (D-103): the map with the player, and the HUD anchored to the corners 4 art px inside the safe
 * area. Touch: a floating joystick where the thumb lands in the left half, a tap on the ground walks there. Desktop:
 * WASD or the arrows, a click walks there, E acts, 1-5 and B pick a slot, Esc closes what is open or opens the pause
 * menu, F1 the Controls list (D-802; a long press on the clock opens the menu on every platform). A tap or click on a
 * plot next to the player acts on it (D-603). [quitToDesktop] shows the menu's Quit to desktop. [leftHanded] (Settings,
 * CTL-815) puts the joystick in the right half and the context button in the bottom-left corner; the hotbar and the
 * phone button stay.
 */
@Composable
fun WorldScreen(
    state: WorldUiState,
    onAction: (WorldAction) -> Unit,
    loadAtlas: suspend () -> Atlas = { Atlas.Placeholder },
    quitToDesktop: Boolean = false,
    leftHanded: Boolean = false,
    canSharePhotos: Boolean = true,
) {
    val scale = CuteTown.scale
    val atlas by produceState(Atlas.Placeholder) { value = loadAtlas() }
    val toasts = remember { ToastState() }
    LaunchedEffect(state.toast) {
        state.toast?.let {
            toasts.show(it)
            onAction(WorldAction.ToastShown)
        }
    }
    var keyboard by remember { mutableStateOf(false) }
    // CTL-991: what has faded from the chat bubbles and the small log lives here, in Compose state; lines already
    // there when a server world opens are not replayed.
    val chatFade = remember(state.chat.active) { ChatFade().also { it.seed(state.chat) } }
    // The pass-out screen, the night summary and the late-sleep notice stop the world; the morning card doesn't.
    val overlay = state.night != null || state.wake != null || state.lateSleep != null
    // Walking waits for a haggler, a cast or its catch card and the rest of [holdsWalking] (CTL-604, D-1101).
    // While the talk box is open the joystick, hotbar and context button hide; the HUD stays (D-701).
    val talking = (state.talk != null || state.neighbourTalk != null) && !overlay
    // A cast under way: the bar's marker lives here, in Compose state.
    val casting = state.casting?.takeIf { !overlay }
    val bar = remember(casting?.serial) { TimingBarState() }
    val actions by rememberUpdatedState(onAction)
    // Photo mode's camera (CTL-953): pan, zoom, a sticker drag and the flash live here, never in the state.
    val photoLayer = rememberGraphicsLayer()
    val photoCamera = remember(state.photo != null) { state.photo?.let { PhotoCameraState(photoLayer) } }
    LaunchedEffect(casting?.serial) {
        if (casting == null) return@LaunchedEffect
        delay(BITE_WAIT_MS)
        bar.bite = true
        val start = withFrameMillis { it }
        while (!bar.done && bar.position < 1f) {
            withFrameMillis { now -> bar.position = ((now - start) / BAR_PASS_MS.toFloat()).coerceAtMost(1f) }
        }
        // The marker ran out: a miss still lands the fish, at normal quality.
        if (!bar.done) {
            bar.done = true
            actions(WorldAction.ReelIn(0))
        }
    }
    val reel: () -> Unit = { bar.reelIn()?.let { actions(WorldAction.ReelIn(it)) } }
    val auto: () -> Unit = {
        if (!bar.done) {
            bar.done = true
            actions(WorldAction.AutoCast)
        }
    }
    // The contest's mini-game (D-902): the marker and the beats live here, in Compose state.
    val contestPlay = state.contest?.play?.takeIf { !overlay }
    val runState = remember(contestPlay?.serial) { contestPlay?.let { ContestRunState(it.rested) } }
    RunLoop(contestPlay?.serial, runState) { actions(WorldAction.ContestRunDone(it)) }
    // While casting, the context button (and E) reels in.
    val worldAction: (WorldAction) -> Unit = { action ->
        if (action == WorldAction.Use && casting != null) {
            reel()
        } else if (action == WorldAction.Use && contestPlay != null) {
            if (contestPlay.runScore == null) runState?.beat()
        } else {
            onAction(action)
        }
    }
    val feedback = remember { FeedbackState() }
    LaunchedEffect(state.feedback) {
        state.feedback?.let { shown ->
            withFrameMillis { feedback.show(shown, atlas, it) }
            onAction(WorldAction.FeedbackShown)
        }
    }
    LaunchedEffect(feedback) {
        // Frames only while a float or an effect is on screen.
        while (true) {
            snapshotFlow { feedback.busy }.first { it }
            while (feedback.busy) withFrameMillis { feedback.tick(it) }
        }
    }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Primitives.Leaf500)
            // Esc and F1 from wherever the focus is (the map, a sheet, the menu's buttons) end up here (D-802).
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (event.key) {
                    Key.Escape -> actions(WorldAction.Back)
                    Key.F1 -> actions(WorldAction.OpenControls)
                    else -> return@onKeyEvent false
                }
                true
            },
    ) {
        val map = state.map
        val arrival = state.arrival
        val decorate = state.decorate
        if (decorate != null) {
            // Decorate mode (CTL-856): the room, the box and the piece in hand; the HUD and the player hide.
            DecorateView(decorate, atlas, onAction, files = state.photoFiles)
            ToastHost(toasts, Modifier.align(Alignment.TopCenter).padding(top = scale.dp(TOAST_TOP)))
        } else if (map != null && arrival != null && arrival.mapId == map.id) {
            Walker(
                map = map,
                atlas = atlas,
                arrival = arrival,
                frozen = state.holdsWalking,
                onAction = worldAction,
                onInput = { keyboard = it },
                wet = state.hud?.wet == true,
                speedFactor = state.hud?.speedFactor ?: 1f,
                plots = state.plots,
                inReach = state.inReach,
                feedback = feedback,
                clerks = state.clerks,
                neighbours = state.neighbours,
                vendors = state.festivalVendors,
                jewelerAt = state.jewelerAt,
                pet = state.homePet,
                children = state.homeChildren,
                otherPlayers = state.otherPlayers,
                chat = state.chat,
                chatFade = chatFade,
                emote = state.talk?.let { talk ->
                    val at = state.clerks.firstOrNull { it.villagerId == talk.villagerId }?.at
                        ?: state.homeChildren.firstOrNull { it.childId == talk.villagerId }?.at
                    // A finished request pops the love bubble over the requester (D-903), a gift its reaction's.
                    talk.done?.let { d -> at?.let { EmotePop(REQUEST_DONE_EMOTE, d.serial, it) } }
                        ?: talk.spent?.let { t -> at?.let { EmotePop(REQUEST_DONE_EMOTE, t.serial, it) } }
                        ?: talk.reaction?.let { r -> at?.let { EmotePop(r.emote, r.serial, it) } }
                    // CTL-908: care pops the love bubble over the pet (once per serial).
                } ?: state.petEmote?.let { e -> state.homePet?.let { EmotePop(REQUEST_DONE_EMOTE, e.serial, it.at) } },
                marks = state.requestMarks,
                fixSpots = state.fixSpots,
                look = state.look,
                refocus = state.tip?.step,
                rocks = state.rocks,
                fx = state.fx,
                ambient = state.ambient,
                homeFrames = state.homeFrames,
                photoFiles = state.photoFiles,
                leftHanded = leftHanded,
                photo = state.photo,
                photoCamera = photoCamera,
                photoLayer = photoLayer,
            )
        }
        val portrait = maxHeight > maxWidth
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(scale.dp(Spacing.Space1))) {
            val hud = state.hud
            when {
                // Decorate mode hides the HUD (D-805), and so does a heart scene (CTL-896).
                decorate != null -> Unit

                // Photo mode (CTL-953) hides the HUD, hotbar, joystick and context button; toasts stay.
                state.photo != null -> ToastHost(
                    toasts,
                    Modifier.align(Alignment.TopCenter).padding(top = scale.dp(TOAST_TOP)),
                )

                state.heartScene != null && !overlay -> ToastHost(
                    toasts,
                    Modifier.align(Alignment.TopCenter).padding(top = scale.dp(TOAST_TOP)),
                )

                state.error != null -> PixelPanel(Modifier.align(Alignment.Center), padding = Spacing.Space3) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2)),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        PixelText("This save doesn't load: ${state.error}")
                        PixelButton("Back", { onAction(WorldAction.Quit) })
                    }
                }

                hud == null || state.loading -> PixelPanel(Modifier.align(Alignment.Center), padding = Spacing.Space3) {
                    PixelText("Loading…")
                }

                else -> {
                    Column(
                        Modifier.align(Alignment.TopStart),
                        verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1)),
                    ) {
                        // A long press on the clock opens the pause menu, on every platform (D-802).
                        HudClock(
                            hud,
                            Modifier.pointerInput(Unit) {
                                detectTapGestures(onLongPress = { actions(WorldAction.OpenPause) })
                            },
                        )
                        state.today?.let { TodayChip(it, { onAction(WorldAction.OpenGoals) }) }
                        // The host's day timer for players still up (CTL-989).
                        state.timerChip?.let { TimerChipView(it) }
                        // The last three lines of chat, fading, under the timer (CTL-991).
                        if (state.chat.recent.isNotEmpty()) {
                            ChatSmallLog(state.chat.recent, atlas, chatFade, { onAction(WorldAction.OpenChatLog) })
                        }
                        state.quarry?.let { QuarryChipsView(it) }
                        // The clock stops while a cave-in waits for its answer (D-1103).
                        if (state.caveIn != null) {
                            PixelPanel(padding = Spacing.Space1) {
                                PixelText("Clock waits", style = CuteTown.type.label)
                            }
                        }
                        // The timing panel slides in under the clock (D-1101).
                        casting?.let { CastPanel(it, bar, onReel = reel, onAuto = auto) }
                    }
                    Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
                        HudStatus(
                            hud,
                            { onAction(WorldAction.ShowStamina) },
                            atlas = atlas,
                            onSick = { onAction(WorldAction.OpenSickCard) },
                            onScorched = { onAction(WorldAction.OpenScorchedCard) },
                        )
                        // Money and stamina costs rise from under the wallet and the bar (D-601).
                        FloatStack(
                            feedback.floats.filterNot { it.float.overHead },
                            feedback.now,
                            Modifier.padding(end = scale.dp(HUD_FLOAT_X)).offset(y = scale.dp(HUD_FLOAT_Y)),
                        )
                        PhoneButton(
                            keyHint = keyboard,
                            onClick = { onAction(WorldAction.OpenPhone) },
                            glow = state.phoneGlow,
                            modifier = Modifier.padding(top = scale.dp(Spacing.Space1)),
                        )
                        // On a server (CTL-991): Chat, under the phone button.
                        if (state.chat.button) {
                            ChatButton(
                                keyHint = keyboard,
                                onClick = { onAction(WorldAction.OpenChat) },
                                atlas = atlas,
                                modifier = Modifier.padding(top = scale.dp(Spacing.Space1)),
                            )
                        }
                        // Inside your own house (D-805): Decorate, under the wallet.
                        if (state.canDecorate) {
                            DecorateButton(
                                keyHint = keyboard,
                                onClick = { onAction(WorldAction.OpenDecorate) },
                                modifier = Modifier.padding(top = scale.dp(Spacing.Space1)),
                            )
                        }
                    }
                    // Above the hotbar (and, on portrait phones, the row under it), clear of the HUD's goal chip.
                    state.tip?.takeIf { !talking }?.let { tip ->
                        val above = TIP_ABOVE_HOTBAR + if (portrait) CONTEXT_BUTTON + Spacing.Space2 else 0
                        TipPanel(
                            tip,
                            atlas,
                            onAction,
                            Modifier.align(Alignment.BottomCenter).padding(bottom = scale.dp(above)),
                        )
                    }
                    ToastHost(toasts, Modifier.align(Alignment.TopCenter).padding(top = scale.dp(TOAST_TOP)))
                    // CTL-946: the first find of a set, under the toast for 3 seconds; play goes on under it.
                    state.firstFind?.let { find ->
                        FirstFindPanel(
                            find,
                            atlas,
                            { onAction(WorldAction.OpenFirstFind) },
                            Modifier.align(Alignment.TopCenter).padding(top = scale.dp(TOAST_TOP + FIRST_FIND_BELOW)),
                        )
                    }
                    val talk = state.talk
                    val neighbourTalk = state.neighbourTalk
                    if (talking && neighbourTalk != null) {
                        NeighbourTalkBox(neighbourTalk, atlas, onAction, Modifier.align(Alignment.BottomCenter))
                    } else if (talking && talk != null) {
                        // The picker (D-703) takes the box's place until Give or Back.
                        val gift = state.gift
                        if (gift != null) {
                            GiftSheetView(gift, atlas, onAction)
                        } else {
                            TalkBox(talk, atlas, onAction, Modifier.align(Alignment.BottomCenter))
                        }
                    } else {
                        // Left-handed (CTL-815): the context button takes the bottom-left corner.
                        val actionCorner = if (leftHanded) Alignment.BottomStart else Alignment.BottomEnd
                        // Portrait phones: the hotbar sits in a row above the joystick and the context button.
                        // Landscape (CTL-872): along the bottom between them; while a side sheet is open on the
                        // right it moves to the bottom-left corner, clear of the panel.
                        val hotbarAt = if (!portrait &&
                            state.sheetOpen
                        ) {
                            Alignment.BottomStart
                        } else {
                            Alignment.BottomCenter
                        }
                        Hotbar(
                            slots = state.hotbar,
                            held = state.held,
                            keyHints = keyboard,
                            onHold = { onAction(WorldAction.Hold(it)) },
                            onBag = { onAction(WorldAction.OpenBag) },
                            modifier = Modifier.align(hotbarAt).padding(
                                // Left-handed, the context button holds that corner: the hotbar goes beside it.
                                start = if (hotbarAt == Alignment.BottomStart && leftHanded) {
                                    scale.dp(CONTEXT_BUTTON + Spacing.Space2)
                                } else {
                                    scale.dp(0)
                                },
                                bottom = if (portrait) scale.dp(CONTEXT_BUTTON + Spacing.Space2) else scale.dp(0),
                            ),
                        )
                        ContextButton(
                            // While casting it says Reel in (D-1101), waiting until the bite.
                            inReach = if (casting != null) {
                                InReach(Verb.ReelIn, blocked = Blocked("Wait", "Wait for a bite.").takeIf { !bar.bite })
                            } else {
                                state.inReach
                            },
                            held = state.hotbar[state.held].short,
                            atlas = atlas,
                            keyHint = keyboard,
                            onClick = { worldAction(WorldAction.Use) },
                            modifier = Modifier.align(actionCorner),
                        )
                        // CTL-933: at the chief desk, Projects sits above the context button (Permits).
                        if (state.projectsButton) {
                            ProjectsButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2)),
                            )
                        }
                        // CTL-935: the Fund board sits above Projects.
                        if (state.fundBoardButton) {
                            FundBoardButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2 + FUND_BOARD_ABOVE)),
                            )
                        }
                        // CTL-955: at the records shelf, Look at the winning photo sits above the context button (Fund).
                        if (state.hallPhotoButton) {
                            HallPhotoButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2)),
                            )
                        }
                        // CTL-996: the Town board sits above the Fund board.
                        if (state.townBoardButton) {
                            TownBoardButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(
                                        bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2 + 2 * FUND_BOARD_ABOVE),
                                    ),
                            )
                        }
                        // CTL-937: Offices sits above the Town board.
                        if (state.officesButton) {
                            OfficesButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(
                                        bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2 + 3 * FUND_BOARD_ABOVE),
                                    ),
                            )
                        }
                        // CTL-939: a player Chief's (from Town, Mayor's) desk sits above Offices.
                        if (state.chiefDeskButton) {
                            ChiefDeskButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(
                                        bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2 + 4 * FUND_BOARD_ABOVE),
                                    ),
                                label = state.chiefDeskLabel,
                            )
                        }
                        // CTL-1007: License test tops the desk's stack (above the Chief's desk when that shows).
                        if (state.licenseButton) {
                            LicenseButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(
                                        bottom = scale.dp(
                                            CONTEXT_BUTTON + Spacing.Space2 +
                                                (if (state.chiefDeskButton) 5 else 4) * FUND_BOARD_ABOVE,
                                        ),
                                    ),
                                professional = state.licenseProfessional,
                            )
                        }
                        // CTL-1009: Tricycle franchise tops the desk's stack, above License test when that shows.
                        if (state.franchiseButton) {
                            val below = 4 + (if (state.chiefDeskButton) 1 else 0) + (if (state.licenseButton) 1 else 0)
                            FranchiseButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(
                                        bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2 + below * FUND_BOARD_ABOVE),
                                    ),
                            )
                        }
                        // CTL-1015: Route franchise tops the desk's stack, above Tricycle franchise when that shows.
                        if (state.routeFranchiseButton) {
                            val below = 4 + (if (state.chiefDeskButton) 1 else 0) +
                                (if (state.licenseButton) 1 else 0) + (if (state.franchiseButton) 1 else 0)
                            RouteFranchiseButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(
                                        bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2 + below * FUND_BOARD_ABOVE),
                                    ),
                            )
                        }
                        // CTL-1019: Trades course tops the desk's stack, above Route franchise when that shows.
                        if (state.tradesButton) {
                            val below = 4 + (if (state.chiefDeskButton) 1 else 0) +
                                (if (state.licenseButton) 1 else 0) + (if (state.franchiseButton) 1 else 0) +
                                (if (state.routeFranchiseButton) 1 else 0)
                            TradesButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(
                                        bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2 + below * FUND_BOARD_ABOVE),
                                    ),
                            )
                        }
                        // CTL-917: at your bed with your spouse moved in, Family sits above the context button.
                        if (state.familyButton) {
                            FamilyButton(
                                onAction,
                                Modifier.align(actionCorner)
                                    .padding(bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space2)),
                            )
                        }
                        state.inReach?.takeIf { it.blocked == null && casting == null }?.cost?.let { cost ->
                            PixelText(
                                cost,
                                Modifier.align(actionCorner)
                                    .padding(bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space1)),
                                style = CuteTown.type.label,
                                outline = CuteTown.colors.textOnButtonOutline,
                                color = CuteTown.colors.textOnButton,
                            )
                        }
                    }
                }
            }
            // After a night (D-604): a pass-out first (D-206), then the summary (D-105), the landfall card on the
            // morning a storm lands (D-206), then the morning card.
            val wake = state.wake
            val night = state.night
            val results = state.contestResults
            val photoResults = state.photoContestResults
            val fairResults = state.fairResults
            val election = state.electionResults
            val setComplete = state.setComplete.firstOrNull()
            val townLevelUp = state.townLevelUp
            val landfall = state.landfall
            val morning = state.morning
            when {
                wake != null -> Unit

                state.photo != null -> Unit

                // CTL-937: the oath plays over the world; the cards that wait come back after it.
                state.heartScene != null -> Unit

                night != null -> NightSummaryPanel(
                    night,
                    { onAction(WorldAction.DismissNight) },
                    Modifier.align(Alignment.Center),
                )

                results != null && hud != null -> ContestResultsPanel(
                    results,
                    atlas,
                    { onAction(WorldAction.DismissContestResults) },
                    Modifier.align(Alignment.Center),
                )

                // CTL-955: the photo contest's results, after the main contest's.
                photoResults != null && hud != null -> PhotoContestResultsCardView(
                    photoResults,
                    atlas,
                    { onAction(WorldAction.DismissPhotoContestResults) },
                    Modifier.align(Alignment.Center),
                )

                // CTL-999: the regional fair's results, after the contests', before the election's.
                fairResults != null && hud != null -> FairResultsPanel(
                    fairResults,
                    { onAction(WorldAction.DismissFairResults) },
                    Modifier.align(Alignment.Center),
                )

                election != null && hud != null -> ElectionResultsPanel(
                    election,
                    onAction,
                    Modifier.align(Alignment.Center),
                )

                // CTL-946: a collection set completed on the day that ended.
                setComplete != null && hud != null -> SetCompletePanel(
                    setComplete,
                    { onAction(WorldAction.DismissSetComplete) },
                    Modifier.align(Alignment.Center),
                )

                // CTL-996: the village reached a new level, after the set-complete card.
                townLevelUp != null && hud != null -> TownLevelUpPanel(
                    townLevelUp,
                    onAction,
                    Modifier.align(Alignment.Center),
                )

                landfall != null && hud != null -> LandfallCardPanel(
                    landfall,
                    { onAction(WorldAction.DismissLandfall) },
                    Modifier.align(Alignment.Center),
                )

                morning != null && hud != null -> MorningCardPanel(
                    morning,
                    { onAction(WorldAction.DismissMorning) },
                    Modifier.align(Alignment.TopCenter),
                )

                // CTL-908: a stray at the door, once the night's cards and the morning card are away.
                state.stray != null && hud != null ->
                    StrayCardPanel(state.stray, atlas, onAction, Modifier.align(Alignment.Center))

                // CTL-917: the child who came home today, after the same cards.
                state.childArrival != null && hud != null ->
                    ArrivalCardPanel(state.childArrival, atlas, onAction, Modifier.align(Alignment.Center))

                // CTL-972: the young adult's choice, after the arrival's card.
                state.futureChoice != null && hud != null ->
                    FutureChoicePanel(state.futureChoice, atlas, onAction, Modifier.align(Alignment.Center))

                // CTL-974: the next generation's cards: the retire card, the look sheet, then the new generation card.
                state.retire != null && hud != null ->
                    RetireCardPanel(state.retire, atlas, onAction, Modifier.align(Alignment.Center))

                state.lookSheet != null && hud != null ->
                    LookSheetPanel(state.lookSheet, atlas, onAction, Modifier.align(Alignment.Center))

                state.newGeneration != null && hud != null ->
                    NewGenerationCardPanel(state.newGeneration, atlas, onAction, Modifier.align(Alignment.Center))

                // CTL-917: the start-family card (or the expecting line) from the Family button.
                state.startFamily != null && hud != null ->
                    StartFamilyCardPanel(state.startFamily, onAction, Modifier.align(Alignment.Center))

                // CTL-1007: the driver's license test from the chief desk.
                state.licenseTest != null && hud != null ->
                    LicenseTestPanel(state.licenseTest, onAction, Modifier.align(Alignment.Center))

                // CTL-1009: the franchise card from the chief desk.
                state.franchiseCard != null && hud != null ->
                    FranchiseCardPanel(state.franchiseCard, onAction, Modifier.align(Alignment.Center))

                // CTL-1015: the route franchise card from the chief desk.
                state.routeFranchiseCard != null && hud != null ->
                    FranchiseCardPanel(state.routeFranchiseCard, onAction, Modifier.align(Alignment.Center))

                state.tradesCourse != null && hud != null ->
                    TradesCoursePanel(state.tradesCourse, onAction, Modifier.align(Alignment.Center))

                // CTL-1015: the jeepney's trip card (the bar, then the trip).
                state.jeepneyTrip != null && hud != null ->
                    JeepneyTripCardPanel(state.jeepneyTrip, onAction, Modifier.align(Alignment.Center))

                // CTL-1009: a passenger offered to you at the terminal (then the drive card).
                state.passengerCard != null && hud != null ->
                    PassengerCardPanel(state.passengerCard, onAction, Modifier.align(Alignment.Center))

                // CTL-1007: a vehicle broke down overnight, once the other cards are away.
                state.breakdown != null && hud != null ->
                    BreakdownCardPanel(state.breakdown, onAction, Modifier.align(Alignment.Center))

                // CTL-960: the cold's card from the Sick chip.
                state.sickCard != null && hud != null ->
                    SickCardPanel(state.sickCard, onAction, Modifier.align(Alignment.Center))

                // CTL-966: the scorched kitchen's card from the Scorched chip.
                state.scorchedCard != null && hud != null ->
                    ScorchedCardPanel(state.scorchedCard, onAction, Modifier.align(Alignment.Center))
            }
        }
        // Photo mode's controls and card (CTL-953), over the world and under the menus.
        state.photo?.let { PhotoModeView(it, photoCamera, atlas, onAction, canShare = canSharePhotos) }
        // A heart scene over the world (CTL-896); never over a night card.
        state.heartScene?.takeIf { !overlay }?.let { HeartSceneView(it, atlas, state.look, onAction) }
        state.wake?.let { PassOutScreen(it) { choice -> onAction(WorldAction.ChooseWake(choice)) } }
        // Sleeping… and the connection's banner and sheet (CTL-989), under the phone and the menus.
        state.sleeping?.let { SleepingView(it, onAction) }
        state.connectionLost?.let { ConnectionLostBanner(it) }
        state.cantReach?.let { CantReachSheet(it, onAction) }
        // While you were away (CTL-990) before the world, under the menus.
        state.awayCard?.let { AwayCard(it, onAction) }
        state.lateSleep?.let { SleepQuestion(it, onAction) }
        if (state.skipConfirm) {
            ConfirmDialog(
                title = "Skip the tutorial?",
                message = "Grandma Pilar won't show any more tips. Her goals for the season stay on the HUD.",
                confirmLabel = "Skip",
                onConfirm = { onAction(WorldAction.ConfirmSkip(skip = true)) },
                onDismiss = { onAction(WorldAction.ConfirmSkip(skip = false)) },
                dismissLabel = "Keep tips",
                danger = false,
            )
        }
        // The sheet places itself on the whole screen and pads for the system bars (D-104).
        if (!overlay) {
            state.today?.takeIf { state.goalsOpen }?.let { TodaySheet(it) { onAction(WorldAction.CloseGoals) } }
            state.seedPicker?.let { picker ->
                SeedPickerSheet(
                    picker,
                    onPlant = { onAction(WorldAction.PlantSeed(it)) },
                    onDismiss = { onAction(WorldAction.CloseSheet) },
                )
            }
            state.market?.let { MarketSheetView(it, onAction) }
            state.store?.let { StoreSheetView(it, atlas, onAction) }
            state.stall?.let { StallSheetView(it, onAction) }
            state.eatery?.let { EaterySheetView(it, onAction) }
            state.cook?.let { CookSheetView(it, atlas, onAction) }
            state.workbench?.let { WorkbenchSheetView(it, atlas, onAction) }
            state.storage?.let { StorageSheetView(it, onAction) }
            state.foodCart?.let { FoodCartSheetView(it, atlas, onAction) }
            state.jeweler?.let { JewelerSheetView(it, atlas, onAction) }
            state.hallOfFame?.let { HallOfFameSheetView(it, onAction) }
            state.hallPhotoCard?.let { HallPhotoCardView(it, state.photoFiles, atlas, onAction) }
            state.festivalStall?.let { FestivalStallSheetView(it, onAction) }
            state.coop?.let { CoopSheetView(it, atlas, onAction) }
            state.bank?.let { BankSheetView(it, onAction) }
            state.phone?.let { PhoneSheetView(it, atlas, onAction = onAction) }
            state.bag?.let { BagSheetView(it, state.skills, atlas, state.vehicle, onAction) }
            state.traps?.let { TrapsSheetView(it, onAction) }
            state.travel?.let { TravelSheetView(it, onAction) }
            state.pass?.let { PassSheetView(it, onAction) }
            state.cart?.let { CartSheetView(it, onAction) }
            state.caveMouth?.let { CaveMouthSheetView(it, onAction) }
            state.smelt?.let { SmeltSheetView(it, atlas, onAction) }
            state.junkshop?.let { JunkshopSheetView(it, onAction) }
            state.fund?.let { FundSheetView(it, onAction) }
            state.projects?.let { ProjectSheetView(it, onAction) }
            state.fundBoard?.let { FundBoardSheetView(it, phone = false, onAction = onAction) }
            state.townBoard?.let { TownBoardSheetView(it, onAction = onAction) }
            state.offices?.let { OfficesSheetView(it, onAction = onAction) }
            state.chiefDesk?.let { ChiefDeskSheetView(it, onAction = onAction) }
            state.dateSheet?.let { DateSheetView(it, onAction) }
            state.weddingSheet?.let { WeddingSheetView(it, atlas, onAction) }
            state.choreSheet?.let { ChoreSheetView(it, onAction) }
            state.teachSheet?.let { TeachSheetView(it, onAction) }
            state.storyBuilder?.let { StoryBuilderSheetView(it, onAction) }
            state.petCare?.let { PetCareSheetView(it, atlas, onAction) }
            state.animals?.let { AnimalsSheetView(it, onAction) }
            state.jobs?.let { JobsSheet(it, atlas, onAction = onAction) }
            state.board?.let { BoardSheetView(it, onAction) }
            state.chat.tray?.let { ChatTrayView(it, atlas, onAction, keyHints = keyboard) }
            state.chat.selling?.let { SellingSheetView(it, atlas, onAction) }
            state.chat.log?.let { ChatLogSheetView(it, atlas, onAction) }
            state.contest?.let { ContestSheetView(it, runState, onAction) }
            state.askOut?.let { AskOutDialog(it, onAction) }
            state.propose?.let { ProposeDialog(it, onAction) }
            state.breakUp?.let { BreakUpDialog(it, onAction) }
            state.leavePost?.let { LeavePostDialog(it, onAction) }
            state.separate?.let { SeparateDialog(it, onAction) }
            state.rentStall?.let { RentStallDialog(it, onAction) }
            state.takeDown?.let {
                ConfirmDialog(
                    title = it.title,
                    message = it.message,
                    confirmLabel = "Take down",
                    onConfirm = { onAction(WorldAction.ConfirmTakeDown(takeDown = true)) },
                    onDismiss = { onAction(WorldAction.ConfirmTakeDown(takeDown = false)) },
                    dismissLabel = "Keep it up",
                )
            }
            state.shift?.let { ShiftOverlay(it, onAction) }
            state.cave?.let { CaveFloorView(it, onAction, Modifier.align(Alignment.Center), atlas) }
            state.caveIn?.let { CaveInPrompt(it, onAction) }
            state.injury?.let { InjuryCardView(it, onAction) }
            state.catchCard?.let { card ->
                CatchCardView(
                    card,
                    onCastAgain = { onAction(WorldAction.CastAgain) },
                    onClose = { onAction(WorldAction.CloseCatch) },
                )
            }
            state.mealConfirm?.let {
                ConfirmDialog(
                    title = "Eat anyway?",
                    message = it.message,
                    confirmLabel = "Eat anyway",
                    onConfirm = { onAction(WorldAction.ConfirmMeal(eat = true)) },
                    onDismiss = { onAction(WorldAction.ConfirmMeal(eat = false)) },
                    dismissLabel = "Not now",
                    danger = false,
                )
            }
            state.haggle?.let { haggle ->
                Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                    HagglePrompt(haggle, { onAction(WorldAction.AnswerHaggle(it)) })
                }
            }
        }
        // The pause menu over everything (D-802).
        state.pause?.let { PauseOverlay(it, quitToDesktop, onAction) }
        // A player's card (CTL-992) over the world, or over Players in the pause menu.
        state.playerCard?.let { PlayerCardOverlay(it, atlas, onAction) }
    }
}

/**
 * The map, the player and the controls. The player's feet ([pos], map px) and the camera live here in Compose
 * state; the ViewModel hears of each tile crossed ([WorldAction.Moved]) and each bump into a blocked tile.
 */
@Composable
private fun Walker(
    map: TiledMap,
    atlas: Atlas,
    arrival: Arrival,
    frozen: Boolean,
    onAction: (WorldAction) -> Unit,
    onInput: (keyboard: Boolean) -> Unit,
    wet: Boolean,
    plots: List<PlotUi>,
    inReach: InReach?,
    feedback: FeedbackState,
    clerks: List<ClerkUi>,
    neighbours: List<NeighbourUi>,
    vendors: List<FestivalVendorUi> = emptyList(),
    jewelerAt: PixelPoint? = null,
    pet: HomePetUi?,
    children: List<HomeChildUi>,
    otherPlayers: List<OtherPlayerUi> = emptyList(),
    chat: ChatUi = ChatUi(),
    chatFade: ChatFade = ChatFade(),
    emote: EmotePop?,
    look: List<String>,
    marks: Set<String> = emptySet(),
    fixSpots: Set<String> = emptySet(),
    refocus: Any?,
    rocks: List<MapSprite> = emptyList(),
    fx: WeatherFx? = null,
    ambient: AmbientLife? = null,
    homeFrames: List<HomeFrameUi> = emptyList(),
    photoFiles: AlbumFiles = AlbumFiles(),
    leftHanded: Boolean = false,
    photo: PhotoModeUi? = null,
    photoCamera: PhotoCameraState? = null,
    photoLayer: GraphicsLayer? = null,
    speedFactor: Float = 1f,
) {
    val grid = remember(map) { CollisionGrid.of(map) }
    val cam = photoCamera.takeIf { photo != null }
    val hand by rememberUpdatedState(leftHanded)
    // A storm day's leaves, splashes and puddles: placed once a map and day (D-206).
    val fxSpots = remember(map, fx?.scattered, fx?.seed) {
        fx?.takeIf { it.scattered }?.let { fxSpots(map, grid, it.seed) }
    }
    val density = LocalDensity.current
    val unit = CuteTown.scale.px(density).roundToInt().coerceAtLeast(1)
    val colors = CuteTown.colors
    val walk = remember(arrival) { WalkState(map, Offset(arrival.at.x.toFloat(), arrival.at.y.toFloat())) }
    SideEffect { walk.speedFactor = speedFactor }
    var view by remember { mutableStateOf(IntSize.Zero) }
    val focus = remember { FocusRequester() }
    val actions by rememberUpdatedState(onAction)
    val isFrozen by rememberUpdatedState(frozen)
    val plotTiles by rememberUpdatedState(plots.map { it.tile }.toSet())
    // A villager standing beside the player: a tap talks to them (CTL-863).
    val villagerTiles by rememberUpdatedState(
        clerks.filter { it.standing }.map { map.tileAt(it.at) }.toSet() +
            neighbours.mapNotNull { n -> n.at?.let { map.tileAt(it) } } + listOfNotNull(pet?.tile) +
            children.flatMap { it.tiles },
    )
    val reached by rememberUpdatedState(inReach?.interactable?.kind)
    val others by rememberUpdatedState(otherPlayers)

    // The keys come back to the map when a card or dialog closes (its button took the focus).
    LaunchedEffect(frozen, refocus) { if (!frozen) focus.requestFocus() }
    LaunchedEffect(walk) {
        focus.requestFocus()
        // Frames only while something moves the player: standing still asks for none (and UI tests go idle).
        while (true) {
            snapshotFlow { walk.moving && !isFrozen }.first { it }
            var last = withFrameMillis { it }
            while (walk.moving && !isFrozen) {
                withFrameMillis { now ->
                    val dt = ((now - last).coerceIn(0, MAX_FRAME_MS)) / 1000f
                    last = now
                    walk.step(dt, grid, actions)
                }
            }
        }
    }

    val feet = PixelPoint(walk.pos.x.roundToInt(), walk.pos.y.roundToInt())
    // Photo mode (CTL-953): the camera looks at the feet plus the pan, zoomed 1x..3x; outside it, at the feet.
    val drawUnit = if (cam != null) unit * cam.zoom else unit
    val focusAt = if (cam != null && view != IntSize.Zero) {
        clampFocus(
            walk.pos + cam.pan,
            view.width / drawUnit.toFloat(),
            view.height / drawUnit.toFloat(),
            map.pixelWidth,
            map.pixelHeight,
        )
    } else {
        walk.pos
    }
    val clampPan by rememberUpdatedState { pan: Offset ->
        if (view == IntSize.Zero) {
            pan
        } else {
            clampFocus(
                walk.pos + pan,
                view.width / drawUnit.toFloat(),
                view.height / drawUnit.toFloat(),
                map.pixelWidth,
                map.pixelHeight,
            ) - walk.pos
        }
    }
    LaunchedEffect(cam, cam?.zoom, view) { cam?.let { it.pan = clampPan(it.pan) } }
    // The player from their Cozy People layers (CTL-601): walk frames while moving, the walk's first frame standing.
    // Recoloured once a look (CTL-610), never per frame. The look made at character creation (CTL-607), else the default.
    val prepared = remember(atlas, look) {
        atlas.prepare(playerCharacterLook(atlas, look))
    }
    val pose = if (walk.moving && !frozen) CharacterPose.Walk else CharacterPose.Idle
    val player = characterSprites(-1, "player", prepared, pose, walk.facing, feet)
    Box(
        Modifier
            .fillMaxSize()
            .testTag(WORLD_TAG)
            .onSizeChanged {
                view = it
                photoCamera?.view = it
            }
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                val key = event.key
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        onInput(true)
                        when (key) {
                            // Photo mode (CTL-953): Space is the shutter, Tab the next tab, P closes it.
                            in MOVE_KEYS -> if (cam == null) walk.keys += key

                            Key.Spacebar -> if (cam != null) cam.shutter?.invoke() else actions(WorldAction.Use)

                            Key.Tab -> actions(if (cam != null) WorldAction.CyclePhotoTab else WorldAction.OpenPhone)

                            Key.P -> actions(if (cam != null) WorldAction.ClosePhotoMode else WorldAction.OpenPhotoMode)

                            Key.E, Key.Enter -> actions(WorldAction.Use)

                            Key.B -> actions(WorldAction.OpenBag)

                            Key.F -> actions(WorldAction.OpenDecorate)

                            // Chat (CTL-991): T opens the tray; with it open 1-5 send the emotes.
                            Key.T -> actions(WorldAction.OpenChat)

                            in SLOT_KEYS -> if (chat.tray != null) {
                                ChatSay.EMOTES.getOrNull(SLOT_KEYS.indexOf(key))?.let { actions(WorldAction.Say(it)) }
                            } else {
                                actions(WorldAction.Hold(SLOT_KEYS.indexOf(key)))
                            }

                            else -> return@onKeyEvent false
                        }
                        true
                    }

                    KeyEventType.KeyUp -> walk.keys.remove(key)

                    else -> false
                }
            }
            // Keyed on [walk] too (CTL-869): every arrival makes a new WalkState, also on the same map (waking at home
            // after sleeping at home), and a gesture loop kept from before would steer the old one.
            // Photo mode (CTL-953): drag pans, pinch and the wheel zoom, a tap brings hidden controls back.
            .pointerInput(cam) {
                if (cam == null) return@pointerInput
                detectTransformGestures { _, pan, zoom, _ ->
                    cam.zoomAccum = (cam.zoomAccum * zoom).coerceIn(PHOTO_ZOOMS.first().toFloat(), PHOTO_ZOOM_TOP)
                    cam.zoom = cam.zoomAccum.roundToInt().coerceIn(PHOTO_ZOOMS.first(), PHOTO_ZOOMS.last())
                    cam.pan = clampPan(cam.pan - pan / (unit * cam.zoom).toFloat())
                }
            }
            .pointerInput(cam, photo?.controlsHidden) {
                if (cam == null) return@pointerInput
                detectTapGestures(onTap = { if (photo?.controlsHidden == true) actions(WorldAction.ShowPhotoControls) })
            }
            .pointerInput(cam) {
                if (cam == null) return@pointerInput
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (dy != 0f) cam.zoomTo(cam.zoom + if (dy < 0f) 1 else -1)
                            event.changes.forEach { it.consume() }
                        }
                    }
                }
            }
            .pointerInput(map, unit, walk, cam) {
                if (cam != null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onInput(false)
                    focus.requestFocus()
                    val stick = down.type == PointerType.Touch && inStickHalf(down.position.x, size.width, hand)
                    var dragged = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if ((change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            dragged = true
                        }
                        if (stick && dragged) {
                            walk.path = emptyList()
                            walk.stick = Stick(down.position, change.position, KNOB_TRAVEL * unit)
                        }
                        change.consume()
                    }
                    walk.stick = null
                    if (!dragged) {
                        val origin = origin(walk.pos, view, unit, map)
                        val target = map.tileAt(
                            PixelPoint(
                                origin.x + (down.position.x / unit).toInt(),
                                origin.y + (down.position.y / unit).toInt(),
                            ),
                        )
                        // A plot next to the player acts, as the button would (D-603); anywhere else walks there.
                        val here = map.tileAt(walk.pos.toPoint())
                        val beside = abs(target.x - here.x) <= 1 && abs(target.y - here.y) <= 1 && target != here
                        // The butcher's coop or pen in reach: a tap opens its sheet (CTL-808).
                        val place = map.animalPlaceAt(target)
                        // CTL-992: a tap on another player (their feet, body or name tag) opens their card.
                        val tappedPlayer = playerTapped(others, map, target)
                        if (tappedPlayer != null) {
                            actions(WorldAction.OpenPlayerCard(tappedPlayer))
                        } else if (beside && (target in plotTiles || target in villagerTiles)) {
                            actions(WorldAction.UseAt(target))
                        } else if (place != null && reached == place.use) {
                            actions(WorldAction.OpenAnimals(place))
                        } else {
                            walk.walkTo(grid, target)
                        }
                    }
                }
            },
    ) {
        // Photo mode records the world, its filter, the frame and the stickers in one layer (CTL-953).
        Box(
            Modifier.fillMaxSize()
                .then(if (cam != null && photoLayer != null) Modifier.recordedIn(photoLayer) else Modifier),
        ) {
            Box(Modifier.fillMaxSize().photoColorMatrix(photo?.let { photoFilterMatrix(it.filter, it.season) })) {
                val effects = fxSprites(map, feedback.effects, feedback.now)
                // The shopkeeper behind an open counter (D-702), from their named look; a placeholder box without it.
                val keeperLooks = remember(atlas, clerks.map { it.look }) {
                    clerks.associate { clerk ->
                        clerk.look to atlas.prepare(
                            CharacterLook.named(atlas, clerk.look) ?: CharacterLook(listOf("look/${clerk.look}")),
                        )
                    }
                }
                // CTL-977c: your children wear atlas looks, prepared once like the keepers'.
                val childLooks = remember(atlas, childLookNames(children)) {
                    childLookNames(children).associateWith { name ->
                        atlas.prepare(CharacterLook.named(atlas, name) ?: CharacterLook(listOf("look/$name")))
                    }
                }
                val keeper = clerks.filter { !it.standing }.flatMapIndexed { index, clerk ->
                    characterSprites(
                        -2 - index,
                        clerk.name,
                        keeperLooks[clerk.look] ?: return@flatMapIndexed emptyList(),
                        CharacterPose.Idle,
                        CharacterFacing.Down,
                        clerk.at,
                    ) + listOfNotNull(
                        requestMark(atlas, clerk.villagerId in marks, clerk.at, REQUEST_MARK_ID_BASE - index),
                    )
                } + villagerActors(
                    map,
                    clerks.filter { it.standing },
                    keeperLooks,
                    firstId = -2 - clerks.size,
                    marks = marks.takeIf { REQUEST_MARK in atlas.sprites }.orEmpty(),
                    markFirstId = REQUEST_MARK_ID_BASE - clerks.size,
                )
                val folks =
                    neighbourActors(map, neighbours, atlas) + festivalVendorActors(vendors, atlas) +
                        jewelerActor(jewelerAt, atlas) + otherPlayerActors(otherPlayers, atlas)
                MapView(
                    map,
                    atlas,
                    focus = PixelPoint(focusAt.x.roundToInt(), focusAt.y.roundToInt()),
                    modifier = Modifier.fillMaxSize(),
                    unitPx = if (cam != null) drawUnit else null,
                    wet = wet,
                    actors =
                        player + keeper + folks + map.petActor(
                            pet,
                        ) + childActors(children, childLooks) + cropSprites(map, plots, atlas) +
                            rocks +
                            effects,
                    // A watered plot's soil turns wet (D-602, the wet terrain sheet).
                    wetTiles = plots.filter { it.stage == PlotStage.Watered }.map { it.tile }.toSet(),
                    // Tilled soil under each leased plot (CTL-706), under every actor.
                    decals = soilDecals(
                        map,
                        plots,
                        atlas,
                    ) + puddleDecals(map, fxSpots, atlas) + fixDecals(map, fixSpots, atlas),
                )
                val camera = origin(focusAt, view, drawUnit, map)
                // The other players' name tags (CTL-989, D-704), drawn only.
                PlayerTags(otherPlayers, camera, drawUnit)
                // The speech bubbles over you and the players on this map (CTL-991), drawn only.
                ChatBubbles(
                    chat.bubbles,
                    feet,
                    otherPlayers.associate { it.playerId to it.at },
                    atlas,
                    camera,
                    drawUnit,
                    chatFade,
                    onTap = { actions(WorldAction.OpenPlayerCard(it)) },
                )
                if (cam != null) {
                    SideEffect {
                        cam.originX = camera.x
                        cam.originY = camera.y
                        cam.drawUnit = drawUnit
                    }
                }
                // The photos inside the frames on your house's wall (CTL-955), drawn only.
                FramePhotosLayer(homeFrames, photoFiles, atlas, map, camera, drawUnit)
                // The little life above the map and the actors, drawn only (CTL-879), below the weather.
                ambient?.let { AmbientLayer(it, map, atlas, camera, drawUnit, feet) }
                // The weather above the actors, below the cursor and the HUD (CTL-813).
                fx?.let { WeatherFxLayer(it, fxSpots, map, atlas, camera, drawUnit) }
                val target = if (cam != null) null else inReach?.interactable?.rect ?: inReach?.door?.rect
                val ready = inReach?.blocked == null
                Canvas(Modifier.fillMaxSize()) {
                    if (cam == null && showsPlotOutlines(atlas)) plotOutlines(map, plots, camera, unit.toFloat())
                    if (target != null) cursor(target, ready, camera, unit.toFloat())
                }
                // Items and XP rise from just above the player's head (D-601).
                FloatStack(
                    feedback.floats.filter { it.float.overHead },
                    feedback.now,
                    Modifier.offset {
                        IntOffset((feet.x - camera.x) * drawUnit, (feet.y - PLAYER_H - camera.y) * drawUnit)
                    },
                )
                // The reaction's emote pops over their head for 1.5 s (D-701); nothing when the atlas lacks it.
                emote?.let { EmoteBubble(it, atlas, camera, drawUnit) }
                // The pose chosen in photo mode: the emote over the player's head, still (CTL-953).
                if (photo != null) PoseEmote(photo.pose, atlas, feet, camera, drawUnit)
                walk.stick?.let { stick ->
                    Canvas(Modifier.fillMaxSize()) {
                        joystick(stick.centre, stick.knob, unit.toFloat(), colors.panelFill, colors.buttonFill)
                    }
                }
            }
            // The frame and the stickers over the filtered world (CTL-953).
            if (photo != null && cam != null) PhotoShotOverlay(photo, cam, atlas, photoShotRect(view, unit), unit)
        }
    }
}

/**
 * Whether a touch at [x] (screen px, of [width]) takes the floating joystick: the left half, or the right half when
 * [leftHanded] (D-207).
 */
internal fun inStickHalf(x: Float, width: Int, leftHanded: Boolean): Boolean =
    if (leftHanded) x >= width / 2f else x < width / 2f

/** The joystick while a thumb holds it: [centre] where it landed, [knob] clamped to [travel] screen px from it. */
private class Stick(val centre: Offset, finger: Offset, travel: Float) {
    val direction: Offset
    val knob: Offset

    init {
        val delta = finger - centre
        val length = delta.getDistance()
        val clamped = if (length > travel) delta * (travel / length) else delta
        knob = centre + clamped
        direction = if (length < travel * DEAD_ZONE) Offset.Zero else clamped / travel
    }
}

/** The player's movement: [pos] (feet, map px), what moves it (keys, the joystick, a tapped [path]) and collision. */
private class WalkState(private val map: TiledMap, start: Offset) {
    var pos by mutableStateOf(start)
    var stick by mutableStateOf<Stick?>(null)
    var path by mutableStateOf(emptyList<Tile>())
    val keys = mutableStateSetOf<Key>()

    /** The way the character faces: the direction of the last move (the walk frames' row). */
    var facing by mutableStateOf(CharacterFacing.Down)

    /** 1 on foot; footCrossMinutes / bicycleCrossMinutes while riding a bicycle that isn't worn (CTL-1001). */
    var speedFactor = 1f

    private var tile = map.tileAt(start.toPoint())
    private var bumped: Tile? = null

    /** Something wants the player to move: a key held, the joystick, or a walk still under way. */
    val moving: Boolean get() = keys.isNotEmpty() || stick != null || path.isNotEmpty()

    fun walkTo(grid: CollisionGrid, target: Tile) {
        path = findPath(grid, tile, target).orEmpty()
    }

    private fun walkable(grid: CollisionGrid, t: Tile) = grid.isWalkable(t)

    fun step(dt: Float, grid: CollisionGrid, onAction: (WorldAction) -> Unit) {
        val before = pos
        move(dt, grid, onAction)
        // A walk that can't get on (something in the way) ends instead of pushing forever.
        if (pos == before && keys.isEmpty() && stick == null) path = emptyList()
    }

    private fun move(dt: Float, grid: CollisionGrid, onAction: (WorldAction) -> Unit) {
        val reach = SPEED * speedFactor * dt
        val keyDir = keyDirection()
        var dir = when {
            keyDir != Offset.Zero -> keyDir.also { path = emptyList() }
            stick != null -> stick!!.direction
            else -> Offset.Zero
        }
        if (dir == Offset.Zero && path.isNotEmpty()) {
            val next = path.first()
            val target = Offset(
                (next.x * map.tileWidth + map.tileWidth / 2).toFloat(),
                (next.y * map.tileHeight + map.tileHeight / 2).toFloat(),
            )
            val delta = target - pos
            if (delta.getDistance() <= reach && walkable(grid, next)) {
                if (delta != Offset.Zero) facing = facingOf(delta)
                pos = target
                path = path.drop(1)
                crossed(onAction)
                return
            }
            dir = delta / delta.getDistance().coerceAtLeast(0.001f)
        }
        if (dir == Offset.Zero) return
        facing = facingOf(dir)
        val length = dir.getDistance()
        val move = if (length > 1f) dir / length * reach else dir * reach
        tryMove(Offset(pos.x + move.x, pos.y), grid, onAction)
        tryMove(Offset(pos.x, pos.y + move.y), grid, onAction)
        crossed(onAction)
    }

    private fun tryMove(to: Offset, grid: CollisionGrid, onAction: (WorldAction) -> Unit) {
        val next = map.tileAt(to.toPoint())
        if (next == tile || walkable(grid, next)) {
            pos = to
            return
        }
        // Walking into a door goes through it, once per door.
        if (next != bumped && grid.doorAt(next) != null) {
            bumped = next
            path = emptyList()
            onAction(WorldAction.Bumped(next))
        }
    }

    private fun crossed(onAction: (WorldAction) -> Unit) {
        val now = map.tileAt(pos.toPoint())
        if (now != tile) {
            tile = now
            bumped = null
            onAction(WorldAction.Moved(now))
        }
    }

    private fun keyDirection(): Offset {
        var x = 0f
        var y = 0f
        if (Key.A in keys || Key.DirectionLeft in keys) x -= 1f
        if (Key.D in keys || Key.DirectionRight in keys) x += 1f
        if (Key.W in keys || Key.DirectionUp in keys) y -= 1f
        if (Key.S in keys || Key.DirectionDown in keys) y += 1f
        return Offset(x, y)
    }
}

private fun Offset.toPoint() = PixelPoint(x.toInt(), y.toInt())

/** The row a move in [dir] shows: its longer side, sideways on a tie (as [Facing.of] counts a diagonal step). */
internal fun facingOf(dir: Offset): CharacterFacing = when {
    abs(dir.x) >= abs(dir.y) -> if (dir.x > 0) CharacterFacing.Right else CharacterFacing.Left
    else -> if (dir.y > 0) CharacterFacing.Down else CharacterFacing.Up
}

private fun origin(pos: Offset, view: IntSize, unit: Int, map: TiledMap): PixelPoint = cameraOrigin(
    PixelPoint(pos.x.roundToInt(), pos.y.roundToInt()),
    ceil(view.width / unit.toFloat()).toInt(),
    ceil(view.height / unit.toFloat()).toInt(),
    map.pixelWidth,
    map.pixelHeight,
)

/** The map's node, which holds the keyboard focus (UI tests send keys to it). */
const val WORLD_TAG = "world-map"

/**
 * Whether one of the world's sheets is open (an [com.creativegrpcx.cutetownlife.core.designsystem.AdaptiveSheet]: a
 * bottom sheet in portrait, the side panel on the right in landscape). Landscape moves the hotbar out of its way.
 */
internal val WorldUiState.sheetOpen: Boolean
    get() = (today != null && goalsOpen) || seedPicker != null || market != null || store != null || stall != null ||
        eatery != null || coop != null || bank != null || phone != null || bag != null || traps != null ||
        travel != null || pass != null || cart != null || caveMouth != null || smelt != null || junkshop != null ||
        fund != null || projects != null || animals != null || jobs != null || board != null || gift != null ||
        fundBoard != null || townBoard != null || offices != null || chiefDesk != null

/** Walking speed, art px a second (4 tiles). A feel number, not a rule: the clock counts tiles, not seconds. */
private const val SPEED = 64f
private const val MAX_FRAME_MS = 100L
private const val DEAD_ZONE = 0.2f

/** Pinching rounds to a zoom step; this is the top of the range before it rounds to 3x. */
private const val PHOTO_ZOOM_TOP = 3.49f
private const val TOAST_TOP = 40

/** The first-find card sits this far under the toast, art px (CTL-946). */
private const val FIRST_FIND_BELOW = 24

/** Grandma Pilar's tip, art px above the bottom edge: the hotbar's height and a gap. */
private const val TIP_ABOVE_HOTBAR = 30

/** Where the money and stamina floats start, art px: under the wallet's and the bar's middle (D-601). */
private const val HUD_FLOAT_X = 24
private const val HUD_FLOAT_Y = 12

/**
 * The player's look until character creation (CTL-607): the atlas's named look "player" (characters-v1.json), or
 * these layers (the same) with an atlas from before v2, where they draw as a placeholder box.
 */
internal const val PLAYER_LOOK = "player"
internal val DEFAULT_PLAYER_LOOK = CharacterLook(
    listOf("body/5", "eyes/4", "clothes/pants-1", "clothes/basic-5", "clothes/shoes-3", "hair/wavy-0"),
)
private const val PLAYER_H = BOX_H

private val MOVE_KEYS = setOf(
    Key.W,
    Key.A,
    Key.S,
    Key.D,
    Key.DirectionUp,
    Key.DirectionDown,
    Key.DirectionLeft,
    Key.DirectionRight,
)
private val SLOT_KEYS = listOf(Key.One, Key.Two, Key.Three, Key.Four, Key.Five)

/** The bedtime question (D-206, CTL-876): Sleep, or Not yet. */
@Composable
internal fun SleepQuestion(question: LateSleepUi, onAction: (WorldAction) -> Unit) {
    ConfirmDialog(
        title = question.title,
        message = question.message,
        confirmLabel = "Sleep",
        onConfirm = { onAction(WorldAction.ConfirmLateSleep(sleep = true)) },
        onDismiss = { onAction(WorldAction.ConfirmLateSleep(sleep = false)) },
        dismissLabel = "Not yet",
        danger = false,
    )
}
