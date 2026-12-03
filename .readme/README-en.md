<!--suppress HtmlDeprecatedAttribute, HttpUrlsUsage -->

<div align="center">
  <p>
    <picture>
      <source srcset="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/app/src/main/res/mipmap-night/ic_launcher.png?raw=true" media="(prefers-color-scheme: dark)" />
      <img src="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/app/src/main/res/mipmap/ic_launcher.png?raw=true" alt="autojs6-plugin-three-stone-ai-ic-launcher" border="0" width="128" />
    </picture>
  </p>

  <p>Unified AI plugin. LiteRT-LM stays local; online targets are always selected explicitly</p>

  <p>
    <a href="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/releases"><img alt="GitHub release (latest by date)" src="https://img.shields.io/github/v/release/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI?label=Release"/></a>
    <a href="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/issues"><img alt="GitHub closed issues" src="https://img.shields.io/github/issues/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI?color=A24232&label=Issues"/></a>
    <a href="https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/LICENSE"><img alt="GitHub License" src="https://img.shields.io/github/license/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI?color=534BAE&label=License"/></a>
  </p>
</div>

******

### Languages

******

The current README.md supports the following languages:

- [简体中文 [zh-Hans]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-zh-Hans.md)
- [繁體中文 (香港) [zh-Hant-HK]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-zh-Hant-HK.md)
- [繁體中文 (台灣) [zh-Hant-TW]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-zh-Hant-TW.md)
- English [en] # current
- [Français [fr]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-fr.md)
- [Español [es]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-es.md)
- [日本語 [ja]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ja.md)
- [한국어 [ko]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ko.md)
- [Русский [ru]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ru.md)
- [العربية [ar]](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/.readme/README-ar.md)

******

### Introduction

******

3-Stone AI is the official AI text-generation plugin for AutoJs6. It runs user-imported LiteRT-LM models on an explicitly selected CPU or compatible GPU backend and uses user-configured online services for online generation. Local and online destinations share one AI Provider V2 target catalog, controlled streaming pipeline, and explicit selection boundary. Local targets never access the network or upload data; online targets run only after the user selects one and remain bound to its plugin-managed credential and declared HTTPS origin.

******

### Features

******

