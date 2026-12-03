package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * A screen of this app that resumes the resident listener (D30, D247, D249): the chat and the voice settings page. It asks
 * on its resume; when the user was away then (the screen off, or the lock screen still over it, as after the system
 * restarted the process and resumed the chat left on top there), it asks again on the window's focus or on
 * `ACTION_USER_PRESENT`, whichever comes first while it stays resumed, and stops waiting on its pause. [note] says once
 * that the system ended the last listening process (D247). Main thread.
 */
internal class ResidentScreen(private val activity: Activity, private val note: () -> Unit) {
    private var waiting: BroadcastReceiver? = null

    fun onResume() = resume()

    fun onWindowFocusChanged(hasFocus: Boolean) {
        if (hasFocus && waiting != null) resume()
    }

    fun onPause() = stopWaiting()

    private fun resume() {
        when (ResidentListener.resume(activity)) {
            ResidentResumed.AWAY -> waitForTheUser()
            ResidentResumed.NOTED -> {
                stopWaiting()
                note()
            }
            ResidentResumed.DONE -> stopWaiting()
        }
    }

    private fun waitForTheUser() {
        if (waiting != null) return
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (waiting === this) resume()
            }
        }
        waiting = receiver
        // A broadcast of the system only: it reaches a receiver that is not exported.
        ContextCompat.registerReceiver(
            activity,
            receiver,
            IntentFilter(Intent.ACTION_USER_PRESENT),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    private fun stopWaiting() {
        val receiver = waiting ?: return
        waiting = null
        runCatching { activity.unregisterReceiver(receiver) }
    }
}
