package com.creativegrpcx.cutetownlife.feature.world

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTown
import com.creativegrpcx.cutetownlife.core.designsystem.PixelButton
import com.creativegrpcx.cutetownlife.core.designsystem.PixelPanel
import com.creativegrpcx.cutetownlife.core.designsystem.PixelText
import com.creativegrpcx.cutetownlife.core.designsystem.Primitives
import com.creativegrpcx.cutetownlife.core.designsystem.Spacing
import com.creativegrpcx.cutetownlife.core.designsystem.ToastHost
import com.creativegrpcx.cutetownlife.core.designsystem.ToastState
import com.creativegrpcx.cutetownlife.core.render.Atlas
import com.creativegrpcx.cutetownlife.core.render.CollisionGrid
import com.creativegrpcx.cutetownlife.core.render.MapSprite
import com.creativegrpcx.cutetownlife.core.render.MapView
import com.creativegrpcx.cutetownlife.core.render.PixelPoint
import com.creativegrpcx.cutetownlife.core.render.PixelRect
import com.creativegrpcx.cutetownlife.core.render.Tile
import com.creativegrpcx.cutetownlife.core.render.TiledMap
import com.creativegrpcx.cutetownlife.core.render.cameraOrigin
import com.creativegrpcx.cutetownlife.core.sim.WakeChoice
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The world of [key]'s slot; [onLeave] goes back to the title once the game is saved and closed. */
@Composable
fun WorldRoute(key: WorldKey, onLeave: () -> Unit) {
    val viewModel: WorldViewModel = koinViewModel(key = "world-${key.slot}") { parametersOf(key.slot) }
    val resources = koinInject<WorldResources>()
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.left) { if (state.left) onLeave() }
    WorldScreen(state, viewModel::onAction, loadAtlas = { Atlas.load(read = { resources.read(it) }) })
}

/**
 * The world screen (D-103): the map with the player, and the HUD anchored to the corners 4 art px inside the safe
 * area. Touch: a floating joystick where the thumb lands in the left half, a tap on the ground walks there. Desktop:
 * WASD or the arrows, a click walks there, E acts, 1-5 and B pick a slot, Esc closes the seed picker or saves and
 * quits (the pause menu comes later). A tap or click on a plot next to the player acts on it (D-603).
 */
