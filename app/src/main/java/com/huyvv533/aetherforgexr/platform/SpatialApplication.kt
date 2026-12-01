package com.huyvv533.aetherforgexr.platform

import android.app.Application
import com.pico.spatial.ui.foundation.dsl.launch
import com.huyvv533.aetherforgexr.mainApp

class SpatialApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        launch(::mainApp)
    }
}
