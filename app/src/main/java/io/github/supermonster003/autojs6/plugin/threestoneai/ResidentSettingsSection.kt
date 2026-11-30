package io.github.supermonster003.autojs6.plugin.threestoneai

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.net.toUri
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ListeningDuration
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.MacawSpeech
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.MacawSpeechAvailability
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentAvailability
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentKeywords
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentListener
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentListenerApp
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentMonitor
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentNotifications
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentSettings
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.ResidentState
import io.github.supermonster003.autojs6.plugin.threestoneai.speech.WakeSensitivity
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.SettingRow
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.SettingRowLayout
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.confirmedChoiceDialog
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.inputDialog
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.materialDialog
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.sectionHeader
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.setRowEnabled
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.settingRow
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.showSnackbar
import io.github.supermonster003.autojs6.plugin.threestoneai.ui.switchRow

/**
 * The resident listener's rows on the voice settings page (roadmap P6-4, D27 - D32, D39, D203). The switch mirrors the
 * component state (D28); whether 3-Macaw Speech can serve it comes from the page's probe on every resume. Turning it on
 * checks for another resident listener, asks for notifications and then, unless granted, for the overlay permission
 * (D29, may be refused), and only then enables the component and starts its listening time. The listening time and
 * "only while charging" apply at once.
 */
internal class ResidentSettingsSection(private val activity: ConfiguredActivity) {
    private val store = ResidentListener.settings(activity)
    private lateinit var header: View
    private lateinit var toggle: SettingRow
    private lateinit var openMacaw: SettingRow
    private lateinit var background: SettingRow
    private lateinit var duration: SettingRow
    private lateinit var charging: SettingRow
    private lateinit var keywords: SettingRow
    private lateinit var sensitivity: SettingRow

    /** Null while probing. */
    internal var availability: ResidentAvailability? = null
        private set

    /** The overlay settings screen is open on behalf of the switch; returning finishes turning it on. */
    private var awaitingOverlay = false
    private val monitor: () -> Unit = { render() }

    /** The last dialog of this section, exposed for instrumentation. */
    internal var dialog: AlertDialog? = null
        private set

    val dialogShown: Boolean get() = dialog?.isShowing == true

