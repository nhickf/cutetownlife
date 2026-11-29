package com.creativegrpcx.cutetownlife

import com.creativegrpcx.cutetownlife.core.data.dataModule
import com.creativegrpcx.cutetownlife.feature.setup.setupModule
import com.creativegrpcx.cutetownlife.world.worldModule
import org.koin.core.KoinApplication
import org.koin.core.context.startKoin
import org.koin.core.module.Module

/**
 * Starts Koin once per process (Android's Application, desktop's main, iOS's first MainViewController), never inside
 * a composable. [platform] provides what only the platform can make (the SaveLocation).
 */
fun initKoin(platform: Module, config: KoinApplication.() -> Unit = {}): KoinApplication = startKoin {
    config()
    modules(platform, dataModule, setupModule, worldModule)
}
