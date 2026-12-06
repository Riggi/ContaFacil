package com.upiicsa.contafacil.data.cloud

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.upiicsa.contafacil.ContaFacilApplication

/**
 * Worker de WorkManager encargado de sincronizar la sesión contable (Room + DataStore)
 * con el servicio en la nube cuando exista conectividad a internet.
 */
class CloudSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? ContaFacilApplication
            ?: return Result.failure()

        val repository = app.container.accountingRepository
        repository.ensureMigrated()

        return when (repository.syncWithCloud()) {
            is CloudSyncResult.NotConfigured,
            is CloudSyncResult.PushedLocal,
            is CloudSyncResult.PulledRemote,
            is CloudSyncResult.UpToDate -> Result.success()

            is CloudSyncResult.NetworkError -> {
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.success()
            }

            is CloudSyncResult.HttpError -> {
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 3
    }
}
