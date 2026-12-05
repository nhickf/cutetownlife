package com.creativegrpcx.cutetownlife

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.serialization.SavedStateConfiguration
import com.creativegrpcx.cutetownlife.core.data.GameRepository
import com.creativegrpcx.cutetownlife.core.designsystem.CuteTownTheme
import com.creativegrpcx.cutetownlife.core.designsystem.PixelScale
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
        }
    }
}

/**
 * The app shell: the theme at [scale] and the back stack (title, saves, character creation, the world). Entering a
 * world leaves only the title under it; in the world, Back opens the pause menu (CTL-814), whose Save and quit goes
 * to the title. Going to the background autosaves the running game. [onQuit] (desktop) closes the app: the pause
 * menu's Quit to desktop, after it saved.
 */
@Composable
fun App(scale: PixelScale = PixelScale.Phone, onQuit: (() -> Unit)? = null) {
    val game = koinInject<GameRepository>()
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { scope.launch { game.save() } }

    CuteTownTheme(scale = scale) {
        val backStack = rememberNavBackStack(navKeys, TitleKey)
        // The system Back in the world is the pause menu's Esc (CTL-814): the world handles it, nothing is popped.
        val worldBack = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }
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
                    CreateRoute(key, onPlay = { backStack.enterWorld(it) }, onBack = { backStack.removeLastOrNull() })
                }
                entry<WorldKey> { key ->
                    WorldRoute(
                        key,
                        onLeave = { backStack.backToTitle() },
                        onQuitToDesktop = onQuit,
                        backPresses = worldBack,
                    )
                }
            },
        )
    }
}

private fun NavBackStack<NavKey>.enterWorld(slot: Int) {
    backToTitle()
    add(WorldKey(slot))
}

private fun NavBackStack<NavKey>.backToTitle() {
    while (size > 1) removeAt(lastIndex)
    if (firstOrNull() != TitleKey) {
        clear()
        add(TitleKey)
    }
}
