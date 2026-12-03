package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import android.app.ActivityManager
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.util.Log
import io.github.supermonster003.autojs6.plugin.threestoneai.ThreeStoneAiPlugin
import java.io.File

/**
 * Switch of the resident listener (roadmap D28, D31): [ResidentListenerService] is enabled exactly while it is on, with
 * no separate preference, so that 3-Stove Agent and 3-Macaw Speech see whether 3-Stone AI listens.
 */
internal object ResidentListener {
    /** The action of every app's resident listener component (D31). */
    const val ACTION = "org.autojs.plugin.speech.action.RESIDENT_LISTENER"

    /** The component's meta-data that names the settings activity the other apps open (D31). */
    const val META_SETTINGS = "org.autojs.plugin.speech.RESIDENT_LISTENER_SETTINGS"

    /** The exported alias of the voice settings page for the other apps; it opens at the resident listener's rows. */
    const val SETTINGS_ALIAS = ThreeStoneAiPlugin.PACKAGE_NAME + ".speech.ResidentListenerSettings"

    fun component(context: Context) = ComponentName(context, ResidentListenerService::class.java)

    fun enabled(context: Context): Boolean = context.packageManager.getComponentEnabledSetting(component(context)) ==
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /** Off restores the Manifest default (disabled). Never kills the app: the service stops itself or is brought down. */
    fun setEnabled(context: Context, enabled: Boolean) = context.packageManager.setComponentEnabledSetting(
        component(context),
        if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
        PackageManager.DONT_KILL_APP,
    )

    /** Other apps whose resident listener is on: only enabled components answer the query, this package never counts. */
    fun others(context: Context): List<ResidentListenerApp> = runCatching {
        val manager = context.packageManager
        val found = services(manager).map { info ->
            val service = info.serviceInfo
            ResidentListenerApp(
                service.packageName,
                service.applicationInfo.loadLabel(manager).toString(),
                service.metaData?.getString(META_SETTINGS),
            )
        }
        ResidentListenerApps.others(found, context.packageName)
    }.getOrDefault(emptyList())

