package com.creativegrpcx.cutetownlife.feature.world

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

/** The world screen's ViewModel, one per slot. The app provides [WorldResources]. */
val worldModule: Module = module {
    viewModel { (slot: Int) -> WorldViewModel(slot, get(), get(), get(), get(), getOrNull()) }
}