- Import a `.litertlm` model package through the Android system picker and keep a verified copy in app-private storage.
- Download a pinned, ungated LiteRT Community model from the built-in catalog in one step: it is written to app-private storage and imported automatically once its exact size and SHA-256 are verified. A downloading model appears as a card in the "Local models" section with progress, pause, cancel, and retry on failure, and an interrupted download continues from the part already received; the download confirmation shows the model's minimum memory and warns when the device has less.
- Preflight private storage before opening the picker, show the current import budget and estimated private-copy footprint, and recheck the selected file before copying.
- Create local generation requests from plain-text system, user, and assistant history.
- Forward `temperature`, `topK`, `topP`, and `maxTokens` from AutoJs6 `ai.ask`, `ai.chat`, and `ai.stream` to LiteRT-LM.
- Constrain output natively with LiteRT-LM JSON Schema through AutoJs6 `structuredJson` and `responseSchema`; completed values remain JSON text for `JSON.parse`.
- Report exact LiteRT-LM input, output, and total token counts plus provider-side generation duration through AutoJs6 `ai.chat().usage` and stream usage events.
- Keep multi-turn context in one native LiteRT-LM Conversation through AutoJs6 `ai.session`, sending only the new user prompt on later turns.
- Reuse an initialized Engine by model SHA-256, eliminating repeated cold starts for consecutive requests to the same model.
- Optionally initialize each imported model once, persist its Available/Incompatible status, and rerun the check from the model manager.
- Deliver text chunks in order with credit backpressure and publish exactly one completed, failed, or cancelled terminal state.
- List, rename, check, and delete imported models in the "Local models" section, with each card showing the space the model takes; deleting a model also deletes the LiteRT-LM engine cache created when it first loaded. "Clean unreferenced files" reclaims unreferenced model files, leftover engine caches and attachments no longer in use.
- Select an explicit `cpu`, `gpu`, or `npu` backend through AutoJs6; CPU is the default, GPU is exposed only after an OpenCL loader probe, and NPU is reported unavailable because its EAP runtime is not packaged.
- Manage built-in and custom online services, Android Keystore credentials, the single default target (an online or a local model), metered-network access, and explicit bounded connection tests in Settings > Models and services. Services are edited on a full-screen "Service details" page: each service can hold several models, which can be reordered by dragging and given a preferred model, and changes are saved only with the check mark.
- Set up to 16 custom request headers per service under "Request headers" on the service details page; each value is a fixed value, a secret value or "Generated per conversation" (derived from the service and the conversation, so it stays the same within a conversation). Presets are provided for OpenCode Go session, OpenRouter attribution, Helicone and Cloudflare AI Gateway; when the service address is on opencode.ai without the session header, or the service returns MissingSessionID, a way to add it is offered. Headers the plugin sends itself or that the HTTP connection manages cannot be customized; User-Agent replaces the default value, and anthropic-beta is merged with the plugin's value. Request headers take effect automatically with the service configuration and are not exposed to scripts.
- Bind each launcher conversation to one local or online target snapshot; changing a populated conversation recommends a new conversation, while continuing requires explicit confirmation and records the change.
- Record the actual target, provider, model, and locality on every assistant response; regeneration reuses that recorded target, rejects identity drift or unavailability, and never silently falls back to the conversation default.
- Keep local and cloud generation failures on their selected boundary: launcher chat appends a bounded non-secret reason, states that no cross-boundary fallback occurred, and exposes an explicit manual target switch without discarding partial output.
- Native tool calling for online OpenAI-compatible, Anthropic Messages and Gemini GenerateContent targets, including streamed arguments, parallel calls and result continuation.
- Online JPEG/PNG image input and image tool results through negotiated AI Provider 2.1, with explicit per-model settings.
- Keep online model presets current with a public catalog from the project on GitHub. Automatic updates are enabled by default and check once every 24 hours when the "Models and services" page is opened; the "Online services" section menu can turn them off or refresh manually. Updates respect the metered-network setting, keep the cached or built-in list available offline or on failure, and leave saved services and custom model IDs unchanged.
- Group model presets by vendor and expand OpenRouter choices to include Qwen, Kimi, GLM, Grok, Meta and MiniMax, while preserving exact model IDs.
- Unify standalone settings with flat groups, consistent rows and centered rounded dialogs. Language, night mode, theme color and launcher icon changes apply only after OK; Cancel leaves saved values unchanged. Theme color follows AutoJs6 by default, with a shared palette, HEX/RGB input and a local preview. Neutral surfaces keep stable colors and controls follow the selected theme. The launcher default is adaptive automatic, while upgrades preserve explicit saved choices.
- The settings home page keeps only the appearance settings and five entries: "Conversation", "Models and services", "Voice", "Privacy and permissions" and "Updates and about". Each setting appears in one place, and the release history is under "Updates and about". The chat menu and sidebar reach model settings through "Settings"; opening this plugin's settings from AutoJs6 goes straight to "Models and services", and Back returns to the settings home page.
- Chat replies are no longer tied to the chat screen: they keep generating when the screen rotates or dark mode, the language or the message font size changes, and a reply that finishes while you are away from the chat is shown in full when you return (a reply is still lost if the system ends the app process). Tapping "Stop", starting or switching conversations, switching models and deleting messages end the online request within 1 second, so a stopped reply no longer adds usage.
- Online services can set a default effort (Default, Low, Medium, High, Extra high or Max; "Default" lets the model decide), and Anthropic services can turn on fast mode by default (faster replies at a higher price); both can be changed for the current conversation only, and the change is saved with it. When a model does not support the chosen level, the closest lower level is used. Scripts that call AI through the plugin interface do not use these two settings.
- Switching models opens a panel from the bottom: favorites are in the "Favorites" group at the top and the rest are grouped by service, with each model listed only once; search results are not grouped; each row shows its service underneath (local models show their file size) and labels for image input, reasoning and fast mode; the panel also changes the effort and fast mode of the current conversation, and "Manage models and services" at the bottom opens the model settings. The bar at the top of the chat shows the effort and fast mode of the current conversation.
- Shows how the model thinks (Claude 5 and newer, Gemini 2.5 and newer, and OpenAI-compatible services that return their reasoning, such as DeepSeek): while a reply is generated, the reasoning streams in a card above it, then folds into "Thought for N s"; a tap opens or closes it. "Show reasoning while generating" and "Collapse reasoning when done" in the settings are on by default. The reasoning is saved with the conversation, but it is not read aloud, searched or copied, and scripts do not receive it.
- Tap "+" on the left of the input box to add attachments, up to 20 per message: images come from the system photo picker (oversized images are scaled down) and go to models with "Image input" turned on; UTF-8 text files (such as txt, md, json, csv and code files) are sent as text; PDFs go to services whose provider is Anthropic or Gemini. Local models do not take attachments yet, and attachments the current model cannot take are dimmed and cannot be sent. Attachments are saved with the message, which shows a thumbnail or file name; tap one to open it in another app. Later turns resend earlier attachments as far as the context allows and only name the files that do not fit.
- Regenerating a reply or editing and resending a message adds a new version of that turn instead of deleting the conversation after it: "< 2/3 >" under the reply switches versions, the later messages switch with it, and a reopened conversation shows the version last chosen. Search, export, read-aloud, usage and continued chat use only the version shown.
- Conversations can be exported with "Export as Markdown" (you pick the location in the system save dialog, and other Markdown readers display the file correctly) or shared with "Share as image" (a long image drawn like the chat page and shared through the system share sheet), from the chat menu or by long-pressing a conversation in the sidebar. Only the versions shown are exported; when a conversation has reasoning, you are asked whether to include it, and it is left out by default.
- Conversation history uses format v6, which also stores the effort and fast mode of each conversation, the reasoning text and time of each reply, and the attachment details and other versions of messages; conversations saved by 1.5.0 and earlier still open. After going back to 1.6.0 or earlier, only the versions shown at that time remain: the old version discards the other versions of every conversation as soon as it opens the chat page, and upgrading again cannot bring them back.
- A microphone inside the input box: tap to dictate, and the recognized text goes to the cursor for you to check before sending; with 3-Macaw Speech installed it dictates live into the input box, gray text appearing as you speak, each sentence made final while listening goes on, until you tap again. Long press for a voice conversation that sends what you say and listens again after the reply has been read; with 3-Macaw Speech installed no round opens a recognizer screen, and a round whose microphone is busy or whose recognition model is missing uses the sheet.
- Read replies aloud: long press a reply and choose "Read aloud", or turn on "Read replies aloud automatically" in Settings > Voice to hear new replies while they are generated. Heading and list markers are skipped, and a code block or table is announced in one sentence. The reading language follows the reply: its first sentence decides, so Chinese, Japanese, Korean, Russian and Arabic text is read with a voice for that language, while English and other text in Latin letters uses the app's language if that is also written in Latin letters (such as French or Spanish), and English otherwise; without such a voice on the phone, the app's language is used.
- Answers the `VOICE_COMMAND` of the 3-Macaw Speech digital assistant: hold the power button, speak and tap "3-Stone AI", and the question is sent in a new conversation and the answer read aloud.
- Wake by voice (requires 3-Macaw Speech 1.6.0 or later): turn on "Resident listening" in Settings > Voice, then say a wake word (by default "小石小石" and "Hey Stone") followed by your question, without opening the app first. When the phone is unlocked the chat opens, the question is sent as soon as you finish and a voice conversation follows; with the screen locked or off, the question is sent and the answer read aloud in the background. Waking it again within 5 minutes continues the same conversation, and saying the wake word while it waits for or reads an answer interrupts it. The listening time, listening only while charging, the wake words and the sensitivity can be set; see "Wake by voice" below.

******

### Voice

******

