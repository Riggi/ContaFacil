package com.upiicsa.contafacil

import android.app.Application
import com.upiicsa.contafacil.di.AppContainer

class ContaFacilApplication : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)

        if (container.cloudSyncConfig.isConfigured) {
            container.cloudSyncScheduler.schedulePeriodicSync()
        }
    }
}
