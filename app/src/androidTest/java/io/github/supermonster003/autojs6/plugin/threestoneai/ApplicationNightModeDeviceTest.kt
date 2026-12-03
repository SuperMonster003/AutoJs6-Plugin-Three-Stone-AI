package io.github.supermonster003.autojs6.plugin.threestoneai

import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.SystemClock
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * F5 / D224: on API 31+ the resolved night mode is handed to the system, which draws the next
 * starting window and starts the next process with it. Each case opens a screen, then checks the
 * mode this process recorded and the night mode that screen is drawn with. The running process's
 * application configuration is not checked: on XQ-AT72 (API 31) it keeps the system's night mode
 * until the next process start, which `device_splash_night_mode.py` covers frame by frame. Run the
 * class once with the system dark and once with it light: with the system light, following the
 * system after a recorded dark mode must draw the screen light. The appearance settings are
 * restored afterwards and the original mode recorded again. Splash Q4: an AutoJs6 that follows the
 * system is recorded as automatic; [AutoJs6HostSettingsClient.reader] stands for AutoJs6 where a
 * case needs a given host.
 */
class ApplicationNightModeDeviceTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val held = InstrumentationRegistry.getArguments().getString("held")

    @Before
    fun requireApi31() {
        assumeTrue("UiModeManager.setApplicationNightMode needs API 31", Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
    }

    @Test
    fun explicitDarkAndLightAreRecordedAndFollowTheSetting() = withRestoredAppearance {
        save(AppDarkMode.DARK)
        awaitRecorded(UiModeManager.MODE_NIGHT_YES, expectDark = true, displayed = openSettings())

        save(AppDarkMode.LIGHT)
        awaitRecorded(UiModeManager.MODE_NIGHT_NO, expectDark = false, displayed = openSettings())
    }

    @Test
    fun followingTheSystemRecordsAutomatic() = withRestoredAppearance {
        save(AppDarkMode.DARK)
        awaitRecorded(UiModeManager.MODE_NIGHT_YES, expectDark = true, displayed = openSettings())

        save(AppDarkMode.FOLLOW_SYSTEM)
        val displayed = openSettings()
        val global = context.getSystemService(UiModeManager::class.java).nightMode
        // Automatic and custom schedules depend on the time of day; only fixed system modes are compared.
        val expectDark = when (global) {
            UiModeManager.MODE_NIGHT_YES -> true
            UiModeManager.MODE_NIGHT_NO -> false
            else -> null
        }
        awaitRecorded(UiModeManager.MODE_NIGHT_AUTO, expectDark, displayed)
    }

    @Test
    fun followingAutoJs6RecordsTheHostAppearance() = withRestoredAppearance {
        val host = refreshedHost()
        assumeTrue("AutoJs6 must be installed and expose its settings", host.snapshot != null)
        save(AppDarkMode.FOLLOW_AUTOJS6)
        val displayed = openSettings()
        val snapshot = checkNotNull(host.snapshot)
        val dark = snapshot.darkModeActive
        val mode = when {
            // Splash Q4: an AutoJs6 that follows the system is recorded as automatic.
            snapshot.darkModePolicy == AutoJs6DarkModePolicy.FOLLOW_SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            dark -> UiModeManager.MODE_NIGHT_YES
            else -> UiModeManager.MODE_NIGHT_NO
        }
        awaitRecorded(mode, expectDark = dark, displayed = displayed)
    }

    /**
     * Splash Q4, on a screen that stays open: AutoJs6 begins to follow the system while its night mode, and so the
     * screen, stays the same. The recorded mode becomes automatic without anything else changing.
     */
    @Test
    fun aHostThatBeginsToFollowTheSystemOnAnOpenScreenIsRecordedAsAutomatic() {
        assumeTrue(held == null)
        val system = fixedSystemNight()
        assumeTrue("needs a fixed system night mode", system != null)
        val dark = checkNotNull(system)
        withRestoredAppearance {
            val fixed = AutoJs6HostSettingsResult(
                AutoJs6HostAvailability.AVAILABLE,
                hostSnapshot(if (dark) AutoJs6DarkModePolicy.DARK else AutoJs6DarkModePolicy.LIGHT),
            )
            withHost(fixed) {
                save(AppDarkMode.FOLLOW_AUTOJS6)
                awaitRecorded(
                    if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO,
                    expectDark = dark,
                    displayed = openSettings(),
                )
                AutoJs6HostSettingsClient.reader = { hostFollowingTheSystem(fixed) }
                assertSystem(openSettingsAndChange { })
                assertEquals(UiModeManager.MODE_NIGHT_AUTO, ApplicationNightModeSync.appliedForTest)
                assertFalse(ApplicationNightModeSync.pending(context))
            }
        }
    }

    /**
     * Splash Q3, for a process that started under a recorded mode differing from the system: run
     * `-e held DARK|LIGHT -e class ...#hold` before it, in its own process. Choosing to follow the system in the
     * settings draws the screen in the night mode of the system and records automatic.
     */
    @Test
    fun choosingToFollowTheSystemInTheSettingsDrawsTheSystem() {
        assumeTrue(held == null)
        withRestoredAppearance {
            // Starts as hold() left the process: drawn in the recorded mode. The settings screen saves and recreates.
            val dark = openSettingsAndChange { activity ->
                save(AppDarkMode.FOLLOW_SYSTEM)
                activity.recreate()
            }
            assertSystem(dark)
            assertEquals(UiModeManager.MODE_NIGHT_AUTO, ApplicationNightModeSync.appliedForTest)
            assertFalse(ApplicationNightModeSync.pending(context))
        }
    }

    /**
     * Splash Q4, run like [choosingToFollowTheSystemInTheSettingsDrawsTheSystem] after `#hold`: AutoJs6 (stood for by
     * [AutoJs6HostSettingsClient.reader]) follows the system and the settings begin to follow AutoJs6. The screen is
     * drawn in the night mode of the system and the recorded mode is automatic.
     */
    @Test
    fun aHostThatBeginsToFollowTheSystemDrawsTheSystem() {
        assumeTrue(held == null)
        withRestoredAppearance {
            withHost(hostFollowingTheSystem(AutoJs6HostSettingsClient.query(context))) {
                val dark = openSettingsAndChange { activity ->
                    save(AppDarkMode.FOLLOW_AUTOJS6)
                    activity.recreate()
                }
                assertSystem(dark)
                assertEquals(UiModeManager.MODE_NIGHT_AUTO, ApplicationNightModeSync.appliedForTest)
                assertFalse(ApplicationNightModeSync.pending(context))
            }
        }
    }

    /** Records [held] (`-e held DARK|LIGHT`) for the next process; device scripts only. */
    @Test
    fun hold() {
        assumeTrue("only with -e held", held != null)
        val dark = when (held) {
            "DARK" -> true
            "LIGHT" -> false
            else -> error("held is DARK or LIGHT")
        }
        save(if (dark) AppDarkMode.DARK else AppDarkMode.LIGHT)
        awaitRecorded(
            if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO,
            expectDark = dark,
            displayed = openSettings(),
        )
    }

    /**
     * `device_splash_night_mode.py` only (`-e coldStart DARK|LIGHT|restore`): sets the appearance and records it
     * for the cold starts the script films. The user's settings wait in a file of this app until `restore` puts them
     * back and records their resolution again.
     */
    @Test
    fun holdAppearanceForColdStart() {
        val request = InstrumentationRegistry.getArguments().getString("coldStart")
        assumeTrue("only for device_splash_night_mode.py", request != null)
        val backup = File(context.noBackupFilesDir, COLD_START_BACKUP)
        val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
        if (request == "restore") {
            if (backup.isFile) {
                val saved = JSONObject(backup.readText())
                val values = saved.keys().asSequence().associateWith { key -> decode(saved.getJSONObject(key)) }
                replaceAll(values)
                assertTrue(backup.delete())
            }
            refreshedHost()
            openSettings()
            return
        }
        if (!backup.isFile) {
            val saved = JSONObject()
            preferences.all.forEach { (key, value) -> encode(value)?.let { saved.put(key, it) } }
            backup.writeText(saved.toString())
        }
        val dark = when (request) {
            "DARK" -> true
            "LIGHT" -> false
            else -> error("coldStart is DARK, LIGHT or restore")
        }
        save(if (dark) AppDarkMode.DARK else AppDarkMode.LIGHT)
        awaitRecorded(
            if (dark) UiModeManager.MODE_NIGHT_YES else UiModeManager.MODE_NIGHT_NO,
            expectDark = dark,
            displayed = openSettings(),
        )
    }

    private fun save(darkMode: AppDarkMode) {
        val store = ApplicationSettingsStore(context)
        store.save(store.load().copy(darkMode = darkMode))
    }

    /** Opens the settings screen and returns the night mode bits it is drawn with. */
    private fun openSettings(): Int {
        var night = -1
        ActivityScenario.launch<AppSettingsActivity>(Intent(context, AppSettingsActivity::class.java)).use { scenario ->
            instrumentation.waitForIdleSync()
            scenario.onActivity { activity ->
                night = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            }
        }
        return night
    }

    /**
     * Opens the settings screen, lets the host refresh settle, runs [change] on it and returns whether the screen it
     * leaves is drawn dark.
     */
    private fun openSettingsAndChange(change: (AppSettingsActivity) -> Unit): Boolean {
        var dark = false
        ActivityScenario.launch<AppSettingsActivity>(Intent(context, AppSettingsActivity::class.java)).use { scenario ->
            SystemClock.sleep(SETTLE_MILLIS)
            scenario.onActivity(change)
            SystemClock.sleep(2 * SETTLE_MILLIS)
            scenario.onActivity { activity ->
                dark = activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
                    Configuration.UI_MODE_NIGHT_YES
                assertEquals("the palette follows the configuration", dark, activity.appPalette.isDark)
            }
        }
        return dark
    }

    private fun assertSystem(dark: Boolean) {
        // Automatic and custom schedules depend on the time of day; only fixed system modes are compared.
        when (fixedSystemNight()) {
            true -> assertTrue("system dark", dark)
            false -> assertFalse("system light", dark)
            null -> Unit
        }
    }

    /** Whether the system is fixed to dark or light; null for an automatic or custom schedule. */
    private fun fixedSystemNight(): Boolean? = when (context.getSystemService(UiModeManager::class.java).nightMode) {
        UiModeManager.MODE_NIGHT_YES -> true
        UiModeManager.MODE_NIGHT_NO -> false
        else -> null
    }

    /** A snapshot of AutoJs6 with [policy], in the colors and language of the installed one when it answers. */
    private fun hostSnapshot(policy: AutoJs6DarkModePolicy, base: AutoJs6HostSettingsResult = AutoJs6HostSettingsClient.query(context)) =
        (base.snapshot ?: DEFAULT_HOST).copy(
            darkModePolicy = policy,
            darkModeActive = when (policy) {
                AutoJs6DarkModePolicy.DARK -> true
                AutoJs6DarkModePolicy.LIGHT -> false
                // What an AutoJs6 that follows the system reports as its night mode.
                AutoJs6DarkModePolicy.FOLLOW_SYSTEM -> fixedSystemNight() == true
            },
        )

    private fun hostFollowingTheSystem(base: AutoJs6HostSettingsResult) =
        AutoJs6HostSettingsResult(AutoJs6HostAvailability.AVAILABLE, hostSnapshot(AutoJs6DarkModePolicy.FOLLOW_SYSTEM, base))

    /**
     * Runs [block] with [host] standing for AutoJs6, already known to this process. The copy of the host settings the
     * stand-in reached is put back afterwards.
     */
    private fun withHost(host: AutoJs6HostSettingsResult, block: () -> Unit) {
        val reader = AutoJs6HostSettingsClient.reader
        val copy = context.getSharedPreferences(AutoJs6HostSettingsCopy.FILE, Context.MODE_PRIVATE).all.toMap()
        AutoJs6HostSettingsClient.reader = { host }
        AutoJs6HostSettingsClient.publish(host)
        try {
            block()
        } finally {
            AutoJs6HostSettingsClient.reader = reader
            replaceAll(copy, AutoJs6HostSettingsCopy.FILE)
        }
    }

    /** Waits until this process recorded [mode]; [displayed] is the night mode the screen was drawn with. */
    private fun awaitRecorded(mode: Int, expectDark: Boolean?, displayed: Int) {
        val deadline = SystemClock.uptimeMillis() + 10_000L
        while (SystemClock.uptimeMillis() < deadline && ApplicationNightModeSync.appliedForTest != mode) {
            instrumentation.waitForIdleSync()
            SystemClock.sleep(50L)
        }
        if (ApplicationNightModeSync.appliedForTest != mode) {
            fail("Night mode $mode was not recorded (process recorded ${ApplicationNightModeSync.appliedForTest})")
        }
        if (expectDark != null) {
            assertEquals(
                "The settings screen is drawn ${if (expectDark) "dark" else "light"}",
                if (expectDark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO,
                displayed,
            )
        }
    }

    private fun refreshedHost(): AutoJs6HostSettingsResult {
        val result = AtomicReference<AutoJs6HostSettingsResult>()
        val done = CountDownLatch(1)
        AutoJs6HostSettingsClient.refresh(context) { next ->
            AutoJs6HostSettingsClient.publish(next)
            result.set(next)
            done.countDown()
        }
        assertTrue(done.await(10L, TimeUnit.SECONDS))
        return result.get()
    }

    private fun withRestoredAppearance(block: () -> Unit) {
        val saved = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE).all.toMap()
        try {
            block()
        } finally {
            replaceAll(saved)
            // Record the original resolution again, like the next screen the user opens would.
            refreshedHost()
            openSettings()
        }
    }

    private fun replaceAll(values: Map<String, *>, file: String = PREFERENCES) {
        val preferences = context.getSharedPreferences(file, Context.MODE_PRIVATE)
        val restored = preferences.edit().clear().apply {
            values.forEach { (key, value) ->
                when (value) {
                    is String -> putString(key, value)
                    is Int -> putInt(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is Boolean -> putBoolean(key, value)
                    is Set<*> -> putStringSet(key, value.filterIsInstance<String>().toSet())
                }
            }
        }.commit()
        assertTrue(restored)
        assertEquals(values, preferences.all)
    }

    private fun encode(value: Any?): JSONObject? = when (value) {
        is String -> JSONObject().put("type", "string").put("value", value)
        is Int -> JSONObject().put("type", "int").put("value", value)
        is Long -> JSONObject().put("type", "long").put("value", value)
        is Float -> JSONObject().put("type", "float").put("value", value.toDouble())
        is Boolean -> JSONObject().put("type", "boolean").put("value", value)
        is Set<*> -> JSONObject().put("type", "set").put("value", JSONArray(value.filterIsInstance<String>()))
        else -> null
    }

    private fun decode(item: JSONObject): Any = when (val type = item.getString("type")) {
        "string" -> item.getString("value")
        "int" -> item.getInt("value")
        "long" -> item.getLong("value")
        "float" -> item.getDouble("value").toFloat()
        "boolean" -> item.getBoolean("value")
        "set" -> item.getJSONArray("value").let { array -> (0 until array.length()).map(array::getString).toSet() }
        else -> error("Unknown preference type $type")
    }

    private companion object {
        const val PREFERENCES = "application-settings"
        const val COLD_START_BACKUP = "night-mode-cold-start-backup.json"
        const val SETTLE_MILLIS = 1_500L
        val DEFAULT_HOST = AutoJs6HostSettingsSnapshot(
            hostVersionCode = 6642L,
            hostVersionName = "6.8.1",
            themeColorPrimary = 0xFFFFDEAD.toInt(),
            themeColorPrimaryDark = 0xFFFFDEAD.toInt(),
            themeColorAccent = 0xFFFFDEAD.toInt(),
            darkModePolicy = AutoJs6DarkModePolicy.FOLLOW_SYSTEM,
            darkModeActive = false,
            languageTag = "auto",
            resolvedLanguageTag = "en-US",
        )
    }
}