Dictation and reading use the Android system interfaces (`RecognizerIntent` and `TextToSpeech`), and with 3-Macaw Speech installed also its dictation sessions directly. 3-Stone AI never records audio itself and does not ask for the microphone permission. With 3-Macaw Speech installed, "Prefer 3-Macaw Speech" in Settings > Voice is on by default: tapping the microphone dictates live into the input box. Text that is not final yet is gray, each sentence becomes final after a pause of about a second and listening goes on, so you can say several sentences in a row; it ends when you tap the microphone again (it is a stop button meanwhile), after 15 seconds without speech or after 5 minutes. A long press on the microphone starts a voice conversation that no longer opens a recognizer screen in any round: what you say appears in gray at the end of the input box, each sentence is sent when you finish it, listening resumes after the answer has been read, and 8 seconds without speech end it; tap the microphone while it listens to send what you have said at once. Leaving the chat, sending or switching conversations ends dictation, and text that was not sent stays in the input box. When the microphone is in use by another app (for example the resident listener of 3-Stove Agent versions before 1.5.0) or no recognition model has been downloaded yet, that one time opens the recognition sheet of 3-Macaw Speech instead; without the microphone permission its permission screen opens. Reading uses its offline voices. Without it, or with the option off, the phone's own recognition app and default text-to-speech engine are used, and every dictation and every round of a voice conversation opens the recognizer's screen. While a reply is read, tap the status bar above the input box to interrupt and speak right away, or use its button to leave.

- **Several speech recognition apps ask me to choose every time?** Keep "Prefer 3-Macaw Speech" on to use 3-Macaw Speech directly. With it off the system decides, and you can make one app the default in the system chooser.
- **Pauses between sentences on a slow phone?** Some voices (such as MeloTTS and Kokoro) synthesize slower than they speak on slower phones. Choose AISHELL-3, Piper or Matcha as the default voice in 3-Macaw Speech.
- **An English reply is over in a moment, with hardly a sound?** With an app language not written in Latin letters (such as Chinese), English replies ask for an English voice; if the phone only has a Chinese voice (such as AISHELL-3 in 3-Macaw Speech), that voice reads them and skips the English words. Download an English or Chinese-English voice in 3-Macaw Speech.
- **The microphone says there is no recognition model?** The 3-Macaw Speech sheet guides you through downloading one; until then 3-Stone AI does not switch to another recognizer on its own. Turn off "Prefer 3-Macaw Speech" to use another app meanwhile.
- **3-Macaw Speech is installed, so why does a recognizer screen still open sometimes?** When the microphone is in use by another app (for example the resident listener of 3-Stove Agent versions before 1.5.0), no recognition model has been downloaded yet, or 3-Macaw Speech cannot be reached for the moment, that one time uses its recognition sheet: the sheet pauses the other app's listening and guides you through downloading a model, and the next time live dictation is tried first again. From 3-Stove Agent 1.5.0 on (with 3-Macaw Speech 1.6.0 or later), its resident listener yields the microphone by itself and no recognizer screen opens. Live dictation needs AutoJs6 installed on the phone; Settings > Voice shows whether live dictation works and why not.
- **Do live dictation and the voice conversation go on in the background?** No. They run only while the chat is on screen and end when you switch to another app, lock the screen or get a call; text already shown stays in the input box. Back in the chat, tap or long-press the microphone to go on. To ask questions with the screen locked or while using other apps, use "Wake by voice" below.
- **How do I ask through the 3-Macaw Speech digital assistant?** Make 3-Macaw Speech the default digital assistant, hold the power (or home) button, speak, and tap "3-Stone AI" on the result card. 3-Stone AI opens a new conversation, sends the question at once and reads the answer; unlock the phone first if it is locked. Within 10 seconds of the previous such question the text only fills the input box and is not sent.
- **Where does the recognized text go?** To the selected model, like typed text; an online model sends it to its provider. 3-Macaw Speech works fully offline; other recognition or speech apps may use the network.
- **An AutoJs6 script calling a local model fails with `BINDER_DIED`?** The system ended the 3-Stone AI service that answers scripts while it was loading the model, for lack of memory. Gemma 4 E4B takes about 4.4 GB of memory while it runs, E2B about 2 GB; when you have just used a local model in 3-Stone AI, the chat gives its copy back first, but with many apps running the remaining memory may still not be enough. Close some apps and try again (it usually works once the system has freed memory), restart the phone and try once more if it still fails, or use a smaller model.

Scripts can build the same spoken questions and answers from the AutoJs6 `speech` module (provided by 3-Macaw Speech) and the `ai` module, without the 3-Stone AI interface: `speech.listen` hears a sentence, `ai.chat` or `ai.stream` generates the answer, and `speech.speak` reads it. The example below stops listening after the first sentence:

```js
let session = speech.listen({ timeoutMillis: 8000 });
session.on('final', () => session.stop());
session.on('end', () => {
    let question = session.result();
    console.log('Heard:', question);
    if (!question) return;
    ai.chat(question, { maxTokens: 256 })
        .then((response) => {
            console.log('Answer:', response.text);
            return speech.speak(response.text);
        })
        .catch((error) => console.error(error.code, error.message));
});
```

******

### Wake by voice

******

Turn on "Resident listening" (off by default) under "Wake by voice" in Settings > Voice, then say a wake word followed by a sentence to ask a question. Recording and recognition both happen offline on the phone in 3-Macaw Speech; 3-Stone AI does not request the microphone permission. Wake words go one per line, at most 5, by default "小石小石" and "Hey Stone"; Chinese is recognized by its pinyin, and English words must be in the dictionary of the recognition model. There are three sensitivity levels: "High" wakes more easily, "Low" gives fewer false wakes. The listening time can be 10, 30 or 60 minutes, after which it turns off, or "Always on" (the default); if a conversation is still going when the time is up, it turns off after that round. With "Listen only while charging" on, it pauses when you unplug the phone and goes on when you plug it in again. After the wake word, if the phone is unlocked and 3-Stone AI is on screen or allowed to "display over other apps" (needed on Android 10 and later; you are asked once when you turn the switch on), the chat opens: what you say appears in gray in the input box, is sent when you finish, and a voice conversation follows (it listens again after reading the answer); a draft or attachments already in the input box are kept. Otherwise (screen locked or off, or not allowed) no screen opens: the question is sent and the answer read aloud in the background, then it waits for the wake word again; opening the chat at that point hands the round over to it. Saying the wake word within 5 minutes after a round continues the same conversation; after more than 5 minutes a new conversation starts. Conversations started by the wake word use the model selected in the chat and the same conversation history as typing, and never switch to another model on their own.

