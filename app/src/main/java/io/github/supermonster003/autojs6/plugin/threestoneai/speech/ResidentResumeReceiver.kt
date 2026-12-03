package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A reboot or an update ends the resident listener (roadmap D30, D207). Nothing restarts here: 3-Macaw Speech cannot open
 * the microphone while no screen is visible, so an enabled listener only posts "tap to resume". One whose listening time
 * ran out meanwhile (D39) is turned off without a reminder.
 */
class ResidentResumeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        // "Tap to resume" below replaces the note of the next visible screen (D247).
        ResidentListener.clearRun(context)
        val enabled = ResidentListener.enabled(context)
        when (ResidentResume.of(enabled, ResidentListener.settings(context).read(), System.currentTimeMillis())) {
            ResidentResume.TURN_OFF -> ResidentListener.turnOff(context)
            // Asked without the user's presence: nothing starts here either way (D249).
            ResidentResume.RESUME, ResidentResume.WAIT -> ResidentNotifications.resume(context)
            ResidentResume.NOTHING -> Unit
        }
    }
}
