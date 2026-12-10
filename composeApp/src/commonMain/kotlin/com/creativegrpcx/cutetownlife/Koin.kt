package com.creativegrpcx.cutetownlife

import com.creativegrpcx.cutetownlife.core.data.GameVersion
import com.creativegrpcx.cutetownlife.core.data.dataModule
import com.creativegrpcx.cutetownlife.feature.play.PlayResources
import com.creativegrpcx.cutetownlife.feature.play.playModule
import com.creativegrpcx.cutetownlife.feature.settings.settingsModule
import com.creativegrpcx.cutetownlife.feature.setup.SetupResources
import com.creativegrpcx.cutetownlife.feature.setup.setupModule
import com.creativegrpcx.cutetownlife.feature.world.WorldResources
import com.creativegrpcx.cutetownlife.feature.world.worldModule
import com.creativegrpcx.cutetownlife.resources.Res
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module

/** What only the app has: its resources (the maps copied in at build time, the fetched atlas) and its version. */
val appModule: Module = module {
    single<WorldResources> { WorldResources { Res.readBytes(it) } }
    single<PlayResources> { PlayResources { Res.readBytes(it) } }
    single<SetupResources> { SetupResources { Res.readBytes(it) } }
    // CTL-985: the version a multiplayer hello says.
    single { GameVersion(AppVersion.NAME) }
}

/**
 * Starts Koin once per process (Android's Application, desktop's main, iOS's first MainViewController), never inside
 * a composable. [platform] provides what only the platform can make (the SaveLocation).
 */
fun initKoin(platform: Module, config: KoinApplication.() -> Unit = {}): KoinApplication = startKoin {
    config()
    modules(platform, appModule, dataModule, setupModule, worldModule, settingsModule, playModule)
}
