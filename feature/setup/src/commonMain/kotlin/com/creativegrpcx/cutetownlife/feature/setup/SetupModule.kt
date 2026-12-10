package com.creativegrpcx.cutetownlife.feature.setup

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

/** The setup screens' ViewModels; the creator's is one per slot. The app provides [SetupResources]. */
val setupModule: Module = module {
    viewModelOf(::TitleViewModel)
    viewModelOf(::SavesViewModel)
    viewModel { (slot: Int, joining: Boolean) -> CreateViewModel(slot, get(), get(), joining, getOrNull()) }
}
