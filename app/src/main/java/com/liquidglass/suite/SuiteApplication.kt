package com.liquidglass.suite

import android.app.Application
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.launcher.HomePrefs
import com.liquidglass.suite.launcher.LayoutStore
import com.liquidglass.suite.lockscreen.LockPrefs

/** Loads the saved settings before any activity or service needs them. */
class SuiteApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        IslandPrefs.init(this)
        HomePrefs.init(this)
        LayoutStore.init(this)
        LockPrefs.init(this)
    }
}