    private val notificationPermission = activity.registerForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) {
        // Refused or not: the listener works without, only its notifications stay hidden.
        askForOverlay()
    }

    fun build(content: LinearLayout, savedState: Bundle?) {
        awaitingOverlay = savedState?.getBoolean(STATE_AWAITING_OVERLAY) == true
        header = activity.sectionHeader(R.string.resident_section)
        content.addView(header)
        toggle = activity.switchRow(
            title = activity.getString(R.string.resident_title),
            summary = activity.getString(R.string.resident_checking),
            iconResource = R.drawable.ic_mic_24,
            checked = ResidentListener.enabled(activity),
        ) { on -> if (on) turnOn() else turnOff() }
        add(content, TAG_RESIDENT, toggle)
        openMacaw = activity.settingRow(
            title = activity.getString(R.string.resident_open_macaw),
            summary = activity.getString(R.string.resident_open_macaw_note),
            iconResource = R.drawable.ic_open_in_new_24,
        ) { openMacaw() }
        add(content, TAG_OPEN_MACAW, openMacaw)
        background = activity.settingRow(
            title = activity.getString(R.string.resident_background),
            summary = activity.getString(R.string.resident_background_note),
            iconResource = R.drawable.ic_warning_24,
        ) { openAppDetails() }
        add(content, TAG_BACKGROUND, background)
        duration = activity.settingRow(
            title = activity.getString(R.string.resident_duration),
            summary = PLACEHOLDER,
            iconResource = R.drawable.ic_timer_24,
        ) { chooseDuration() }
        add(content, TAG_DURATION, duration)
        charging = activity.switchRow(
            title = activity.getString(R.string.resident_charging),
            summary = activity.getString(R.string.resident_charging_note),
            iconResource = R.drawable.ic_battery_charging_24,
            checked = store.read().chargingOnly,
        ) { on -> save(reopen = false) { it.copy(chargingOnly = on) } }
        add(content, TAG_CHARGING, charging)
        keywords = activity.settingRow(
            title = activity.getString(R.string.resident_keywords),
            summary = PLACEHOLDER,
            iconResource = R.drawable.ic_edit_24,
        ) { editKeywords() }
        add(content, TAG_KEYWORDS, keywords)
        sensitivity = activity.settingRow(
            title = activity.getString(R.string.resident_sensitivity),
            summary = PLACEHOLDER,
            iconResource = R.drawable.ic_settings_tune,
        ) { chooseSensitivity() }
        add(content, TAG_SENSITIVITY, sensitivity)
        val about = activity.settingRow(
            title = activity.getString(R.string.resident_about),
            summary = ABOUT.joinToString("\n") { activity.getString(it) },
            iconResource = R.drawable.ic_info_24,
        )
        add(content, TAG_ABOUT, about)
    }

    private fun add(content: LinearLayout, tag: String, row: SettingRow) {
        row.view.tag = tag
        content.addView(row.view)
    }

    fun onResume() {
        ResidentMonitor.observe(monitor)
        if (awaitingOverlay) {
            awaitingOverlay = false
            enable()
        }
        render()
    }

    fun onPause() = ResidentMonitor.remove(monitor)

    fun onDestroy() {
        dialog?.dismiss()
        dialog = null
    }

    fun onSaveInstanceState(outState: Bundle) = outState.putBoolean(STATE_AWAITING_OVERLAY, awaitingOverlay)

    fun onProbe(macaw: MacawSpeechAvailability) {
        availability = macaw.resident
        render()
    }

    /** The settings alias of D31 and the notifications open the page here. */
    fun scrollHere() {
        var parent = header.parent
        while (parent != null && parent !is ScrollView) parent = parent.parent
        (parent as? ScrollView)?.let { scroll -> scroll.post { scroll.scrollTo(0, header.top) } }
    }

    private fun render() {
        if (!::sensitivity.isInitialized) return
        val on = ResidentListener.enabled(activity)
        val others = if (on) emptyList() else ResidentListener.others(activity)
        val settings = store.read()
        val state = availability
        toggle.switchView?.isChecked = on
        toggle.summaryView.text = when {
            state == null -> activity.getString(R.string.resident_checking)
            state != ResidentAvailability.READY -> activity.getString(reason(state))
            others.isNotEmpty() ->
                activity.getString(R.string.resident_conflict, others.joinToString(", ", transform = ResidentListenerApp::label))
            else -> note(settings, on)
        }
        // An enabled listener can always be turned off, even when 3-Macaw Speech lost a model meanwhile.
        toggle.setRowEnabled(on || state == ResidentAvailability.READY)
        openMacaw.setShown(
            state != null && state != ResidentAvailability.READY && state != ResidentAvailability.MACAW_MISSING &&
                activity.packageManager.getLaunchIntentForPackage(MacawSpeech.PACKAGE) != null,
        )
        background.setShown(ResidentListener.backgroundRestricted(activity))
        duration.summaryView.text = activity.getString(label(settings.duration))
        charging.switchView?.isChecked = settings.chargingOnly
        val refused = ResidentMonitor.unspellable?.takeIf { it in settings.keywords }
        keywords.summaryView.text = listOfNotNull(
            settings.keywords.joinToString(", "),
            refused?.let { activity.getString(R.string.resident_stopped_keyword, it) },
        ).joinToString("\n")
        sensitivity.summaryView.text = activity.getString(label(settings.sensitivity))
    }

    /** What the listener does, when it turns off and what it is doing when that is not "waiting". */
    private fun note(settings: ResidentSettings, on: Boolean): String {
        val lines = mutableListOf(activity.getString(R.string.resident_note, settings.keywords.first()))
        if (on) {
            settings.deadline?.takeIf { !settings.expired(System.currentTimeMillis()) }
                ?.let { lines += ResidentNotifications.until(activity, it) }
            ResidentMonitor.state
                ?.takeIf { it != ResidentState.CONNECTING && it != ResidentState.WAITING && it != ResidentState.LISTENING }
                ?.let { lines += ResidentNotifications.stateText(activity, it, settings.keywords.first()) }
        }
        return lines.joinToString("\n")
    }

    /** Shows or hides a row together with the hairline above it (`insertRowHairlines`). */
    private fun SettingRow.setShown(shown: Boolean) {
        val visibility = if (shown) View.VISIBLE else View.GONE
        view.visibility = visibility
        val parent = view.parent as? ViewGroup ?: return
        val above = parent.getChildAt(parent.indexOfChild(view) - 1)
        if (above != null && above !is SettingRowLayout && above !== header) above.visibility = visibility
    }

    private fun reason(state: ResidentAvailability): Int = when (state) {
        ResidentAvailability.MACAW_MISSING -> R.string.resident_missing
        ResidentAvailability.MACAW_UNAVAILABLE -> R.string.resident_unavailable
        ResidentAvailability.MACAW_OUTDATED -> R.string.resident_outdated
        ResidentAvailability.NO_WAKE_MODEL -> R.string.resident_no_wake_model
        ResidentAvailability.NO_RECOGNITION_MODEL -> R.string.resident_no_recognition_model
        ResidentAvailability.MICROPHONE_DENIED -> R.string.resident_microphone
        ResidentAvailability.READY -> R.string.resident_checking
    }

    private fun label(value: ListeningDuration): Int = when (value) {
        ListeningDuration.MINUTES_10 -> R.string.resident_duration_10
        ListeningDuration.MINUTES_30 -> R.string.resident_duration_30
        ListeningDuration.MINUTES_60 -> R.string.resident_duration_60
        ListeningDuration.ALWAYS -> R.string.resident_duration_always
    }

    private fun label(value: WakeSensitivity): Int = when (value) {
        WakeSensitivity.HIGH -> R.string.resident_sensitivity_high
        WakeSensitivity.MEDIUM -> R.string.resident_sensitivity_medium
        WakeSensitivity.LOW -> R.string.resident_sensitivity_low
    }

    private fun turnOn() {
        toggle.switchView?.isChecked = false
        if (availability != ResidentAvailability.READY) {
            render()
            return
        }
        val others = ResidentListener.others(activity)
        if (others.isNotEmpty()) {
            conflict(others)
            render()
            return
        }
        val ask = Build.VERSION.SDK_INT >= 33 &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        if (ask) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else askForOverlay()
    }

    /** D29: without the overlay permission a wake word cannot open the chat, so the conversation stays in the background. */
    private fun askForOverlay() {
        if (Settings.canDrawOverlays(activity)) {
            enable()
            return
        }
        show(
            activity.materialDialog()
                .setTitle(R.string.resident_overlay_title)
                .setMessage(R.string.resident_overlay_message)
                .setPositiveButton(R.string.resident_overlay_grant) { _, _ -> openOverlaySettings() }
                .setNegativeButton(R.string.resident_overlay_skip) { _, _ -> enable() }
                .setOnCancelListener { render() }
                .show(),
        )
    }

    private fun openOverlaySettings() {
        awaitingOverlay = true
        val intent = Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, ("package:" + activity.packageName).toUri())
        if (runCatching { activity.startActivity(intent) }.isFailure) {
            awaitingOverlay = false
            enable()
        }
    }

    private fun enable() {
        val rivals = ResidentListener.others(activity).isNotEmpty()
        if (!rivals && !ResidentListener.turnOn(activity)) failed()
        render()
    }

    private fun turnOff() {
        ResidentListener.turnOff(activity)
        render()
    }

    /** D28: only one resident listener, with a way to each rival's settings; another app cannot be turned off from here. */
    private fun conflict(others: List<ResidentListenerApp>) {
        val names = others.joinToString(", ", transform = ResidentListenerApp::label)
        val message = activity.getString(R.string.resident_conflict_message, names)
        val builder = activity.materialDialog().setNegativeButton(android.R.string.cancel, null)
        if (others.size == 1) {
            builder.setTitle(R.string.resident_conflict_title).setMessage(message)
                .setPositiveButton(activity.getString(R.string.resident_conflict_open, others[0].label)) { _, _ ->
                    open(others[0])
                }
        } else {
            val labels = others.map { activity.getString(R.string.resident_conflict_open, it.label) }
            builder.setTitle(message).setItems(labels.toTypedArray()) { _, index -> open(others[index]) }
        }
        show(builder.show())
    }

    private fun show(shown: AlertDialog) {
        activity.tintDialogButtons(shown)
        dialog = shown
    }

    private fun open(app: ResidentListenerApp) {
        if (!ResidentListener.openSettings(activity, app)) failed()
    }

    private fun openMacaw() {
        val intent = activity.packageManager.getLaunchIntentForPackage(MacawSpeech.PACKAGE)
        if (intent == null || runCatching { activity.startActivity(intent) }.isFailure) failed()
    }

    private fun openAppDetails() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, ("package:" + activity.packageName).toUri())
        if (runCatching { activity.startActivity(intent) }.isFailure) failed()
    }

    private fun failed() = activity.showSnackbar(toggle.view, activity.getString(R.string.resident_open_failed))

    private fun chooseDuration() {
        val values = ListeningDuration.entries
        dialog = activity.confirmedChoiceDialog(
            activity.getString(R.string.resident_duration),
            values.map { activity.getString(label(it)) },
            values.indexOf(store.read().duration),
        ) { index ->
            save(reopen = false) {
                it.withDuration(values[index], ResidentListener.enabled(activity), System.currentTimeMillis())
            }
        }
    }

    private fun chooseSensitivity() {
        val values = WakeSensitivity.entries
        dialog = activity.confirmedChoiceDialog(
            activity.getString(R.string.resident_sensitivity),
            values.map { activity.getString(label(it)) },
            values.indexOf(store.read().sensitivity),
        ) { index -> save { it.copy(sensitivity = values[index]) } }
    }

    private fun editKeywords() {
        dialog = activity.inputDialog(
            title = activity.getString(R.string.resident_keywords),
            initialValue = store.read().keywords.joinToString("\n"),
            message = activity.getString(
                R.string.resident_keywords_note,
                ResidentKeywords.MAX_KEYWORDS,
                ResidentKeywords.MAX_CHARACTERS,
            ),
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            validate = { text ->
                if (ResidentKeywords.parse(text) == null) activity.getString(R.string.resident_keywords_invalid) else null
            },
        ) { text ->
            val words = requireNotNull(ResidentKeywords.parse(text))
            ResidentMonitor.refused(null)
            save { it.copy(keywords = words) }
        }
    }

    /**
     * New wake words or another sensitivity reopen a running wake session; the listening time and the power rule
     * ([reopen] false) only make the service apply them.
     */
    private fun save(reopen: Boolean = true, change: (ResidentSettings) -> ResidentSettings) {
        if (runCatching { store.update(change) }.isFailure) failed()
        else if (reopen) ResidentListener.restart(activity)
        else ResidentListener.refresh(activity)
        render()
    }

    internal companion object {
        const val TAG_RESIDENT = "resident"
        const val TAG_OPEN_MACAW = "resident-open-macaw"
        const val TAG_BACKGROUND = "resident-background"
        const val TAG_DURATION = "resident-duration"
        const val TAG_CHARGING = "resident-charging"
        const val TAG_KEYWORDS = "resident-keywords"
        const val TAG_SENSITIVITY = "resident-sensitivity"
        const val TAG_ABOUT = "resident-about"
        private const val STATE_AWAITING_OVERLAY = "resident-awaiting-overlay"

        /** Makes a summary view visible before [render] fills it. */
        private const val PLACEHOLDER = " "
        private val ABOUT = listOf(
            R.string.resident_about_macaw,
            R.string.resident_about_answer,
            R.string.resident_about_microphone,
            R.string.resident_about_resume,
            R.string.resident_about_system,
        )
    }
}
