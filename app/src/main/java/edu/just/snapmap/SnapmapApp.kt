package edu.just.snapmap

import android.app.Application
import edu.just.snapmap.di.AppContainer
import org.maplibre.android.MapLibre

class SnapmapApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        container = AppContainer(this)
    }
}
