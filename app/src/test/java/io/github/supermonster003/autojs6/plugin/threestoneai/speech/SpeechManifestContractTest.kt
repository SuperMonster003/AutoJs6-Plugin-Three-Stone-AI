package io.github.supermonster003.autojs6.plugin.threestoneai.speech

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Element
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import javax.xml.parsers.DocumentBuilderFactory

/** Source-manifest checks for the speech entry points (roadmap D6, D16, D22, D31, D32, D207, D208, 10.6 (c)). */
class SpeechManifestContractTest {
    private val manifest: Element by lazy {
        val path = projectRoot().resolve("app/src/main/AndroidManifest.xml")
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }
            .newDocumentBuilder()
            .parse(path.toFile())
            .documentElement
    }

    @Test
    fun `queries name only the host package and four speech actions`() {
        val queries = manifest.children("queries").single()
        val packages = queries.children("package").map { it.android("name") }
        val intents = queries.children("intent")

        assertEquals(listOf("org.autojs.autojs6"), packages)
        assertEquals(
            // The third is the speech service of 3-Macaw Speech (roadmap D208), bound with setPackage; the fourth finds
            // the other apps whose resident listener is on (D31).
            listOf(
                "android.speech.action.RECOGNIZE_SPEECH",
                "android.intent.action.TTS_SERVICE",
                "org.autojs.plugin.SPEECH",
                "org.autojs.plugin.speech.action.RESIDENT_LISTENER",
            ),
            intents.map { intent -> intent.children("action").single().android("name") },
        )
        // Action only, like 3-Stove Agent D59: no category, data or package narrowing.
        intents.forEach { intent ->
            assertEquals(listOf("action"), intent.childElements().map(Element::getLocalName))
        }
    }

    @Test
    fun `only the resident listener adds permissions and nothing records audio`() {
        // 3-Macaw Speech records for live dictation and the wake word (roadmap D16, D208): no RECORD_AUDIO here.
        val permissions = manifest.children("uses-permission").map { it.android("name") }

        assertEquals(
            listOf(
                "org.autojs.permission.PLUGIN",
                "android.permission.INTERNET",
                "android.permission.ACCESS_NETWORK_STATE",
                // The resident listener (D32, D207); the last one is granted in the system settings only.
                "android.permission.FOREGROUND_SERVICE",
                "android.permission.FOREGROUND_SERVICE_SPECIAL_USE",
                "android.permission.POST_NOTIFICATIONS",
                "android.permission.RECEIVE_BOOT_COMPLETED",
                "android.permission.SYSTEM_ALERT_WINDOW",
            ),
            permissions,
        )
    }

    @Test
    fun `the resident listener is an exported protected component that is off by default`() {
        val service = component("service", ".speech.ResidentListenerService")

        // Roadmap D31: the component state is the switch, and the other apps find it by the action.
        assertEquals("false", service.android("enabled"))
        assertEquals("true", service.android("exported"))
        assertEquals("org.autojs.permission.PLUGIN", service.android("permission"))
        assertEquals("specialUse", service.android("foregroundServiceType"))
        // Main process, like the chat's generation coordinator (D210).
        assertEquals(false, service.hasAttributeNS(ANDROID, "process"))
        val filter = service.children("intent-filter").single()
        assertEquals(listOf(ResidentListener.ACTION), filter.children("action").map { it.android("name") })
        assertEquals(listOf("action"), filter.childElements().map(Element::getLocalName))
        val metaData = service.children("meta-data").single()
        assertEquals(ResidentListener.META_SETTINGS, metaData.android("name"))
        assertEquals(ResidentListener.SETTINGS_ALIAS, metaData.android("value"))
        val subtype = service.children("property").single()
        assertEquals("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE", subtype.android("name"))
        assertEquals(true, subtype.android("value").length > 40)
    }

    @Test
    fun `the literal names of the resident listener convention`() {
        // 3-Stove Agent and 3-Macaw Speech use the same literals (D31).
        assertEquals("org.autojs.plugin.speech.action.RESIDENT_LISTENER", ResidentListener.ACTION)
        assertEquals("org.autojs.plugin.speech.RESIDENT_LISTENER_SETTINGS", ResidentListener.META_SETTINGS)
    }

    @Test
    fun `the settings alias for the other resident listeners is protected`() {
        val alias = component("activity-alias", ".speech.ResidentListenerSettings")

        assertEquals("true", alias.android("exported"))
        assertEquals("org.autojs.permission.PLUGIN", alias.android("permission"))
        assertEquals(".SpeechSettingsActivity", alias.android("targetActivity"))
        assertEquals(emptyList<Element>(), alias.children("intent-filter"))
        // The page itself stays private.
        assertEquals("false", component("activity", ".SpeechSettingsActivity").android("exported"))
    }

    @Test
    fun `the resume receiver only hears the system`() {
        val receiver = component("receiver", ".speech.ResidentResumeReceiver")

        assertEquals("false", receiver.android("exported"))
        assertEquals(
            listOf("android.intent.action.BOOT_COMPLETED", "android.intent.action.MY_PACKAGE_REPLACED"),
            receiver.children("intent-filter").single().children("action").map { it.android("name") },
        )
    }

    private fun component(kind: String, name: String): Element =
        manifest.children("application").single().children(kind).single { it.android("name") == name }

    @Test
    fun `the voice command entry is an exported unprotected trampoline`() {
        val activity = manifest.children("application").single().children("activity")
            .single { it.android("name") == ".voice.VoiceCommandActivity" }

        // Roadmap D38 and Macaw D50: no permission, the app's label and icon, gone after use.
        assertEquals("true", activity.android("exported"))
        assertEquals("", activity.android("permission"))
        assertEquals("@string/app_name", activity.android("label"))
        assertEquals("@mipmap/ic_icon_studio_application", activity.android("icon"))
        assertEquals("@android:style/Theme.NoDisplay", activity.android("theme"))
        assertEquals("true", activity.android("excludeFromRecents"))
        assertEquals("true", activity.android("noHistory"))
        assertEquals("", activity.getAttributeNS(ANDROID, "taskAffinity"))
        assertEquals(true, activity.hasAttributeNS(ANDROID, "taskAffinity"))
        val filter = activity.children("intent-filter").single()
        assertEquals(listOf("org.autojs.plugin.action.VOICE_COMMAND"), filter.children("action").map { it.android("name") })
        assertEquals(listOf("android.intent.category.DEFAULT"), filter.children("category").map { it.android("name") })
        assertEquals(emptyList<Element>(), filter.children("data"))
    }

    private fun Element.childElements(): List<Element> = buildList {
        val nodes = childNodes
        for (index in 0 until nodes.length) (nodes.item(index) as? Element)?.let(::add)
    }

    private fun Element.children(name: String): List<Element> =
        childElements().filter { element -> element.localName == name }

    private fun Element.android(name: String): String = getAttributeNS(ANDROID, name)

    private fun projectRoot(): Path = generateSequence(Paths.get("").toAbsolutePath()) { it.parent }
        .first { path -> Files.isDirectory(path.resolve("app/src/main")) }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
