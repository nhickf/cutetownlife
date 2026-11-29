package com.creativegrpcx.cutetownlife

import androidx.compose.runtime.Composable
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
import com.creativegrpcx.cutetownlife.feature.setup.SavesKey
import com.creativegrpcx.cutetownlife.feature.setup.SavesRoute
import com.creativegrpcx.cutetownlife.feature.setup.TitleKey
import com.creativegrpcx.cutetownlife.feature.setup.TitleRoute
import com.creativegrpcx.cutetownlife.world.WorldKey
import com.creativegrpcx.cutetownlife.world.WorldPlaceholderRoute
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
            subclass(WorldKey::class, WorldKey.serializer())
        }
    }
}

/**
 * The app shell: the theme at [scale] and the back stack (title, saves, the world). Entering a world leaves only the
 * title under it, so Back from the world goes to the title. Going to the background autosaves the running game.
 */
@Composable
fun App(scale: PixelScale = PixelScale.Phone) {
    val game = koinInject<GameRepository>()
    val scope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { scope.launch { game.save() } }

    CuteTownTheme(scale = scale) {
        val backStack = rememberNavBackStack(navKeys, TitleKey)
        NavDisplay(
            backStack = backStack,
            onBack = {
                // Back out of the world saves the game, as Save and quit does.
                if (backStack.lastOrNull() is WorldKey) scope.launch { game.close() }
                backStack.removeLastOrNull()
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
                    )
                }
                entry<SavesKey> {
                    SavesRoute(onPlay = { backStack.enterWorld(it) }, onBack = { backStack.removeLastOrNull() })
                }
                entry<WorldKey> { key ->
                    WorldPlaceholderRoute(key, onLeave = { backStack.backToTitle() })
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
