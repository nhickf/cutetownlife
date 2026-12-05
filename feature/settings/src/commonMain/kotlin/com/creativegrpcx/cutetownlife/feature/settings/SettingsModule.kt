package com.creativegrpcx.cutetownlife.feature.settings

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The settings screen's ViewModel; its parameter is [SettingsKey.fromGame]. */
val settingsModule: Module = module {
    viewModel { (fromGame: Boolean) -> SettingsViewModel(get(), get(), get(), fromGame) }
}
