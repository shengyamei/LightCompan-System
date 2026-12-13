package org.csu.lightcompanion.app

import android.app.Application
import org.csu.lightcompanion.app.data.ApiClient
import org.csu.lightcompanion.app.data.Store
import org.csu.lightcompanion.app.notify.Notifier
import org.csu.lightcompanion.app.notify.PlanCache
import org.csu.lightcompanion.app.notify.ReminderScheduler

class LightCompanApp : Application() {

    override fun onCreate() {
        super.onCreate()
        val store = Store(this)
        ApiClient.baseUrl = store.baseUrl
        ApiClient.token = store.token
        Notifier.ensureChannel(this)
        ReminderScheduler.reschedule(this, PlanCache.load(this))
    }
}