package com.electrokit.app.update

import android.Manifest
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
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.electrokit.app.BuildConfig
import com.electrokit.app.MainActivity
import com.electrokit.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Optional on-device release notifications. No Firebase registration or remote message send. */
internal object UpdateNotifications {
    private const val CHANNEL = "circuitscope_official_updates"
    private const val ID = 50271
    private const val INTERVAL = 12 * 60 * 60 * 1_000L
    private const val OPT_IN = "release_alerts_enabled"
    private const val LAST_ALERT = "last_alerted_release"

    internal fun enabled(context: Context): Boolean =
        UpdateSettings.store(context).getBoolean(OPT_IN, false)

    internal fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
        ) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 26 ||
            context.getSystemService(NotificationManager::class.java)
                ?.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    internal fun setEnabled(context: Context, enabled: Boolean) {
        UpdateSettings.store(context).edit().putBoolean(OPT_IN, enabled).apply()
        syncSchedule(context)
    }

    internal fun syncSchedule(context: Context) {
        val app = context.applicationContext
        val scheduler = app.getSystemService(JobScheduler::class.java) ?: return
        if (BuildConfig.DEBUG || !UpdateSettings.autoCheck(app) || !enabled(app) ||
            !hasPermission(app)
        ) {
            scheduler.cancel(ID)
            NotificationManagerCompat.from(app).cancel(ID)
            return
        }
        if (scheduler.getPendingJob(ID) != null) return
        scheduler.schedule(
            JobInfo.Builder(ID, ComponentName(app, UpdateAlertJob::class.java))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                .setPeriodic(INTERVAL)
                .setPersisted(true)
                .build()
        )
    }

    /** Rechecks preferences and permission after background network I/O, before notifying. */
    internal fun consider(context: Context, release: UpdateRelease) {
        if (!enabled(context) || !UpdateSettings.autoCheck(context) || !hasPermission(context))
            return
        val prefs = UpdateSettings.store(context)
        val installed = BuildConfig.VERSION_NAME
        if (UpdateSettings.requiredRelease(context, installed)?.let {
                UpdatePolicy.withdrawn(it.version, release.version)
            } == true || UpdatePolicy.priority(installed, release.version) == UpdatePriority.NONE
        ) {
            NotificationManagerCompat.from(context).cancel(ID)
        }
        if (!UpdatePolicy.shouldShowAlert(
                installed, release.version, prefs.getString(LAST_ALERT, null),
                UpdateSettings.patchDismissed(context, release.version)
            )
        ) return
        val pending = PendingIntent.getActivity(
            context,
            ID,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.release_alerts_channel),
                    NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
        val alert = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_update_alert)
            .setContentTitle(context.getString(R.string.release_alert_title))
            .setContentText(context.getString(R.string.release_alert_body, release.version))
            .setContentIntent(pending)
            .setOnlyAlertOnce(true)
            .setAutoCancel(true)
            .build()
        try {
            val manager = NotificationManagerCompat.from(context)
            // Recheck immediately before notify; Android also enforces runtime permission.
            if (Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
            ) {
                manager.notify(ID, alert)
                prefs.edit().putString(LAST_ALERT, release.version).apply()
            }
        } catch (_: SecurityException) {
            // Permission changed while the check was in flight; do not mark as alerted.
        }
    }
}

/** Android may defer the periodic job until it has network and system resources. */
class UpdateAlertJob : JobService() {
    private var work: Job? = null
    /**
     * @param params Android job instance for this invocation.
     * @return True while release lookup is in flight; false when alerts are disabled.
     */
    override fun onStartJob(params: JobParameters): Boolean {
        if (BuildConfig.DEBUG || !UpdateSettings.autoCheck(this) ||
            !UpdateNotifications.enabled(this) || !UpdateNotifications.hasPermission(this)
        ) return false
        work = CoroutineScope(Dispatchers.Main.immediate).launch {
            try {
                val release = withContext(Dispatchers.IO) {
                    try {
                        ReleaseChecker.fetchLatest(applicationContext)
                    } catch (_: java.io.IOException) {
                        null
                    } catch (_: IllegalStateException) {
                        null
                    } catch (_: org.json.JSONException) {
                        null
                    }
                }
                if (release != null) UpdateNotifications.consider(applicationContext, release)
            } finally {
                // Android already owns rescheduling if onStopJob cancelled this coroutine.
                if (kotlin.coroutines.coroutineContext[Job]?.isActive == true)
                    jobFinished(params, false)
            }
        }
        return true
    }

    /**
     * @param params The job instance being stopped by Android.
     * @return True to let Android reschedule interrupted periodic work.
     */
    override fun onStopJob(params: JobParameters): Boolean {
        work?.cancel()
        work = null
        return true
    }

    /** @return Unit after cancelling an outstanding job and releasing the service. */
    override fun onDestroy() {
        work?.cancel()
        super.onDestroy()
    }
}
