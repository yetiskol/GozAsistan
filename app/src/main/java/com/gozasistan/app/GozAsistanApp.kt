package com.gozasistan.app

import android.app.Application
import com.gozasistan.app.core.Haptics
import com.gozasistan.app.core.Prefs
import com.gozasistan.app.core.Speaker
import com.gozasistan.app.feature.messages.Notifications

class GozAsistanApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Haptics.init(this)
        Speaker.init(this)
        Notifications.createChannel(this)
    }
}
