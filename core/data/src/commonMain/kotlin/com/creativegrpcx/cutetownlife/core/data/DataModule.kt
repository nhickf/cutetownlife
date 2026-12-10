package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.saves.PhotoStore
import com.creativegrpcx.cutetownlife.core.saves.SaveLocation
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import com.creativegrpcx.cutetownlife.core.saves.SettingsStore
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * The repositories, one game for the app's life, and this device's settings (CTL-815). Needs a [SaveLocation] from
 * the platform module. A new world's seed comes from [Random] here, outside the engine; the game itself rolls only its
 * seeded stream.
 */
val dataModule: Module = module {
    single { SaveStore.forApp(get<SaveLocation>()) }
    single {
        DefaultGameRepository(
            store = get(),
            dispatcher = Dispatchers.IO.limitedParallelism(1),
            seeds = { Random.nextInt() },
        )
    } binds arrayOf(GameRepository::class, SavesRepository::class)
    single { SettingsStore.forApp(get<SaveLocation>()) }
    single<SettingsRepository> { DefaultSettingsRepository(get(), Dispatchers.IO.limitedParallelism(1)) }
    single { PhotoStore.forApp(get<SaveLocation>()) }
    single<PhotoRepository> { DefaultPhotoRepository(get(), Dispatchers.IO.limitedParallelism(1)) }
}
