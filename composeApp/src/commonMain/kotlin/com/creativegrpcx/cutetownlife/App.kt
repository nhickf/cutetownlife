package com.creativegrpcx.cutetownlife

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.data.RunningGame
import com.creativegrpcx.cutetownlife.core.data.SettingsRepository
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
import com.creativegrpcx.cutetownlife.core.designsystem.ThemeMode
import com.creativegrpcx.cutetownlife.core.model.DeviceSettings
import com.creativegrpcx.cutetownlife.core.model.UiScale
import com.creativegrpcx.cutetownlife.feature.play.HostSetupKey
import com.creativegrpcx.cutetownlife.feature.play.HostSetupRoute
import com.creativegrpcx.cutetownlife.feature.play.HostingKey
import com.creativegrpcx.cutetownlife.feature.play.HostingRoute
import com.creativegrpcx.cutetownlife.feature.play.JoinKey
import com.creativegrpcx.cutetownlife.feature.play.JoinRoute
import com.creativegrpcx.cutetownlife.feature.play.PlayTogetherKey
import com.creativegrpcx.cutetownlife.feature.play.PlayTogetherRoute
import com.creativegrpcx.cutetownlife.feature.settings.SettingsKey
import com.creativegrpcx.cutetownlife.feature.settings.SettingsRoute
import com.creativegrpcx.cutetownlife.feature.setup.CreateKey
import com.creativegrpcx.cutetownlife.feature.setup.CreateRoute
import com.creativegrpcx.cutetownlife.feature.setup.SavesKey
import com.creativegrpcx.cutetownlife.feature.setup.SavesRoute
import com.creativegrpcx.cutetownlife.feature.setup.TitleKey
import com.creativegrpcx.cutetownlife.feature.setup.TitleRoute
import com.creativegrpcx.cutetownlife.feature.world.WorldKey
import com.creativegrpcx.cutetownlife.feature.world.WorldRoute
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic
import org.koin.compose.koinInject

/** Every navigation key, so the back stack saves and restores on every platform. */
private val navKeys = SavedStateConfiguration {
    serializersModule = SerializersModule {
        polymorphic(NavKey::class) {
            subclass(TitleKey::class, TitleKey.serializer())
            subclass(SavesKey::class, SavesKey.serializer())
            subclass(CreateKey::class, CreateKey.serializer())
            subclass(WorldKey::class, WorldKey.serializer())
            subclass(SettingsKey::class, SettingsKey.serializer())
            subclass(PlayTogetherKey::class, PlayTogetherKey.serializer())
            subclass(HostSetupKey::class, HostSetupKey.serializer())
            subclass(HostingKey::class, HostingKey.serializer())
            subclass(JoinKey::class, JoinKey.serializer())
        }
    }
}

/**
 * The app shell: the theme at the scale the device settings ask for ([pixelScale]) and the back stack (title, saves,
 * character creation, the world, settings). Entering a world leaves only the title under it; in the world, Back opens
 * the pause menu (CTL-814), whose Save and quit goes to the title and whose Settings opens over it (CTL-815).
 * Going to the background autosaves the running game. [windowHeight] is the desktop window's height (null on phones
 * and tablets): Settings shows the desktop window's rows then. [onQuit] (desktop) closes the app: the pause menu's
 * Quit to desktop, after it saved.
 */