- **What does resident listening need?** 3-Macaw Speech 1.6.0 or later, with its wake word model and recognition model downloaded and the microphone permission granted to it; AutoJs6 must also be installed on the phone. The settings page names whatever is missing and offers a way to fix it. Only one of 3-Stone AI, 3-Stove Agent and 3-Macaw Speech can listen at a time: when another one is already on, the settings page says so and offers a button such as "Open 3-Stove Agent settings" to turn it off there first.
- **What do I see while it is on, and how much battery does it use?** The microphone indicator stays on (3-Macaw Speech records all the time), and 3-Stone AI and 3-Macaw Speech each show an ongoing notification. The notification of 3-Stone AI shows the current state (waiting for the wake word, listening, thinking, reading the answer, paused): while waiting you can "Turn off" resident listening, during a conversation you can "Stop" the round, and "Open" always opens the chat; when a question was not sent or an answer failed, it says why. The notification never contains what you said or the answer, and on a lock screen that hides sensitive content it shows only the state. Measured over 30 minutes with the screen off, the battery statistics of each phone estimated: Sony XQ-AT72 about 17 mAh, Sony XQ-DQ72 about 18 mAh, OnePlus OPD2413 about 33 mAh, nearly all of it charged to 3-Macaw Speech (mostly the recording) and less than 0.01 mAh to 3-Stone AI itself; each phone estimates differently, so the numbers cannot be compared with each other. To save battery, set a listening time or turn on "Listen only while charging".
- **Does it answer while the phone is locked?** Yes. When it hears the wake word with the screen locked or off, it sends the question and reads the answer aloud in the background without unlocking, so people around you can ask it questions with the wake word too, and with an online service the usage counts against your account. If you do not want that, turn resident listening off before leaving the phone, or set a listening time.
- **How do I interrupt an answer being read?** Saying the wake word again while it waits for or reads an answer stops that round and listens for the next sentence right away. You can interrupt an answer being read by saying the wake word, but the phone itself is playing sound through its speaker, so sometimes you need to say it once or twice more; you can also tap "Stop" on the notification or the status bar. An answer that contains the wake word does not interrupt itself.
- **Why does it sometimes not hear the wake word?** During a call or while another app records, the system gives them the microphone first, so it cannot hear the wake word; it goes on by itself once the other app stops recording. While you dictate in the chat, or use the recognizer sheet, the digital assistant or the recognition service of 3-Macaw Speech, or a script calls `speech.listen`, resident listening pauses by itself, the notification shows "Paused", and it resumes afterwards with nothing to do. If you hold the power button while it is listening to your question after the wake word, the digital assistant says "The microphone is in use"; finish the sentence and try again.
- **What do I do after a restart or an update?** After the phone starts or the app is updated, 3-Stone AI does not start recording on its own but shows a "Resident listening paused" notification; tap it or open 3-Stone AI once to resume. If the system ends 3-Stone AI in the background while it listens (to free memory, for example), the same notification appears; some systems (ColorOS, for example) show none, and the next time you open 3-Stone AI it resumes and says so once. Android 14 and later do not let apps reopen the microphone in the background, so with "Listen only while charging" on you may need to tap the notification when you plug the phone in again.
- **Resident listening stops by itself on ColorOS or HyperOS (MIUI)?** These systems end apps in the background. In the system settings, allow 3-Stone AI and 3-Macaw Speech to start automatically and set their battery usage to unrestricted (for example "Auto launch" on ColorOS, "Autostart" and the battery saver "No restrictions" on HyperOS). When the system restricts the background activity of 3-Stone AI, the settings page shows an "Allow background activity" notice.
- **Why is the first answer after waking slower?** While resident listening is on, a local model used in the chat is released from memory after 5 idle minutes and loaded again at the next wake; the first sentence of the answer then came about 0.6 - 0.9 s later in tests. The first time after a restart or after the process was ended, it took about 2.3 - 4.2 s from the end of the question to the first sentence read. Online models are not affected.
- **No answer with the screen off or locked?** A background conversation with the screen off or locked that uses a local model taking about 4 GB of memory, such as Gemma 4 E4B, may be ended by the system for lack of memory (measured on a Sony XQ-DQ72, ended after some 13 seconds of thinking). A "Resident listening paused" notification then appears; tap it to resume (systems that show no such notification, such as ColorOS, resume and say so once the next time you open the app). For this use, switch to E2B (about 2 GB) or an online service.
- **An online answer stops for minutes halfway through with the screen off?** A few minutes after the screen goes off, the phone enters deep power saving (Doze), and some systems then pause the network of apps in the background, even with the resident listening notification shown. No new text of the online service's answer arrives, so reading stops there and continues only when the screen comes on, the phone is plugged in, or the system briefly lets the network through (measured on a OnePlus OPD2413 with ColorOS 15: asking after 4 minutes with the screen off, one try received no text at all in 10 minutes, another finished in 18 seconds; in a hand test two passages were about 5 minutes apart). This is not a reading problem; local models need no network and are not affected. For long conversations with the screen off, try setting the battery usage of 3-Stone AI to unrestricted as in the ColorOS item above, or use a local model.
- **I asked a question but it was not sent?** While another answer is still being generated, or when the selected model is not available, the sentence is not sent: the chat keeps it in the input box and says why, and in the background the notification says why.

******

### Model and data formats

******

Supported model and input formats:

```text
model package: .litertlm
input: text/plain history + application/json schema; negotiated 2.1: image/jpeg and image/png descriptors
output: streamed text/plain or application/json text chunks
runtime: LiteRT-LM 0.15.0
```

