package com.liquidglass.suite

import android.app.Application
import com.liquidglass.suite.dynamicbar.IslandPrefs
import com.liquidglass.suite.launcher.HomePrefs
import com.liquidglass.suite.launcher.LayoutStore
import com.liquidglass.suite.lockscreen.Clutter
import com.liquidglass.suite.lockscreen.LockPrefs
import com.liquidglass.suite.lockscreen.LockStyle
import com.liquidglass.suite.notify.NotifyPrefs
import com.liquidglass.suite.notify.SummaryStore
import com.liquidglass.suite.standby.StandByPrefs
import com.liquidglass.suite.ui.ControlCenterPrefs
import com.liquidglass.suite.ui.GlassPrefs
import com.liquidglass.suite.ui.UiPrefs
import com.liquidglass.suite.weather.WeatherRepo

/** Loads the saved settings before any activity or service needs them. */
class SuiteApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        CrashShield.install(this)
        IslandPrefs.init(this)
        com.liquidglass.suite.dynamicbar.GameMode.init(this)
        com.liquidglass.suite.ui.Onboarding.init(this)
        HomePrefs.init(this)
        LayoutStore.init(this)
        LockPrefs.init(this)
        StandByPrefs.init(this)
        NotifyPrefs.init(this)
        com.liquidglass.suite.notify.SmartPrefs.init(this)
        com.liquidglass.suite.notify.NoticeHistory.load(this)
        GlassPrefs.init(this)
        UiPrefs.init(this)
        ControlCenterPrefs.init(this)
        LockStyle.init(this)
        Clutter.init(this)
        WeatherRepo.init(this)
        SummaryStore.load(this)
    }
}
