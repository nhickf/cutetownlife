package com.creativegrpcx.cutetownlife.core.data

import com.creativegrpcx.cutetownlife.core.saves.SaveLocation
import com.creativegrpcx.cutetownlife.core.saves.SaveStore
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.module.Module
import org.koin.dsl.binds
import org.koin.dsl.module

/**
 * The repositories, one game for the app's life. Needs a [SaveLocation] from the platform module. A new world's seed
 * comes from [Random] here, outside the engine; the game itself rolls only its seeded stream.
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
}