******

### Plugin interface

******

The host discovers and calls the plugin with the following identities:

```text
service action: org.autojs.plugin.AI_PROVIDER
plugin id: three-stone-ai
protocol provider id: autojs6.three-stone-ai
engine: three-stone-ai
variant: default
protocol: V2 (2.0 / 2.1)
required host build: 5276
```

AI Provider V2 exposes one paged catalog of `local:*` and `profile:*` targets. Each target independently declares provider, model, locality, configuration and availability, capabilities, limits, controls, and HTTPS origins. A local-only catalog declares ON_DEVICE/NONE; the presence of online profiles declares HYBRID/PLUGIN_MANAGED and the exact union of their HTTPS origins. Local backend profiles remain an optional target control, and unavailable profiles or targets never fall back silently.

Host build 5276 or later and Android 7.0 or later are required. Build outputs include armeabi-v7a, arm64-v8a, x86, x86_64, universal APK variants. On x86 and armeabi-v7a devices, use the matching standalone APK for the app, online AI and host plugin integration. LiteRT-LM local inference requires arm64-v8a or x86_64 and its packaged native library. The universal APK contains only 64-bit native libraries and cannot be installed on 32-bit-only devices.

******

### Host integration status

******

> In AutoJs6 (build 5276 and later), `ai.catalog()` returns every imported local model and configured online profile as one target catalog, including exact ID, provider, model, locality, configuration, availability, capabilities, controls, limits, origin, and local backend profiles. Pass an exact `target` to `ai.ask`, `ai.chat`, `ai.stream`, or `ai.session`; `target` alone selects the official 3-Stone AI plugin, while `plugin: true` uses its declared default target. Local targets may expose `cpu`, `gpu`, and unavailable `npu`; online targets have no local execution profile. An unavailable backend or target fails without fallback, and local/online routes never switch automatically. Completed and streamed responses expose target, plugin, profile, reasoning, finish reason, complete usage, and provider-measured duration. Stable errors distinguish a missing or disabled provider, an unknown, unconfigured, unavailable, or capability-mismatched target, and an unavailable backend. `responseSchema` implies structured output; `structuredJson: true` without a schema uses a default object-root schema, and persistent sessions fix the same target, schema, and optional backend for every turn.

Independently signed applications can request explicit AI access in the plugin, bound to their identity and installation, with settings-based revocation that stops active requests. This grant covers local models and saved online accounts. Online calls may consume paid quota. Use ai.hasAccess() and ai.requestAccess() in Node.js, Bun or Workers.

******

### Security and privacy

******

The plugin requests `INTERNET` for user-triggered recommended-model downloads, requests to a user-configured online target, and public model-preset catalog updates from GitHub on the "Models and services" page. Catalog updates need no API key, make no inference calls, and never start during plugin activation or local generation. It requests no broad storage permission. Recommended model downloads use immutable HTTPS revisions and pinned byte counts and SHA-256 digests, write only to a partial file in app-private `files/model-downloads` (retried automatically and resumed after an interruption), and are moved into `files/models` and handed to the import path for atomic activation only after the LiteRT-LM header, size, digest, flush, and fsync all pass. Import still reads only a system-picker URI, streams a verified copy into app-private `files/models`, and activates it atomically. The original host provider service also verifies the AutoJs6 package name, calling UID ownership, matching signatures, target metadata, and declared origin boundaries. Voice features do not ask for the microphone permission; the recognition app or 3-Macaw Speech records. Live dictation and the voice conversation without a recognizer screen bind 3-Macaw Speech's speech service directly (`org.autojs.plugin.SPEECH`, which only apps holding the AutoJs6 plugin permission can bind); 3-Stone AI receives only the recognized text, never the audio. Recognized and spoken text is not logged, and dictated messages are stored like typed ones. Reasoning returned by a model is stored only in the local conversation history; it is not sent back to the online service in later turns, and scripts do not receive it through the plugin interface. Chat attachments are read through the system pickers, with no storage or photo permission; the chosen files are copied into app-private `files/attachments`, sent only to the service of the chosen online model, and deleted with the conversation. Opening an attachment in another app grants temporary read access through a FileProvider that exposes only `files/attachments`. A shared long image is written to the app cache `cache/share` and handed to the share sheet by a separate FileProvider that exposes only that directory; before each new image, images older than 24 hours are deleted and at most 3 are kept. Exported Markdown is written only to the location you choose in the system save dialog. Among a service's custom request headers, secret values are stored encrypted on the device through Android Keystore, like the API key; they are never shown back in the UI or included in exports, and must be entered again after importing, cloning, or changing the provider or HTTPS origin. API keys and secret values that appear in error details from the provider are replaced with `[redacted]`. Fixed values are stored in plain text and included in exports, so do not enter keys as fixed values. Wake by voice adds 5 permissions: `FOREGROUND_SERVICE` and `FOREGROUND_SERVICE_SPECIAL_USE` (resident listening runs as a foreground service while it is on), `POST_NOTIFICATIONS` (the ongoing notification; requested when you turn the switch on, on Android 13 and later), `SYSTEM_ALERT_WINDOW` (optional, to open the chat over other apps after the wake word; asked once when you turn the switch on) and `RECEIVE_BOOT_COMPLETED` (after the phone starts it only shows the reminder to resume, it never starts recording); the microphone permission is still not requested. Two components are newly exported, both only to apps holding the AutoJs6 plugin permission (`org.autojs.permission.PLUGIN`): `.speech.ResidentListenerService`, disabled by default and enabled only while resident listening is on, lets 3-Stove Agent and 3-Macaw Speech know who is listening; `.speech.ResidentListenerSettings` lets them open the voice settings of this app. The receiver that shows the reminder to resume is not exported. What it hears after the wake word and the answers are not written to logs and never appear in notifications.

******

### Operational limits

******

