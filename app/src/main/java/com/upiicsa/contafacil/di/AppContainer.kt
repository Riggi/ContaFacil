package com.upiicsa.contafacil.di

import android.content.Context
import com.upiicsa.contafacil.data.cloud.CloudSyncConfig
import com.upiicsa.contafacil.data.cloud.CloudSyncDataSource
import com.upiicsa.contafacil.data.cloud.CloudSyncScheduler
import com.upiicsa.contafacil.data.cloud.HttpCloudSyncDataSource
import com.upiicsa.contafacil.data.cloud.WorkManagerCloudSyncScheduler
import com.upiicsa.contafacil.data.local.ContaFacilDatabase
import com.upiicsa.contafacil.data.local.FileLocalPdfMediaStore
import com.upiicsa.contafacil.data.local.LegacySessionMigrator
import com.upiicsa.contafacil.data.local.LegacySharedPreferencesMigrator
import com.upiicsa.contafacil.data.local.LocalPdfMediaStore
import com.upiicsa.contafacil.data.local.SessionPreferencesDataStore
import com.upiicsa.contafacil.data.local.SessionPreferencesStore
import com.upiicsa.contafacil.data.repository.AccountingRepository
import com.upiicsa.contafacil.data.repository.DefaultAccountingRepository
import com.upiicsa.contafacil.hardware.AndroidLocationProvider
import com.upiicsa.contafacil.hardware.LocationProvider

/**
 * Contenedor de dependencias de la aplicación para desacoplar Activities y ViewModels
 * de Room, DataStore, WorkManager, cliente de nube y hardware GPS.
 */
class AppContainer(context: Context) {

    private val appContext = context.applicationContext

    val database: ContaFacilDatabase by lazy {
        ContaFacilDatabase.getInstance(appContext)
    }

    val preferencesStore: SessionPreferencesStore by lazy {
        SessionPreferencesDataStore(appContext)
    }

    val localPdfMediaStore: LocalPdfMediaStore by lazy {
        FileLocalPdfMediaStore(appContext)
    }

    val legacyMigrator: LegacySessionMigrator by lazy {
        LegacySharedPreferencesMigrator(
            context = appContext,
            accountEntryDao = database.accountEntryDao(),
            preferencesStore = preferencesStore
        )
    }

    val cloudSyncConfig: CloudSyncConfig by lazy {
        CloudSyncConfig.fromBuildConfig()
    }

    val cloudSyncDataSource: CloudSyncDataSource by lazy {
        HttpCloudSyncDataSource(cloudSyncConfig)
    }

    val cloudSyncScheduler: CloudSyncScheduler by lazy {
        WorkManagerCloudSyncScheduler(appContext)
    }

    val locationProvider: LocationProvider by lazy {
        AndroidLocationProvider(appContext)
    }

    val accountingRepository: AccountingRepository by lazy {
        DefaultAccountingRepository(
            accountEntryDao = database.accountEntryDao(),
            preferencesStore = preferencesStore,
            legacyMigrator = legacyMigrator,
            cloudSyncDataSource = cloudSyncDataSource,
            cloudSyncScheduler = cloudSyncScheduler,
            localPdfMediaStore = localPdfMediaStore
        )
    }
}
