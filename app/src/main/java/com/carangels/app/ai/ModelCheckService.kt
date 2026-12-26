package com.carangels.app.ai

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.text.format.Formatter
import com.carangels.app.CarAngelsApp
import com.carangels.app.MainActivity
import com.carangels.app.R
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Android starts this about once a day, also when the app is closed, to look for a new version of the model in use. */
class ModelCheckService : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var work: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val container = (application as CarAngelsApp).container
        if (container.aiSettings.lastModel == null) return false
        work = scope.launch {
            val failed = container.updates.check() == null
            container.updates.dueNotification()?.let { if (show(it)) container.updates.notified(it) }
            jobFinished(params, failed)
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        return true
    }

    /** @return false when the owner does not allow notifications. The app itself still shows the reminder. */
    private fun show(update: ModelUpdate): Boolean {
        val manager = getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return false
        val words = (application as CarAngelsApp).container.language.resources()
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, words.getString(R.string.updates_channel), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = Intent(this, MainActivity::class.java).setAction(MainActivity.OPEN_MODELS)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        manager.notify(
            NOTIFICATION,
            Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_car)
                .setContentTitle(words.getString(R.string.updates_reminder, update.model.name))
                .setContentText(words.getString(R.string.updates_reminder_body, Formatter.formatShortFileSize(this, update.version.bytes)))
                .setContentIntent(PendingIntent.getActivity(this, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build(),
        )
        return true
    }

    companion object {
        private const val JOB = 1
        private const val NOTIFICATION = 1
        private const val CHANNEL = "model_updates"

        /** Keeps the daily check in line with the owner's choice. */
        fun schedule(context: Context, on: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            if (!on) return scheduler.cancel(JOB)
            if (scheduler.getPendingJob(JOB) != null) return // Scheduling again would start the day anew.
            scheduler.schedule(
                JobInfo.Builder(JOB, ComponentName(context, ModelCheckService::class.java))
                    .setPeriodic(TimeUnit.DAYS.toMillis(1))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setRequiresBatteryNotLow(true)
                    .setPersisted(true)
                    .build(),
            )
        }

        fun dismiss(context: Context) = context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION)
    }
}
