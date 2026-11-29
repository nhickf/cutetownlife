package com.creativegrpcx.cutetownlife

import android.app.Application
import com.creativegrpcx.cutetownlife.core.saves.SaveLocation
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

/** Starts Koin once per process, before any activity. */
class CuteTownApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        initKoin(module { single { SaveLocation(androidContext()) } }) {
            androidContext(this@CuteTownApplication)
        }
    }
}