@Composable
fun WorldScreen(
    state: WorldUiState,
    onAction: (WorldAction) -> Unit,
    loadAtlas: suspend () -> Atlas = { Atlas.Placeholder },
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
    val overlay = state.night != null || state.wake != null
    // A haggler waits for an answer: walking waits too (CTL-604).
    val haggling = state.haggle != null && !overlay
    // While the talk box is open the joystick, hotbar and context button hide; the HUD stays (D-701).
    val talking = state.talk != null && !overlay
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

    BoxWithConstraints(Modifier.fillMaxSize().background(Primitives.Leaf500)) {
        val map = state.map
        val arrival = state.arrival
        if (map != null && arrival != null && arrival.mapId == map.id) {
            Walker(
                map = map,
                atlas = atlas,
                arrival = arrival,
                frozen = overlay || talking || haggling,
                onAction = onAction,
                onInput = { keyboard = it },
                wet = state.hud?.weather == WeatherIcon.Rain,
                plots = state.plots,
                inReach = state.inReach,
                feedback = feedback,
                sheetOpen = state.seedPicker != null || state.market != null || state.store != null ||
                    state.stall != null || talking || haggling,
                clerk = state.clerk,
            )
        }
        val portrait = maxHeight > maxWidth
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(scale.dp(Spacing.Space1))) {
            val hud = state.hud
            when {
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
                    HudClock(hud, Modifier.align(Alignment.TopStart))
                    Column(Modifier.align(Alignment.TopEnd), horizontalAlignment = Alignment.End) {
                        HudStatus(hud, { onAction(WorldAction.ShowStamina) })
                        // Money and stamina costs rise from under the wallet and the bar (D-601).
                        FloatStack(
                            feedback.floats.filterNot { it.float.overHead },
                            feedback.now,
                            Modifier.padding(end = scale.dp(HUD_FLOAT_X)).offset(y = scale.dp(HUD_FLOAT_Y)),
                        )
                        PhoneButton(
                            keyHint = keyboard,
                            onClick = { onAction(WorldAction.OpenPhone) },
                            modifier = Modifier.padding(top = scale.dp(Spacing.Space1)),
                        )
                    }
                    ToastHost(toasts, Modifier.align(Alignment.TopCenter).padding(top = scale.dp(TOAST_TOP)))
                    val talk = state.talk
                    if (talking && talk != null) {
                        TalkBox(
                            talk,
                            onShop = { onAction(WorldAction.Shop) },
                            onBye = { onAction(WorldAction.CloseSheet) },
                            modifier = Modifier.align(Alignment.BottomCenter),
                        )
                    } else {
                        // Portrait phones: the hotbar sits in a row above the joystick and the context button.
                        Hotbar(
                            slots = state.hotbar,
                            held = state.held,
                            keyHints = keyboard,
                            onHold = { onAction(WorldAction.Hold(it)) },
                            onBag = { onAction(WorldAction.OpenBag) },
                            modifier = Modifier.align(Alignment.BottomCenter).padding(
                                bottom = if (portrait) scale.dp(CONTEXT_BUTTON + Spacing.Space2) else scale.dp(0),
                            ),
                        )
                        ContextButton(
                            inReach = state.inReach,
                            held = state.hotbar[state.held].short,
                            atlas = atlas,
                            keyHint = keyboard,
                            onClick = { onAction(WorldAction.Use) },
                            modifier = Modifier.align(Alignment.BottomEnd),
                        )
                        state.inReach?.takeIf { it.blocked == null }?.cost?.let { cost ->
                            PixelText(
                                cost,
                                Modifier.align(Alignment.BottomEnd)
                                    .padding(bottom = scale.dp(CONTEXT_BUTTON + Spacing.Space1)),
                                style = CuteTown.type.label,
                                outline = CuteTown.colors.textOnButtonOutline,
                                color = CuteTown.colors.textOnButton,
                            )
                        }
                    }
                }
            }
            state.night?.let {
                NightCardPanel(it, { onAction(WorldAction.DismissNight) }, Modifier.align(Alignment.Center))
            }
            if (state.night == null) {
                state.wake?.let {
                    WakePanel(it, { c -> onAction(WorldAction.ChooseWake(c)) }, Modifier.align(Alignment.Center))
                }
            }
        }
        // The sheet places itself on the whole screen and pads for the system bars (D-104).
        if (!overlay) {
            state.seedPicker?.let { picker ->
                SeedPickerSheet(
                    picker,
                    onPlant = { onAction(WorldAction.PlantSeed(it)) },
                    onDismiss = { onAction(WorldAction.CloseSheet) },
                )
            }
            state.market?.let { MarketSheetView(it, onAction) }
            state.store?.let { StoreSheetView(it, onAction) }
            state.stall?.let { StallSheetView(it, onAction) }
            state.haggle?.let { haggle ->
                Box(Modifier.fillMaxSize().safeDrawingPadding(), contentAlignment = Alignment.Center) {
                    HagglePrompt(haggle, { onAction(WorldAction.AnswerHaggle(it)) })
                }
            }
        }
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
    sheetOpen: Boolean,
    clerk: ClerkUi?,
) {
    val grid = remember(map) { CollisionGrid.of(map) }
    val density = LocalDensity.current
    val unit = CuteTown.scale.px(density).roundToInt().coerceAtLeast(1)
    val colors = CuteTown.colors
    val walk = remember(arrival) { WalkState(map, Offset(arrival.at.x.toFloat(), arrival.at.y.toFloat())) }
    var view by remember { mutableStateOf(IntSize.Zero) }
    val focus = remember { FocusRequester() }
    val actions by rememberUpdatedState(onAction)
    val isFrozen by rememberUpdatedState(frozen)
    val isSheetOpen by rememberUpdatedState(sheetOpen)
    val plotTiles by rememberUpdatedState(plots.map { it.tile }.toSet())
    // Planted tiles block walking (D-1003's note).
    walk.blocked = plots.filter { it.planted }.map { it.tile }.toSet()

    // The keys come back to the map when a card or dialog closes (its button took the focus).
    LaunchedEffect(frozen) { if (!frozen) focus.requestFocus() }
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
    val player = MapSprite(
        id = -1,
        name = "player",
        sprite = PLAYER_SPRITE,
        rect = PixelRect(feet.x - PLAYER_W / 2, feet.y - PLAYER_H, PLAYER_W, PLAYER_H),
    )
    Box(
        Modifier
            .fillMaxSize()
            .testTag(WORLD_TAG)
            .onSizeChanged { view = it }
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                val key = event.key
                when (event.type) {
                    KeyEventType.KeyDown -> {
                        onInput(true)
                        when (key) {
                            in MOVE_KEYS -> walk.keys += key
                            Key.E, Key.Enter, Key.Spacebar -> actions(WorldAction.Use)
                            Key.B -> actions(WorldAction.OpenBag)
                            Key.Tab -> actions(WorldAction.OpenPhone)
                            Key.Escape -> actions(if (isSheetOpen) WorldAction.CloseSheet else WorldAction.Quit)
                            in SLOT_KEYS -> actions(WorldAction.Hold(SLOT_KEYS.indexOf(key)))
                            else -> return@onKeyEvent false
                        }
                        true
                    }

                    KeyEventType.KeyUp -> walk.keys.remove(key)

                    else -> false
                }
            }
            .pointerInput(map, unit) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    onInput(false)
                    focus.requestFocus()
                    val stick = down.type == PointerType.Touch && down.position.x < size.width / 2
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
                        if (beside &&
                            target in plotTiles
                        ) {
                            actions(WorldAction.UseAt(target))
                        } else {
                            walk.walkTo(grid, target)
                        }
                    }
                }
            },
    ) {
        val effects = fxSprites(map, feedback.effects, feedback.now)
        // The shopkeeper behind an open counter (D-702), a placeholder box until the characters are in the atlas.
        val keeper = clerk?.let {
            MapSprite(-2, it.name, it.sprite, PixelRect(it.at.x - PLAYER_W / 2, it.at.y - PLAYER_H, PLAYER_W, PLAYER_H))
        }
        MapView(
            map,
            atlas,
            focus = feet,
            modifier = Modifier.fillMaxSize(),
            wet = wet,
            actors = listOfNotNull(player, keeper) + cropSprites(map, plots) + effects,
            // A watered plot's soil turns wet (D-602, the wet terrain sheet).
            wetTiles = plots.filter { it.stage == PlotStage.Watered }.map { it.tile }.toSet(),
        )
        val camera = origin(walk.pos, view, unit, map)
        val target = inReach?.interactable?.rect ?: inReach?.door?.rect
        val ready = inReach?.blocked == null
        Canvas(Modifier.fillMaxSize()) {
            if (TILLED_SOIL !in atlas.sprites) plotOutlines(map, plots, camera, unit.toFloat())
            if (target != null) cursor(target, ready, camera, unit.toFloat())
        }
        // Items and XP rise from just above the player's head (D-601).
        FloatStack(
            feedback.floats.filter { it.float.overHead },
            feedback.now,
            Modifier.offset {
                IntOffset((feet.x - camera.x) * unit, (feet.y - PLAYER_H - camera.y) * unit)
            },
        )
        walk.stick?.let { stick ->
            Canvas(Modifier.fillMaxSize()) {
                joystick(stick.centre, stick.knob, unit.toFloat(), colors.panelFill, colors.buttonFill)
            }
        }
    }
}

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

    /** Tiles the map lets through but the farm doesn't: planted plots. */
    var blocked: Set<Tile> = emptySet()
    private var tile = map.tileAt(start.toPoint())
    private var bumped: Tile? = null

    /** Something wants the player to move: a key held, the joystick, or a walk still under way. */
    val moving: Boolean get() = keys.isNotEmpty() || stick != null || path.isNotEmpty()

    fun walkTo(grid: CollisionGrid, target: Tile) {
        path = findPath(grid, tile, target, blocked).orEmpty()
    }

    private fun walkable(grid: CollisionGrid, t: Tile) = grid.isWalkable(t) && t !in blocked

    fun step(dt: Float, grid: CollisionGrid, onAction: (WorldAction) -> Unit) {
        val before = pos
        move(dt, grid, onAction)
        // A walk that can't get on (something in the way) ends instead of pushing forever.
        if (pos == before && keys.isEmpty() && stick == null) path = emptyList()
    }

    private fun move(dt: Float, grid: CollisionGrid, onAction: (WorldAction) -> Unit) {
        val reach = SPEED * dt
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
                pos = target
                path = path.drop(1)
                crossed(onAction)
                return
            }
            dir = delta / delta.getDistance().coerceAtLeast(0.001f)
        }
        if (dir == Offset.Zero) return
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

