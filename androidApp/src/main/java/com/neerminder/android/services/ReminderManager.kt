package com.neerminder.android.services

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.glance.appwidget.updateAll
import androidx.work.*
import com.neerminder.android.MainActivity
import com.neerminder.android.data.AndroidStoreHolder
import com.neerminder.android.ui.AndroidAssetCatalog
import com.neerminder.android.widget.NeerMinderGlanceWidget
import com.neerminder.shared.engine.HydrationCalculator
import com.neerminder.shared.model.DefaultCatalog
import com.neerminder.shared.model.LogSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

object ReminderNotificationChannels {
    const val CHANNEL_ID = "neerminder_hydration_reminders"
    const val ACTION_QUICK_LOG = "com.neerminder.android.ACTION_QUICK_LOG_WATER"
    const val EXTRA_CUP_ID = "cup_id"
    const val EXTRA_VOLUME_ML = "volume_ml"

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Hydration Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Friendly varied hydration reminders with quick-cup logging and NeerMojis."
        }
        manager.createNotificationChannel(channel)
    }

    fun scheduleSmartReminders(context: Context) {
        ensureChannel(context)
        val workManager = WorkManager.getInstance(context)
        workManager.cancelAllWorkByTag("neerminder_reminder")

        val store = AndroidStoreHolder.get(context)
        val now = LocalDateTime.now()
        val planned = store.planRemindersForToday(now.hour, now.minute)

        planned.take(12).forEachIndexed { idx, reminder ->
            val targetMinutes = reminder.hour * 60 + reminder.minute
            val nowMinutes = now.hour * 60 + now.minute
            val delayMinutes = (targetMinutes - nowMinutes).coerceAtLeast(1).toLong()

            val data = workDataOf(
                "title" to reminder.title,
                "body" to reminder.body,
                "sticker" to reminder.stickerAssetName,
                "notif_id" to (4000 + idx)
            )
            val request = OneTimeWorkRequestBuilder<HydrationReminderWorker>()
                .setInitialDelay(delayMinutes, TimeUnit.MINUTES)
                .setInputData(data)
                .addTag("neerminder_reminder")
                .build()

            workManager.enqueue(request)
        }
    }

    fun sendTestReminder(context: Context) {
        ensureChannel(context)
        val store = AndroidStoreHolder.get(context)
        val snap = store.currentSnapshot()
        val data = workDataOf(
            "title" to "NeerMinder",
            "body" to "${snap.profile.displayName}, time for a refreshing sip of water! (${snap.todaySummary.progressPercent}% of your goal)",
            "sticker" to AndroidAssetCatalog.stickerNames.random(),
            "notif_id" to 4999,
            "force_test" to true
        )
        val request = OneTimeWorkRequestBuilder<HydrationReminderWorker>()
            .setInitialDelay(3, TimeUnit.SECONDS)
            .setInputData(data)
            .addTag("neerminder_test_reminder")
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }
}

class HydrationReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        ReminderNotificationChannels.ensureChannel(applicationContext)
        val store = AndroidStoreHolder.get(applicationContext)
        val snap = store.currentSnapshot()
        val isForceTest = inputData.getBoolean("force_test", false)
        if (!isForceTest) {
            if (!snap.reminderSettings.enabled) return Result.success()
            if (snap.reminderSettings.pauseWhenGoalReached && snap.todaySummary.goalMet) return Result.success()
        }

        val title = inputData.getString("title") ?: "NeerMinder"
        val body = inputData.getString("body") ?: "Time for a quick break with a cup of water!"
        val requestedSticker = inputData.getString("sticker") ?: AndroidAssetCatalog.stickerNames.random()
        val stickerName = if (AndroidAssetCatalog.stickerNames.contains(requestedSticker)) requestedSticker else AndroidAssetCatalog.stickerNames.random()
        val notifId = inputData.getInt("notif_id", 4001)

        val openIntent = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(applicationContext, ReminderNotificationChannels.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setAutoCancel(true)

        // Expanded notification displays a random original comic NeerMoji sticker!
        val stickerBmp = AndroidAssetCatalog.loadDrawableBitmap(applicationContext, stickerName)
        if (stickerBmp != null) {
            builder.setLargeIcon(stickerBmp)
            builder.setStyle(
                NotificationCompat.BigPictureStyle()
                    .bigPicture(stickerBmp)
                    .setSummaryText("${HydrationCalculator.formatVolume(snap.todaySummary.totalEffectiveHydrationMl, snap.profile.unitSystem)} • ${snap.todaySummary.progressPercent}% (Remaining: ${HydrationCalculator.formatVolume(snap.todaySummary.remainingMl, snap.profile.unitSystem)})")
            )
        }

        // Dynamic quick-cup actions from the user's real cups!
        snap.cups.take(3).forEachIndexed { idx, cup ->
            val drink = DefaultCatalog.findDrink(cup.defaultDrinkTypeId, snap.allDrinks)
            val vol = HydrationCalculator.formatVolume(cup.volumeMl, snap.profile.unitSystem)
            val intent = PendingIntent.getBroadcast(
                applicationContext,
                100 + idx,
                Intent(applicationContext, QuickLogBroadcastReceiver::class.java).apply {
                    action = ReminderNotificationChannels.ACTION_QUICK_LOG
                    putExtra(ReminderNotificationChannels.EXTRA_CUP_ID, cup.id)
                    putExtra(ReminderNotificationChannels.EXTRA_VOLUME_ML, cup.volumeMl)
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            builder.addAction(0, "$vol ${drink.name}", intent)
        }

        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        runCatching { manager.notify(notifId, builder.build()) }
        return Result.success()
    }
}

class QuickLogBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ReminderNotificationChannels.ACTION_QUICK_LOG) {
            val cupId = intent.getStringExtra(ReminderNotificationChannels.EXTRA_CUP_ID)
            val volumeMl = intent.getDoubleExtra(ReminderNotificationChannels.EXTRA_VOLUME_ML, 236.59)
            val store = AndroidStoreHolder.get(context)
            if (cupId != null) {
                store.logCup(cupId, source = LogSource.SHORTCUT)
            } else {
                store.logDrink(volumeMl = volumeMl, drinkTypeId = "water", note = "Notification quick log", source = LogSource.SHORTCUT)
            }
            CoroutineScope(Dispatchers.IO).launch {
                runCatching { NeerMinderGlanceWidget().updateAll(context) }
            }
        }
    }
}