    private fun services(manager: PackageManager) = if (Build.VERSION.SDK_INT >= 33) {
        manager.queryIntentServices(Intent(ACTION), PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
    } else {
        @Suppress("DEPRECATION")
        manager.queryIntentServices(Intent(ACTION), PackageManager.GET_META_DATA)
    }

    /** "Open xxx settings": the activity the other app names, else its launcher entry. */
    fun openSettings(context: Context, app: ResidentListenerApp): Boolean = listOfNotNull(
        app.settingsClass?.let { Intent().setComponent(ComponentName(app.packageName, it)) },
        context.packageManager.getLaunchIntentForPackage(app.packageName),
    ).any { intent -> runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess }

    /** Starts (or keeps) the service; only from a visible screen, because 3-Macaw Speech needs one to open the microphone. */
    fun start(context: Context, action: String? = null): Boolean = runCatching {
        val intent = Intent(context, ResidentListenerService::class.java).setAction(action)
        if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
    }.isSuccess

    /** Turning the switch on starts its listening time (D39) and the service; only from a visible screen. */
    fun turnOn(context: Context): Boolean {
        settings(context).update { it.turnedOn(System.currentTimeMillis()) }
        setEnabled(context, true)
        return start(context)
    }

    /**
     * A screen of this app became visible (D30): an enabled listener without a rival resumes; one whose listening time
     * ran out while nothing ran is turned off instead (D39). [ResidentResumed.NOTED] when the screen should say once that
     * the system ended the last listening process in the background (D247, systems that do not restart the service, such
     * as ColorOS 15). A screen resumed without the user, behind the lock screen or with the screen off, changes nothing
     * and gets [ResidentResumed.AWAY] (D249): the system may restart the process and resume the chat left on top there.
     */
    fun resume(context: Context): ResidentResumed {
        val enabled = enabled(context)
        val present = ResidentTestHooks.present ?: present(context)
        val action = ResidentResume.of(enabled, settings(context).read(), System.currentTimeMillis(), present)
        if (action == ResidentResume.WAIT) {
            Log.i(TAG, "A screen resumed while the user is away (screen off or locked): the listener waits for the user")
            return ResidentResumed.AWAY
        }
        val run = lastRun(context)
        val exit = run?.takeIf { it.pid != Process.myPid() }?.let { exitOf(context, it.pid) }
        var ended = ResidentEnded.of(run, Process.myPid(), exit, action)
        // Read once: a run of another process is consumed here, the one of this process stays until the service stops.
        if (run != null && run.pid != Process.myPid()) clearRun(context)
        when (action) {
            ResidentResume.TURN_OFF -> turnOff(context)
            ResidentResume.RESUME -> if (others(context).isEmpty()) start(context) else ended = false
            ResidentResume.NOTHING, ResidentResume.WAIT -> Unit
        }
        if (ended) Log.i(TAG, "Resident listener was ended by the system in the background (reason ${exit?.reason}): noted")
        return if (ended) ResidentResumed.NOTED else ResidentResumed.DONE
    }

    /** [UserPresence] of the phone right now: the screen is on and not locked (D249, P6-5). */
    fun present(context: Context): Boolean = UserPresence.of(
        context.getSystemService(PowerManager::class.java)?.isInteractive,
        context.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked,
    )

    /** The service starts listening in this process (D247). */
    fun markRun(context: Context) {
        runs(context).edit().putInt(KEY_PID, Process.myPid()).putLong(KEY_STARTED_AT, System.currentTimeMillis()).commit()
    }

    /** The service stopped, reminded after a restart, or the device rebooted or the app was updated (D247). */
    fun clearRun(context: Context) {
        val runs = runs(context)
        if (runs.contains(KEY_PID)) runs.edit().clear().commit()
    }

    private fun lastRun(context: Context): ResidentRun? = runs(context).let { runs ->
        if (runs.contains(KEY_PID)) ResidentRun(runs.getInt(KEY_PID, 0), runs.getLong(KEY_STARTED_AT, 0L)) else null
    }

    private fun runs(context: Context) = context.getSharedPreferences(RUN_PREFERENCES, Context.MODE_PRIVATE)

    /** Why the process [pid] of this app ended, as the system recorded it (API 30+), else null. */
    private fun exitOf(context: Context, pid: Int): ProcessExit? = if (Build.VERSION.SDK_INT >= 30) {
        runCatching {
            context.getSystemService(ActivityManager::class.java)
                ?.getHistoricalProcessExitReasons(context.packageName, pid, 1)
                ?.firstOrNull()
                ?.let { info -> ProcessExit(info.reason, info.timestamp) }
        }.getOrNull()
    } else {
        null
    }

    /** The wake words or the sensitivity changed: a running listener reopens its wake session. */
    fun restart(context: Context) {
        if (enabled(context)) start(context, ResidentListenerService.ACTION_RESTART)
    }

    /** The listening time or "only while charging" changed: a running listener follows without reopening its wake session. */
    fun refresh(context: Context) {
        if (enabled(context)) start(context)
    }

    fun turnOff(context: Context) {
        runCatching { context.stopService(Intent(context, ResidentListenerService::class.java)) }
        setEnabled(context, false)
        ResidentNotifications.cancelReminders(context)
    }

    fun settings(context: Context) = ResidentSettingsFile(File(context.filesDir, ResidentSettingsFile.NAME))

    /** Some systems (HyperOS) restrict new apps in the background and ignore their foreground services without an error. */
    fun backgroundRestricted(context: Context): Boolean = Build.VERSION.SDK_INT >= 28 &&
        context.getSystemService(ActivityManager::class.java)?.isBackgroundRestricted == true

    private const val TAG = "StoneResidentListener"
    private const val RUN_PREFERENCES = "resident_listener_run"
    private const val KEY_PID = "pid"
    private const val KEY_STARTED_AT = "started_at"
}

/** What [ResidentListener.resume] did for a visible screen (D247, D249). */
internal enum class ResidentResumed {
    /** Resumed, turned off, or nothing to do. */
    DONE,

    /** The same, and the screen says once that the system ended the last listening process (D247). */
    NOTED,

    /** The user is away (D249): nothing changed; the screen asks again once the user is there ([ResidentScreen]). */
    AWAY,
}

/** "Only while charging" (D39): plugged into any power source, charging or not (battery care may hold the charge). */
internal object ResidentPower {
    fun plugged(context: Context): Boolean = runCatching {
        context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
    }.getOrDefault(true)
}

/**
 * What the running resident listener shows, for the settings page in the same process; main thread. [state] is null
 * while the service does not run. [unspellable] is the wake word 3-Macaw Speech refused last, until the wake words change.
 */
internal object ResidentMonitor {
    var state: ResidentState? = null
        private set

    /** Why the last sentence after a wake word was not answered (P6-5). */
    var note: WakeNote? = null
        private set
    var unspellable: String? = null
        private set
    private val observers = linkedSetOf<() -> Unit>()

    fun observe(observer: () -> Unit) {
        observers += observer
    }

    fun remove(observer: () -> Unit) {
        observers -= observer
    }

    fun publish(value: ResidentState?, note: WakeNote?) {
        if (state == value && this.note == note) return
        state = value
        this.note = note
        observers.toList().forEach { observer -> observer() }
    }

    fun refused(keyword: String?) {
        if (unspellable == keyword) return
        unspellable = keyword
        observers.toList().forEach { observer -> observer() }
    }
}

/**
 * What follows a hit (roadmap D211): the wake word, then one dictation round whose text becomes the question. Main
 * thread. [WakeConversation] takes it to the chat or answers it in the service.
 */
internal interface ResidentRoundListener {
    fun onWake(keyword: String?)

    /** The round's text so far; it replaces the previous one. */
    fun onPartial(text: String)

    /** The round ended; null without text. */
    fun onRound(text: String?)
}

/** Instrumentation only: takes the hits instead of the service's [WakeConversation]. */
internal object ResidentRounds {
    var listener: ResidentRoundListener? = null
}