- Model imports have an 8 GiB hard limit and must leave at least 256 MiB of free space.
- Only one unfinished model download is kept; starting another model discards it (the confirmation says so). The shared download library of the official AutoJs6 plugins writes the download to app-private `files/model-downloads/<sha256>/model.litertlm.part`: after a network drop it retries automatically twice (after about 2 and 5 seconds), each time continuing with an HTTP Range request; pausing, closing the app, or process death keeps the file, and resuming or retrying first re-verifies the part already received and then continues; cancellation, invalid content, or a digest mismatch deletes it. An unfinished download is never deleted because of its age. A verified file is moved to `files/models/.download-<sha256>.part` and handed to the import path. On a cold start the newest download of a recommended model that has not been imported is restored as paused and the others are deleted; an unfinished file that 1.7.0 left at `files/models/.download-<sha256>.part` moves to the new location and continues from the bytes already received.
- Downloaded and imported local models are stored in app-private data (`files/models`), and the space they take is shown on the cards in the "Local models" section and in the model switching panel. Uninstalling the plugin or clearing its app data deletes these models as well; model files downloaded elsewhere before can be brought in with "Import model file".
- An application-scoped single-import coordinator keeps ongoing work alive across Activity recreation. A fsynced pending journal supports cold-start recovery and cleanup of stale `.incoming`, `.current`, and `.pending` temporary files. Recovery deletes only a destination created by the current attempt and never published through current metadata; published, current, and historical hash generations are retained.
- To avoid cross-process races with the isolated `:provider` process, imports do not automatically delete previous SHA-256-named model generations. The "Local models" section can delete catalog models and reclaim hash-named files no longer referenced by the catalog.
- At most one generation session is active in the process. Request descriptors are duplicated before asynchronous work and closed under protocol quotas.
- The provider caches at most one initialized Engine by model SHA-256 and backend profile. Consecutive requests with the same pair reuse it; changing either key releases it, as do five idle minutes or explicit Android memory pressure after the active session.
- A model health check proves only that `Engine.initialize()` succeeds on the current device and bundled runtime; it does not assess output quality and can be rerun after device or runtime changes.
- The provider advertises a 256 KiB context ceiling and a 64 KiB output ceiling. Requests and models may impose lower limits.
- A response schema must be a JSON object no larger than 64 KiB. Supported keywords are those implemented by the bundled LiteRT-LM/LLGuidance runtime; completed output is parsed and validated strictly, so reserve enough `maxTokens` for the entire JSON value.
- `maxTokens` accepts integers from 1 through 2,147,483,647. Omitting it leaves the output-token count to the model or engine; the provider's 64 KiB output safety limit remains. `temperature` must be finite and non-negative, `topK` a positive integer, and `topP` finite from 0 through 1. Leaving all three sampling controls unset preserves model/engine defaults; a partial override fills the omitted controls with the LiteRT-LM baseline `topK: 1`, `topP: 0.95`, and `temperature: 1`.
- Streaming uses finite credits and bounded chunks to prevent unbounded buffering or callbacks without backpressure.
- Usage token counts come from LiteRT-LM's conversation KV-cache and decode counters, without character-based estimation. `durationMillis` measures the provider generation call and excludes host discovery, binding, model listing, and dispatch time.
- A persistent `ai.session` permits one active turn, retains its native Conversation after normal completion, and must be recreated after cancellation, timeout, generation failure, or explicit close.
- Cancellation, session close, and timeout stop result publication and finish the request through one terminal state.
- In Settings > Models and services, open a service's "Service details" and turn on "Image input" from the row menu of each model in the model list that accepts images. It is off by default for existing services. Images go only to that service. LiteRT and persistent ai.session remain text-only; Agent screenshots require Android 11+, compatible AutoJs6 and AI Agent versions, the observe group, and image input enabled for the exact selected model.
- Attachment limits: 5 MB per image, 256 KB per text file, which must be valid UTF-8, and 32 MB and at most 100 pages per PDF (encrypted PDFs are rejected); 20 per message and 48 MB in total per conversation. Raw attachment bytes per request: 32 MB for Anthropic and OpenAI-compatible services, 20 MB for Gemini; OpenAI-compatible services take no PDFs. A message over the chosen target's limit is not sent, and the limit is stated.
- Each turn keeps at most 8 versions; when the hidden versions in a conversation exceed about 2 MiB in total, the oldest go first. Deleting a message with several versions deletes only the version shown.
- A long image taller than 16384 pixels is scaled down proportionally; when memory runs out, the scale is halved and retried, and if it still fails you are asked to export Markdown instead. Conversations whose reply is still being generated cannot be exported.
- AiGoCode gpt-5.6-sol passed real initial-image and tool-result-image probes on Provider 1.2.0 / build 218. These synthetic-image probes do not establish support for other targets or a complete Agent visual task.
- Online failures expose only fixed `ONLINE_*` categories in the optional `providerCode` field. Unknown exceptions have no category; URLs, credentials, provider responses and original exception text are never included. The failure code and retry policy remain unchanged.
- Each service has at most 16 custom request headers: names are 1 - 64 bytes of RFC 9110 token characters and unique regardless of case; fixed and secret values are 1 - 1024 bytes of visible ASCII characters and spaces; all request headers together are at most 8192 bytes (each "Generated per conversation" entry counts as 36 bytes). The 22 headers that the plugin sends or the HTTP connection manages cannot be customized and are rejected on import as well. A secret header whose value was never set is not sent; when a stored secret record cannot be read, the whole request fails instead of being sent without the header.

******

### Undeclared capabilities

******

- The plugin interface does not declare reasoning output, so scripts do not receive reasoning (it is shown only in the launcher chat). Local LiteRT-LM targets still do not declare tools.
- Native tools allow at most 16 rounds and 32 outstanding calls. Results must exactly match the pending batch; context/output limits, cancellation and the original deadline still apply. Native tools cannot be combined with persistent ai.session turns; initial tool-role history is not accepted.
- Downloading model files from arbitrary URLs is unsupported. Online model presets can be refreshed from the public project catalog, but do not create services or query account access. Launcher chat and AI Provider V2 expose only imported local models and explicitly configured online services; downloadable local models remain limited to the pinned built-in recommendations.
- NPU inference is not declared: the profile is discoverable as `unavailable` with `npu-runtime-not-packaged`. GPU is declared only when `libOpenCL.so` is loadable, and a `.litertlm` extension alone still does not guarantee model initialization.