private fun origin(pos: Offset, view: IntSize, unit: Int, map: TiledMap): PixelPoint = cameraOrigin(
    PixelPoint(pos.x.roundToInt(), pos.y.roundToInt()),
    ceil(view.width / unit.toFloat()).toInt(),
    ceil(view.height / unit.toFloat()).toInt(),
    map.pixelWidth,
    map.pixelHeight,
)

/** The placeholder night card: the night's totals, then on to the morning. */
@Composable
private fun NightCardPanel(card: NightCard, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    PixelPanel(modifier.widthIn(max = scale.dp(CARD_WIDTH)), padding = Spacing.Space3) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space1))) {
            PixelText(card.title, style = CuteTown.type.title)
            card.lines.forEach { PixelText(it) }
            PixelButton("Good morning", onDismiss, Modifier.padding(top = scale.dp(Spacing.Space1)))
        }
    }
}

/** The wake choice after passing out (a simple dialog until sprint 7): the healer or rest. */
@Composable
private fun WakePanel(wake: WakeUi, onChoose: (WakeChoice) -> Unit, modifier: Modifier = Modifier) {
    val scale = CuteTown.scale
    PixelPanel(modifier.widthIn(max = scale.dp(CARD_WIDTH)), padding = Spacing.Space3) {
        Column(verticalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
            PixelText("You passed out", style = CuteTown.type.title)
            PixelText("Someone carried you home. How do you want to wake up?", color = CuteTown.colors.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(scale.dp(Spacing.Space2))) {
                PixelButton("Healer ${wake.healerFee}", { onChoose(WakeChoice.HEALER) }, Modifier.weight(1f))
                PixelButton("Rest", { onChoose(WakeChoice.REST) }, Modifier.weight(1f))
            }
            PixelText(
                "Healer: wake with ${wake.healerStamina} stamina. Rest: free, wake with ${wake.restStamina}.",
                style = CuteTown.type.label,
                color = CuteTown.colors.textSecondary,
            )
        }
    }
}

/** The map's node, which holds the keyboard focus (UI tests send keys to it). */
const val WORLD_TAG = "world-map"

/** Walking speed, art px a second (4 tiles). A feel number, not a rule: the clock counts tiles, not seconds. */
private const val SPEED = 64f
private const val MAX_FRAME_MS = 100L
private const val DEAD_ZONE = 0.2f
private const val TOAST_TOP = 40
private const val CARD_WIDTH = 200

/** Where the money and stamina floats start, art px: under the wallet's and the bar's middle (D-601). */
private const val HUD_FLOAT_X = 24
private const val HUD_FLOAT_Y = 12

/** Tilled soil in the atlas (not yet): until then empty plots show as outlines. */
private const val TILLED_SOIL = "soil/tilled"

/** The player until the characters are in the atlas (CTL-601): a placeholder box. */
private const val PLAYER_SPRITE = "character/player"
private const val PLAYER_W = 12
private const val PLAYER_H = 18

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
