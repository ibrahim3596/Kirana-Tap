package com.retailpos.app.cloud

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.retailpos.app.MainActivity
import com.retailpos.app.R
import com.retailpos.app.domain.EntitlementState
import com.retailpos.app.domain.SubscriptionEvaluation
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class TrialReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return Result.success()
        }

        val now = System.currentTimeMillis()
        val evaluation = CloudSyncCoordinator.getInstance(applicationContext).state.value.entitlement(now)
        if (evaluation.state == EntitlementState.Active) return Result.success()

        val prefs = applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val milestone = computeMilestone(evaluation, now, prefs.getLong(KEY_SOFT_EXPIRED_FIRST_MS, 0L))
            ?: return Result.success()

        if (milestone.key == KEY_MILESTONE_SOFT_INITIAL && prefs.getLong(KEY_SOFT_EXPIRED_FIRST_MS, 0L) == 0L) {
            prefs.edit().putLong(KEY_SOFT_EXPIRED_FIRST_MS, now).apply()
        }

        if (prefs.getBoolean(milestone.prefKey, false)) {
            return Result.success()
        }

        ensureChannel(applicationContext)
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_PLAN, true)
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext,
            NOTIFICATION_ID,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(milestone.title)
            .setContentText(milestone.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(milestone.body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        runCatching {
            val nm = NotificationManagerCompat.from(applicationContext)
            if (nm.areNotificationsEnabled()) {
                nm.notify(NOTIFICATION_ID, notification)
                prefs.edit().putBoolean(milestone.prefKey, true).apply()
            }
        }
        return Result.success()
    }

    private data class ReminderMilestone(
        val key: String,
        val prefKey: String,
        val title: String,
        val body: String,
    )

    private fun computeMilestone(
        eval: SubscriptionEvaluation,
        nowEpochMs: Long,
        softExpiredFirstMs: Long,
    ): ReminderMilestone? = when (eval.state) {
        EntitlementState.Active -> null
        EntitlementState.Trial -> when {
            eval.daysRemaining <= 0 || (eval.trialDayNumber ?: 0) >= 15 -> ReminderMilestone(
                key = "trial_day_15",
                prefKey = "notified_trial_day_15",
                title = "Trial ends today",
                body = "Your 15-day KiranaTap free trial ends today. Choose a prepaid UPI pass anytime with no auto-debit.",
            )
            eval.daysRemaining <= 3 || (eval.trialDayNumber ?: 0) >= 12 -> ReminderMilestone(
                key = "trial_day_12",
                prefKey = "notified_trial_day_12",
                title = "3 days left in trial",
                body = "Activate Solo Pro (₹99/30d) or Family Pro (₹199/30d) to keep exports and cloud sync active. No auto-debit.",
            )
            else -> null
        }
        EntitlementState.GracePeriod -> when {
            eval.daysRemaining >= 6 -> ReminderMilestone(
                key = "grace_day_16",
                prefKey = "notified_grace_day_16",
                title = "7-day grace started",
                body = "Exports & cloud sync are paused. Unlimited offline billing stays open for ${eval.daysRemaining} more days.",
            )
            eval.daysRemaining <= 2 -> ReminderMilestone(
                key = "grace_day_21",
                prefKey = "notified_grace_day_21",
                title = "Grace period ends tomorrow",
                body = "Renew Solo or Family Pro to keep unlimited billing, Smart Scan, and thermal printing active.",
            )
            else -> null
        }
        EntitlementState.SoftExpired -> {
            if (softExpiredFirstMs == 0L) {
                ReminderMilestone(
                    key = KEY_MILESTONE_SOFT_INITIAL,
                    prefKey = "notified_soft_expired_initial",
                    title = "Free limit active — renew for unlimited billing",
                    body = "You have 15 free bills/day. Renew Solo Pro (₹99/30d) or Family Pro (₹199/30d) anytime.",
                )
            } else {
                val weeksSince = ((nowEpochMs - softExpiredFirstMs).coerceAtLeast(0L)) / (7L * 86_400_000L)
                if (weeksSince >= 1L) {
                    ReminderMilestone(
                        key = "soft_expired_week_$weeksSince",
                        prefKey = "notified_soft_expired_week_$weeksSince",
                        title = "Renew KiranaTap Pro anytime",
                        body = "Unlimited billing, Smart Scan, PDF/CSV exports & sync are ready with a one-time UPI pass.",
                    )
                } else {
                    null
                }
            }
        }
    }

    companion object {
        const val UNIQUE_WORK_NAME = "kiranatap_trial_renewal_reminder"
        const val EXTRA_OPEN_PLAN = "open_plan_sheet"
        const val PREFS_NAME = "retailpos_reminder_prefs"
        private const val KEY_SOFT_EXPIRED_FIRST_MS = "soft_expired_first_ms"
        private const val KEY_MILESTONE_SOFT_INITIAL = "soft_expired_initial"
        private const val CHANNEL_ID = "kiranatap_plan_reminders"
        private const val NOTIFICATION_ID = 4102

        fun scheduleDaily(context: Context) {
            ensureChannel(context)
            val now = LocalDateTime.now()
            val targetTime = LocalTime.of(9, 0)
            var nextRun = LocalDateTime.of(LocalDate.now(), targetTime)
            if (!nextRun.isAfter(now)) {
                nextRun = nextRun.plusDays(1)
            }
            val initialDelayMinutes = Duration.between(now, nextRun).toMinutes().coerceAtLeast(15L)

            val request = PeriodicWorkRequestBuilder<TrialReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }

        private fun ensureChannel(context: Context) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Plan & Renewal Reminders",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Helpful reminders before your KiranaTap trial or prepaid pass expires."
            }
            manager.createNotificationChannel(channel)
        }

        fun shouldShowDailyLaunchModal(
            context: Context,
            eval: SubscriptionEvaluation,
        ): Boolean {
            val eligible = (eval.state == EntitlementState.Trial && eval.daysRemaining <= 3) ||
                eval.state == EntitlementState.GracePeriod ||
                eval.state == EntitlementState.SoftExpired
            if (!eligible) return false
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val todayKey = LocalDate.now().toString()
            return prefs.getString("last_modal_date", null) != todayKey
        }

        fun markDailyLaunchModalShown(context: Context) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString("last_modal_date", LocalDate.now().toString()).apply()
        }
    }
}
