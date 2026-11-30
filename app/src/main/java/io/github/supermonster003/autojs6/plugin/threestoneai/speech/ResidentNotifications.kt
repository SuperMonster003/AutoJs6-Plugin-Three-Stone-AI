package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.format.DateFormat
import io.github.supermonster003.autojs6.plugin.threestoneai.AppConfiguration
import io.github.supermonster003.autojs6.plugin.threestoneai.ChatActivity
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import java.util.Date

/**
 * Notifications of the resident listener (roadmap D28, D30, D39, D210) in the language chosen in this app; recognized
 * text never appears in them (D205).
 */
internal object ResidentNotifications {
    const val LISTENING_ID = 641
    const val STOPPED_ID = 642
    const val RESUME_ID = 643
    const val LISTENING_CHANNEL = "resident-listener"
    const val ALERT_CHANNEL = "resident-listener-alerts"

    private fun manager(context: Context) = context.getSystemService(NotificationManager::class.java)

    private fun builder(context: Context, localized: Context, channel: String): Notification.Builder {
        if (Build.VERSION.SDK_INT < 26) {
            @Suppress("DEPRECATION")
            return Notification.Builder(context)
        }
        val (name, importance) = if (channel == LISTENING_CHANNEL) {
            R.string.resident_title to NotificationManager.IMPORTANCE_LOW
        } else {
            R.string.resident_alert_channel to NotificationManager.IMPORTANCE_DEFAULT
        }
        manager(context).createNotificationChannel(NotificationChannel(channel, localized.getString(name), importance))
        return Notification.Builder(context, channel)
    }

    private fun openSettings(context: Context, request: Int): PendingIntent = PendingIntent.getActivity(
        context,
        request,
        Intent(context, SpeechSettingsActivity::class.java)
            .putExtra(SpeechSettingsActivity.EXTRA_FOCUS_RESIDENT, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** The ongoing notification of the foreground service, with Turn off; [deadline] is when the listening time ends. */
    fun listening(context: Context, state: ResidentState, keyword: String, deadline: Long?): Notification {
        val localized = AppConfiguration.wrap(context)
        val text = stateText(localized, state, keyword)
        val off = PendingIntent.getService(
            context,
            0,
            Intent(context, ResidentListenerService::class.java).setAction(ResidentListenerService.ACTION_TURN_OFF),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return builder(context, localized, LISTENING_CHANNEL)
            .setSmallIcon(R.drawable.ic_mic_24)
            .setContentTitle(localized.getString(R.string.resident_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openSettings(context, 1))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addAction(Notification.Action.Builder(null, localized.getString(R.string.resident_turn_off), off).build())
            .apply {
                deadline?.let { setSubText(until(localized, it)) }
                if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
            .build()
    }

    fun updateListening(context: Context, state: ResidentState, keyword: String, deadline: Long?) {
        runCatching { manager(context).notify(LISTENING_ID, listening(context, state, keyword, deadline)) }
    }

    /** [localized] already carries the app's language. */
    fun stateText(localized: Context, state: ResidentState, keyword: String): String = when (state) {
        ResidentState.CONNECTING -> localized.getString(R.string.resident_connecting)
        ResidentState.WAITING -> localized.getString(R.string.resident_waiting, keyword)
        ResidentState.LISTENING -> localized.getString(R.string.resident_listening)
        ResidentState.PAUSED -> localized.getString(R.string.resident_paused)
        ResidentState.BLOCKED -> localized.getString(R.string.resident_blocked)
        ResidentState.YIELDED -> localized.getString(R.string.resident_yielded)
    }

    /** "Turns off at 10:42" in the device's time format (D39). */
    fun until(localized: Context, deadline: Long): String =
        localized.getString(R.string.resident_until, DateFormat.getTimeFormat(localized).format(Date(deadline)))

    /** The listener stopped on its own; the switch stays on and the next visible start retries. */
    fun stopped(context: Context, reason: ResidentStop, detail: String?) {
        val localized = AppConfiguration.wrap(context)
        val text = when (reason) {
            ResidentStop.CONFLICT -> localized.getString(R.string.resident_stopped_conflict, detail.orEmpty())
            ResidentStop.UNAVAILABLE -> localized.getString(R.string.resident_stopped_unavailable)
            ResidentStop.OUTDATED -> localized.getString(R.string.resident_stopped_outdated)
            ResidentStop.MICROPHONE -> localized.getString(R.string.resident_stopped_microphone)
            ResidentStop.MODEL -> localized.getString(R.string.resident_stopped_model)
            ResidentStop.KEYWORDS ->
                if (detail != null) localized.getString(R.string.resident_stopped_keyword, detail)
                else localized.getString(R.string.resident_stopped_keywords)
            ResidentStop.BUSY -> localized.getString(R.string.resident_stopped_busy)
            ResidentStop.ENDED -> localized.getString(R.string.resident_stopped_ended)
        } + "\n" + localized.getString(R.string.resident_stopped_retry)
        val notification = builder(context, localized, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_mic_24)
            .setContentTitle(localized.getString(R.string.resident_stopped_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openSettings(context, 2))
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_STATUS)
            .build()
        runCatching { manager(context).notify(STOPPED_ID, notification) }
    }

    /** After a reboot or an update (D30, D207): opening the chat resumes the listener. */
    fun resume(context: Context) {
        val localized = AppConfiguration.wrap(context)
        val open = PendingIntent.getActivity(
            context,
            3,
            Intent(context, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = builder(context, localized, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_mic_24)
            .setContentTitle(localized.getString(R.string.resident_resume_title))
            .setContentText(localized.getString(R.string.resident_resume_text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .build()
        runCatching { manager(context).notify(RESUME_ID, notification) }
    }

    /** The listener runs again or was turned off: the stop and resume reminders are stale. */
    fun cancelReminders(context: Context) {
        runCatching {
            manager(context).cancel(STOPPED_ID)
            manager(context).cancel(RESUME_ID)
        }
    }
}