******

### Roadmap

******

The roadmap is organized around deliverable user-facing features, each independently checkable

- [View ROADMAP.md](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/ROADMAP.md)

******

### Release history

******

# v1.10.0

###### 2026/12/04

* `Hint` Wake by voice requires 3-Macaw Speech 1.6.0 or later, and only one of 3-Stone AI, 3-Stove Agent and 3-Macaw Speech can listen at a time. While it is on, the microphone indicator stays on, both apps show an ongoing notification and the battery drains faster. It also answers the wake word while the phone is locked, so people around you can ask questions too; turn resident listening off before leaving the phone if you do not want that
* `Hint` Wake by voice adds 5 permissions: foreground service (two), notifications (requested when you turn the switch on, from Android 13), display over other apps (optional) and a reminder after the phone starts; the microphone permission is still not requested. Systems such as ColorOS and HyperOS may end apps in the background: allow 3-Stone AI and 3-Macaw Speech to start automatically and set their battery usage to unrestricted
* `Feature` Added wake by voice: turn on "Resident listening" in Settings > Voice, then say a wake word (by default "小石小石" and "Hey Stone", up to 5) followed by your question, without opening the app first. When the phone is unlocked the chat opens, what you say appears in gray in the input box, it is sent when you finish and a voice conversation follows, and a draft or attachments already in the input box are kept; with the screen locked or off, or without permission to display over other apps, the question is sent and the answer read aloud in the background, and you can see it in the chat later. Waking it again within 5 minutes after a round continues the same conversation
* `Feature` Saying the wake word while it waits for or reads an answer interrupts it and listens for the next sentence right away (the phone itself is playing sound, so while it reads you sometimes need to say it once or twice more; you can also tap "Stop" on the notification or the status bar); an answer that contains the wake word does not interrupt itself
* `Feature` You can set the listening time (10, 30 or 60 minutes, or always on; if a conversation is still going when the time is up, it ends that round first), listening only while charging, the wake words and the sensitivity (high, medium, low)
* `Feature` The ongoing notification shows "Waiting for the wake word", "Listening", "Thinking", "Reading the answer" or "Paused", and can "Stop" the round or "Open" the chat; when a question was not sent or an answer failed, it says why. It never contains what you said or the answer, and on a lock screen that hides sensitive content it shows only the state
* `Feature` Resident listening gets along with the other uses of the microphone in 3-Macaw Speech: while you dictate in the chat or use its recognizer sheet, digital assistant or recognition service, it pauses and resumes afterwards by itself. After a restart or an update, and when the system ends 3-Stone AI in the background while it listens (for example to free memory while a local model of about 4 GB such as Gemma 4 E4B answers with the screen off), a "Resident listening paused" notification appears; tap it or open the app once to resume, it never starts recording on its own
* `Fix` On systems that freeze background apps, such as HyperOS, a sentence sent from the 3-Macaw Speech digital assistant was sometimes neither shown nor sent: the chat kept waiting for the frozen AutoJs6 to answer with its appearance settings. Now it waits at most 1 second, then goes on with the appearance it remembered last
* `Fix` When the plugin follows AutoJs6 and AutoJs6's night mode is set to follow the system, the first cold start after the system switched between light and dark still drew the splash screen in the previous night mode and then jumped to the right appearance. The splash screen now changes with the system (Android 12 and later)
* `Improvement` With resident listening on, 3-Stone AI keeps running in the background, so a local model used in the chat (Gemma 4 E2B takes about 1.5 GB, for example) and the speech engine are now released from memory after 5 idle minutes and loaded again when needed; the first sentence of the next answer comes about 0.6 - 0.9 s later. Online models are not affected
* `Improvement` The reading language now follows the reply itself: its first sentence decides, so with an English interface a Chinese reply is read with a Chinese voice, and Japanese, Korean, Russian and Arabic replies likewise; English and other text in Latin letters is read with an English voice when the app's language is not written in Latin letters (such as Chinese or Japanese; the phone needs an English or Chinese-English voice), and still in the app's language when it is (such as French). This applies to automatic reading in the chat, answers after a wake word and "Read aloud" on a reply
* `Improvement` Updated the links to autojs6.com to their GitHub addresses (the domain expires in March 2027)

# v1.9.0

###### 2026/11/30

