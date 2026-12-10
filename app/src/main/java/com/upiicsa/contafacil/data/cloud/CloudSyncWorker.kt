package com.upiicsa.contafacil.data.cloud

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.upiicsa.contafacil.ContaFacilApplication
import com.upiicsa.contafacil.util.AppLog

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
        AppLog.i("WORK", "CloudSyncWorker ejecutando intento=${runAttemptCount + 1}")

        return when (val syncResult = repository.syncWithCloud()) {
            is CloudSyncResult.NotConfigured,
            is CloudSyncResult.PushedLocal,
            is CloudSyncResult.PulledRemote,
            is CloudSyncResult.UpToDate -> {
                AppLog.i("WORK", "CloudSyncWorker finalizado con éxito (${syncResult::class.simpleName})")
                Result.success()
            }

            is CloudSyncResult.NetworkError -> {
                AppLog.w("WORK", "CloudSyncWorker sin red (intento=${runAttemptCount + 1}): ${syncResult.message}")
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.success()
            }

            is CloudSyncResult.HttpError -> {
                AppLog.w("WORK", "CloudSyncWorker error HTTP ${syncResult.code}")
                if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
            }
        }
    }

    companion object {
        private const val MAX_RETRY_ATTEMPTS = 5
    }
}
