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
import io.github.supermonster003.autojs6.plugin.threestoneai.ConversationNavigation
import io.github.supermonster003.autojs6.plugin.threestoneai.R
import io.github.supermonster003.autojs6.plugin.threestoneai.SpeechSettingsActivity
import java.util.Date

/**
 * Notifications of the resident listener (roadmap D28, D30, D39, D210, D213) in the language chosen in this app. What was
 * said and what is answered never appears in them (D205): a lock screen may show private notifications in full.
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

    private fun service(context: Context, request: Int, action: String): PendingIntent = PendingIntent.getService(
        context,
        request,
        Intent(context, ResidentListenerService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Opens the chat, at [conversationId] when there is one to continue. */
    private fun openChat(context: Context, conversationId: String?): PendingIntent = PendingIntent.getActivity(
        context,
        4,
        Intent(context, ChatActivity::class.java)
            .apply { conversationId?.let { putExtra(ConversationNavigation.EXTRA_CONVERSATION_ID, it) } }
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * The ongoing notification of the foreground service (roadmap D213): the state with "Stop" (of the round or the reply;
     * "Turn off" while the listener waits) and "Open". The public version for a lock screen that hides private content
     * only has the state.
     */
    fun listening(context: Context, view: ResidentView): Notification {
        val localized = AppConfiguration.wrap(context)
        val state = stateText(localized, view.state, view.keyword)
        val text = listOfNotNull(view.note?.let { noteText(localized, it) }, state).joinToString("\n")
        val stop = if (view.conversing) {
            localized.getString(R.string.resident_stop) to
                service(context, 5, ResidentListenerService.ACTION_STOP_TURN)
        } else {
            localized.getString(R.string.resident_turn_off) to
                service(context, 0, ResidentListenerService.ACTION_TURN_OFF)
        }
        val open = openChat(context, view.conversationId)
        val locked = builder(context, localized, LISTENING_CHANNEL)
            .setSmallIcon(R.drawable.ic_mic_24)
            .setContentTitle(localized.getString(R.string.resident_title))
            .setContentText(publicText(localized, view.state))
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .build()
        return builder(context, localized, LISTENING_CHANNEL)
            .setSmallIcon(R.drawable.ic_mic_24)
            .setContentTitle(localized.getString(R.string.resident_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            // In and after a conversation a tap leads to it (D29), otherwise to the listener's settings.
            .setContentIntent(if (view.conversing || view.note != null) open else openSettings(context, 1))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PRIVATE)
            .setPublicVersion(locked)
            .addAction(Notification.Action.Builder(null, stop.first, stop.second).build())
            .addAction(Notification.Action.Builder(null, localized.getString(R.string.resident_open), open).build())
            .apply {
                view.deadline?.let { setSubText(until(localized, it)) }
                if (Build.VERSION.SDK_INT >= 31) setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            }
            .build()
    }

    fun updateListening(context: Context, view: ResidentView) {
        runCatching { manager(context).notify(LISTENING_ID, listening(context, view)) }
    }

    /**
     * After the service left the foreground: an update that arrived once the system had already taken the notification
     * away (the component was disabled) would otherwise stay as an ordinary one.
     */
    fun cancelListening(context: Context) {
        runCatching { manager(context).cancel(LISTENING_ID) }
    }

    /** The state without the wake word, for a lock screen. */
    private fun publicText(localized: Context, state: ResidentState): String =
        if (state == ResidentState.WAITING) localized.getString(R.string.resident_waiting_public)
        else stateText(localized, state, keyword = "")

    private fun noteText(localized: Context, note: WakeNote): String = localized.getString(
        when (note) {
            WakeNote.BUSY -> R.string.resident_note_busy
            WakeNote.NO_TARGET -> R.string.resident_note_no_target
            WakeNote.NOT_STORED -> R.string.resident_note_not_stored
            WakeNote.FAILED -> R.string.resident_note_failed
        },
    )

    /** [localized] already carries the app's language. */
    fun stateText(localized: Context, state: ResidentState, keyword: String): String = when (state) {
        ResidentState.CONNECTING -> localized.getString(R.string.resident_connecting)
        ResidentState.WAITING -> localized.getString(R.string.resident_waiting, keyword)
        ResidentState.LISTENING -> localized.getString(R.string.resident_listening)
        ResidentState.THINKING -> localized.getString(R.string.resident_thinking)
        ResidentState.SPEAKING -> localized.getString(R.string.resident_speaking)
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

    /**
     * After a reboot or an update (D30, D207), or after the system [ended] the process while the listener ran (D247):
     * opening the chat resumes the listener.
     */
    fun resume(context: Context, ended: Boolean = false) {
        val localized = AppConfiguration.wrap(context)
        val open = PendingIntent.getActivity(
            context,
            3,
            Intent(context, ChatActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = localized.getString(if (ended) R.string.resident_resume_ended_text else R.string.resident_resume_text)
        val notification = builder(context, localized, ALERT_CHANNEL)
            .setSmallIcon(R.drawable.ic_mic_24)
            .setContentTitle(localized.getString(R.string.resident_resume_title))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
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