* `Feature` With 3-Macaw Speech installed, tapping the microphone dictates live into the input box instead of opening a recognizer screen: text that is not final yet is gray, each sentence becomes final after a pause and listening goes on, so you can say several sentences in a row; it ends when you tap the microphone again (it is a stop button meanwhile), after 15 seconds without speech or after 5 minutes. Leaving the chat, sending or switching conversations ends dictation, and the text already shown stays in the input box
* `Feature` With 3-Macaw Speech installed, the voice conversation started by a long press on the microphone no longer opens a recognizer screen either: what you say appears in gray at the end of the input box, each sentence is sent when you finish it, and listening resumes after the answer has been read; it ends after 8 seconds without speech, with the exit button on the status bar or when you leave the chat, and tapping the microphone while it listens sends what you have said at once
* `Fix` In consecutive conversations with a local model (most often in a voice conversation), the next round sometimes stopped with "Resource cache already has an active lease": it asked for the model before the previous round had given it back. The next round now waits for it (usually less than a second); when the model really stays busy with another task for more than a minute, "The on-device model is still busy with another task" is shown instead of the internal error
* `Fix` In long conversations with a local model, earlier messages were never condensed into a summary (every attempt failed), and the model forgot the start of the conversation more easily; a local model now summarizes after the conversation has paused for 30 seconds, and gives way to a new round that starts meanwhile
* `Fix` With a local model and "Maximum output tokens" left at its default "Unlimited", every round carried only the last two rounds, so the model soon forgot what was said earlier (for example a name given in the first round); an AutoJs6 script calling `ai.session` with a local model and no `maxTokens` failed on its first round. With "Unlimited", a quarter of the local model's context (1024 tokens) is now kept for the answer and the rest for the conversation
* `Fix` After chatting with a local model, an AutoJs6 script that called a local model (or the other way round) made the chat and the script service each load their own copy of the model, doubling the memory used (about 1.5 GB more for Gemma 4 E2B); on phones short of memory the system could end the script's call ("BINDER_DIED"). Before loading the model, one side now asks the other to give back its idle copy, so both hold one only while both are generating a reply
* `Fix` When the plugin appearance differs from the system (for example a light system with the plugin following a dark AutoJs6), a cold start first showed the system's night mode and language and then jumped to the plugin's. The plugin now remembers the last AutoJs6 language, night mode and theme color, so the first screen of a cold start already uses them; on Android 12 and later it also tells the system its appearance, so from the second start after installation the splash screen uses it right away too (on Android 11 and earlier the splash screen still follows the system)
* `Fix` The voice conversation and live dictation in the input box said "listening" before the microphone had actually started, so the first words could be lost; they now show "preparing the microphone" first and "listening" once it records
* `Fix` Opening the keyboard while the chat was at its end covered the newest messages, and the chat stopped following the reply being generated (in a voice conversation with the keyboard open this happened every round, and the messages only came into view once the keyboard was closed). When the keyboard opens or the input box grows, a chat at its end now moves up with it and keeps following the reply; a chat scrolled back to its history stays where it is, and so does every chat while "Follow streaming output automatically" is off
* `Improvement` When the microphone is in use by another app (for example the resident listener of 3-Stove Agent versions before 1.5.0) or 3-Macaw Speech has no recognition model downloaded yet, that one dictation or conversation round opens its recognition sheet instead (the sheet pauses the other app's listening and guides you through downloading a model); without the microphone permission, 3-Macaw Speech's permission screen opens. Settings > Voice shows whether live dictation in the input box works and why not. Without 3-Macaw Speech, or with "Prefer 3-Macaw Speech" off, everything works as before
* `Dependency` Added the AutoJs6 speech plugin interface speech-api, contract v3 (live dictation and voice conversation in the input box)

# v1.8.0

###### 2026/11/27

* `Hint` After you add request headers to a service, the service configuration is saved in a new format (so are exports that contain request headers), which 1.7.2 and earlier cannot read. To go back to an older version, first delete the request headers of all services and save
* `Feature` Online services can have custom request headers: on the "Models and services" page, open a service and tap "Request headers" under "Connection" to add, edit or delete them, up to 16 per service. There are three value sources: a fixed value; a secret value (check "Secret"; it is checked by default when the name contains auth, key, token or secret); and "Generated per conversation" (stays the same within a conversation, even after switching to another model of the same service). Services of all 6 providers can use them. Request headers take effect automatically with the service configuration, so scripts need no changes, and persistent script sessions (ai.session) also use a fixed session ID
* `Feature` Secret values are stored encrypted on this device; the UI only shows "Set", they are not shown when editing, and they are not included in exports. After importing or cloning a service, secret values are "Not set" and the service card shows "Header value needed"; the header is not sent until you enter the value again. When you change the provider or HTTPS origin and save, stored secret values are cleared together with the API key. If an API key or secret value appears in error details returned by the provider, it is replaced with [redacted]
* `Feature` Headers the plugin sends itself (for example Authorization, x-api-key, Content-Type) and headers managed by the HTTP connection (for example Host, Content-Length) cannot be customized, and the dialog states why; User-Agent can be customized (replacing the plugin's default), and anthropic-beta is merged with the value the plugin computes for the request. When a name or value has an invalid format or length, or all request headers together exceed 8192 bytes, the dialog also states why
* `Feature` When adding a request header you can expand "Common presets": choosing OpenCode Go session or OpenRouter attribution adds the matching headers, and choosing Helicone or Cloudflare AI Gateway fills in the name so you only need to enter the key. When the service address is on opencode.ai but the session header x-opencode-session is missing, the service details page shows a hint with an "Add" button; when testing the connection or chatting gets a MissingSessionID error, the error message explains the cause and offers an "Add session header" button
* `Fix` When the plugin language and the system language are written in opposite directions (for example the plugin switched to Arabic on a Chinese system), the buttons at the bottom of dialogs such as "Cancel" and "OK" are now mirrored with the rest of the interface instead of staying on the system language's side

##### For more releases

* [CHANGELOG-en.md](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/app/src/main/assets/doc/CHANGELOG-en.md)

******

### Build

******

```powershell
.\gradlew.bat :app:assembleDebug
```

Release build:

```powershell
.\gradlew.bat :app:assembleRelease
```

Build parameters come from `version.properties`. The current minimum SDK is 24, the target SDK is 37, and JDK 21 or later is required.

The protocol ABI is supplied by repository-local AARs in `libs`:

```text
common-plugin-api.aar
protocol-wire-api.aar
ai-common-api.aar
ai-provider-api.aar
```

The runtime uses LiteRT-LM 0.15.0 from Maven. Release builds retain LiteRT-LM runtime classes and produce two ABI APKs plus one universal APK.

******

### License

******

Project source is licensed under MPL-2.0. LiteRT-LM and other third-party components remain under their respective licenses.

******

### Resource layout

******

```text
.readme/lang_*.json
.changelog/lang_*.json
.python/generate_markdown.py
app/src/main/assets/doc/CHANGELOG-*.md
app/src/main/res/values-*/strings.xml
```

`.python/generate_markdown.py` generates README files and in-app changelogs in 10 languages from JSON sources. Android strings are maintained in their own resource directories.

******

### Links

******

- AutoJs6 documentation: https://supermonster003.github.io/AutoJs6-Documentation
- LiteRT-LM project: https://github.com/google-ai-edge/LiteRT-LM


[16 KB page alignment and build verification](https://github.com/SuperMonster003/AutoJs6-Plugin-Three-Stone-AI/blob/master/docs/16kb.md)