@Composable
fun App(windowHeight: Dp? = null, onQuit: (() -> Unit)? = null) {
    val game = koinInject<GameRepository>()
    val settingsRepository = koinInject<SettingsRepository>()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { scope.launch { game.save() } }

    // High contrast (CTL-818) wins over the time of day; the world draws its own tint (day, dusk, typhoon) either way.
    CuteTownTheme(
        mode = ThemeMode.of(timeOfDay = ThemeMode.Light, highContrast = settings.highContrast),
        scale = settings.pixelScale(windowHeight),
    ) {
        val backStack = rememberNavBackStack(navKeys, TitleKey)
        // The system Back in the world is the pause menu's Esc (CTL-814): the world handles it, nothing is popped.
        val worldBack = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
        // The title's notice after the host stopped the game (CTL-989): shown once, then cleared.
        var titleNotice by rememberSaveable { mutableStateOf<String?>(null) }
        NavDisplay(
            backStack = backStack,
            onBack = {
                if (backStack.lastOrNull() is WorldKey) worldBack.tryEmit(Unit) else backStack.removeLastOrNull()
            },
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator(),
                rememberViewModelStoreNavEntryDecorator(),
            ),
            entryProvider = entryProvider {
                entry<TitleKey> {
                    TitleRoute(
                        version = AppVersion.NAME,
                        onPlay = { backStack.enterWorld(it) },
                        onSaves = { backStack.add(SavesKey) },
                        onCreate = { backStack.add(CreateKey(it)) },
                        onSettings = { backStack.add(SettingsKey()) },
                        onPlayTogether = { backStack.add(PlayTogetherKey) },
                        notice = titleNotice,
                        onNoticeShown = { titleNotice = null },
                    )
                }
                entry<SavesKey> {
                    SavesRoute(
                        onPlay = { backStack.enterWorld(it) },
                        onCreate = { backStack.add(CreateKey(it)) },
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<CreateKey> { key ->
                    CreateRoute(
                        key,
                        onPlay = { if (key.forHosting) backStack.backToHostSetup(it) else backStack.enterWorld(it) },
                        onBack = { backStack.removeLastOrNull() },
                        // A joined world's first visit: back to the Join screen, which goes on (CTL-988).
                        onJoined = { backStack.removeLastOrNull() },
                    )
                }
                entry<PlayTogetherKey> {
                    PlayTogetherRoute(
                        version = AppVersion.NAME,
                        onHost = { backStack.add(HostSetupKey()) },
                        onJoin = { backStack.add(JoinKey) },
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<HostSetupKey> { key ->
                    HostSetupRoute(
                        key,
                        onCreateWorld = { backStack.add(CreateKey(it, forHosting = true)) },
                        // Settings' World tab acts on the world the host setup opened (CTL-817 / CTL-960).
                        onWorldRules = { backStack.add(SettingsKey(fromGame = true)) },
                        onHosting = { backStack.startHosting(it) },
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
                entry<HostingKey> { key ->
                    HostingRoute(
                        key,
                        // The session keeps running; the hosting screen stays under the world.
                        onPlay = { backStack.add(WorldKey(it)) },
                        onTitle = { backStack.backToTitle() },
                    )
                }
                entry<JoinKey> {
                    JoinRoute(
                        onBack = { backStack.removeLastOrNull() },
                        onMakeCharacter = { backStack.add(CreateKey(RunningGame.SERVER_SLOT, forJoining = true)) },
                        onWorld = { backStack.enterWorld(it) },
                    )
                }
                entry<WorldKey> { key ->
                    WorldRoute(
                        key,
                        onLeave = { backStack.backToTitle() },
                        onHostStopped = { host ->
                            titleNotice = "$host stopped hosting."
                            backStack.backToTitle()
                        },
                        onQuitToDesktop = onQuit,
                        backPresses = worldBack,
                        onOpenSettings = { backStack.add(SettingsKey(fromGame = true)) },
                        // CTL-992: the pause menu's Host screen; the hosting screen stays under the world.
                        onOpenHostScreen = { backStack.toHostScreen(key.slot) },
                        leftHanded = settings.leftHanded,
                    )
                }
                entry<SettingsKey> { key ->
                    SettingsRoute(
                        key,
                        version = AppVersion.NAME,
                        desktop = windowHeight != null,
                        onBack = { backStack.removeLastOrNull() },
                    )
                }
            },
        )
    }
}

/**
 * The pixel scale [DeviceSettings] ask for (D-207). Phones and tablets: 2 dp per art px, 3 with Large text. The
 * desktop window ([windowHeight]): Auto is max(2, floor(height / 270)); a fixed scale never goes above what the
 * window fits.
 */
internal fun DeviceSettings.pixelScale(windowHeight: Dp?): PixelScale {
    if (windowHeight == null) return if (largeText) PixelScale(LARGE_DP_PER_ART_PX) else PixelScale.Phone
    val auto = PixelScale.desktop(windowHeight)
    val fixed = uiScale.dpPerArtPx ?: return auto
    return PixelScale(minOf(fixed, UiScale.auto(windowHeight.value.toInt())))
}

/** Large text: the next whole scale, 3 dp per art px (D-207: never a fractional size). */
private const val LARGE_DP_PER_ART_PX = 3

private fun NavBackStack<NavKey>.enterWorld(slot: Int) {
    backToTitle()
    add(WorldKey(slot))
}

/** Back from character creation to the host setup, with the new world in [slot] picked (CTL-986). */
private fun NavBackStack<NavKey>.backToHostSetup(slot: Int) {
    removeLastOrNull()
    val setup = indexOfLast { it is HostSetupKey }
    if (setup < 0) {
        add(HostSetupKey(slot))
        return
    }
    while (size > setup) removeAt(lastIndex)
    add(HostSetupKey(slot))
}

/** Back to the hosting screen under the world (CTL-992), or to a new one over the title when it isn't there. */
private fun NavBackStack<NavKey>.toHostScreen(slot: Int) {
    val hosting = indexOfLast { it is HostingKey }
    if (hosting < 0) {
        startHosting(slot)
        return
    }
    while (size > hosting + 1) removeAt(lastIndex)
}

/** From the host setup to the hosting screen: only the title stays under it (CTL-986). */
private fun NavBackStack<NavKey>.startHosting(slot: Int) {
    backToTitle()
    add(HostingKey(slot))
}

private fun NavBackStack<NavKey>.backToTitle() {
    while (size > 1) removeAt(lastIndex)
    if (firstOrNull() != TitleKey) {
        clear()
        add(TitleKey)
    }
}
