package com.upiicsa.contafacil.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.upiicsa.contafacil.ReportsActivity
import com.upiicsa.contafacil.util.AppLog

object ReportNotificationHelper {

    private const val CHANNEL_ID = "canal_reportes_financieros"
    private const val NOTIFICATION_ID = 3001

    fun postSavedNotification(
        context: Context,
        company: String,
        period: String,
        elaboratedBy: String,
        authorizedBy: String,
        locationLabel: String = ""
    ) {
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(NotificationManager::class.java)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    "Reportes financieros",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Avisos cuando se exportan los estados financieros."
                }
            )
        }

        val openReports = PendingIntent.getActivity(
            appContext,
            0,
            Intent(appContext, ReportsActivity::class.java).apply {
                putExtra(ReportsActivity.EXTRA_COMPANY, company)
                putExtra(ReportsActivity.EXTRA_PERIOD, period)
                putExtra(ReportsActivity.EXTRA_ELABORATED_BY, elaboratedBy)
                putExtra(ReportsActivity.EXTRA_AUTHORIZED_BY, authorizedBy)
                putExtra(ReportsActivity.EXTRA_LOCATION, locationLabel)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = "El PDF de $company se guardó correctamente."

        val notification = NotificationCompat.Builder(appContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_save)
            .setContentTitle("Estados financieros exportados")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setContentIntent(openReports)
            .setAutoCancel(true)
            .build()

        runCatching {
            NotificationManagerCompat
                .from(appContext)
                .notify(NOTIFICATION_ID, notification)
            AppLog.i("NOTIF", "Notificación local enviada en canal '$CHANNEL_ID' para '$company'")
        }
    }
}
