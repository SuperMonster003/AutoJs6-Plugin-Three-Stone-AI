package io.github.supermonster003.autojs6.plugin.threestoneai;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;
import android.os.SystemClock;
import android.system.Os;
import android.system.OsConstants;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;

import org.autojs.plugin.ai.provider.api.IAiProvider;
import org.autojs.plugin.common.api.IPluginInfoProvider;
import org.autojs.plugin.common.api.PluginInfo;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileReader;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.zip.ZipFile;

/** No AndroidX runner, Kotlin runtime names, app implementation classes or debug resource IDs. */
public class ReleaseAbiSmokeInstrumentation extends Instrumentation {
    private static final String PACKAGE = "io.github.supermonster003.autojs6.plugin.threestoneai";
    private static final String PLUGIN_PERMISSION = "org.autojs.permission.PLUGIN";
    private static final String INFO_SERVICE = PACKAGE + ".ThreeStoneAiPluginInfoService";
    private static final String PROVIDER_SERVICE = PACKAGE + ".provider.ThreeStoneAiProviderService";
    private static final String RUNTIME_SERVICE = PACKAGE + ".provider.ThreeStoneAiRuntimeService";
    // The tags of ChatViewTags; literals, because the release APK is shrunk.
    private static final String COMPOSER_INPUT = "chat-composer-input";
    private static final String COMPOSER_MIC = "chat-composer-mic";
    private static final String EN_REFERENCE =
            "AFTER EARLY NIGHTFALL THE YELLOW LAMPS WOULD LIGHT UP HERE AND THERE THE SQUALID QUARTER OF THE BROTHELS";
    private Bundle arguments;

    @Override
    public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        this.arguments = arguments == null ? new Bundle() : arguments;
        start();
    }

    @Override
    public void onStart() {
        Bundle result = new Bundle();
        if ("true".equals(arguments.getString("state"))) {
            try {
                result.putString("state", readState().toString());
                finish(Activity.RESULT_OK, result);
            } catch (Throwable failure) {
                result.putString("failure", failure.toString());
                finish(Activity.RESULT_CANCELED, result);
            }
            return;
        }
        if ("true".equals(arguments.getString("dictation"))) {
            try {
                verifyLiveDictation(result);
                result.putString("liveDictation", "passed");
                finish(Activity.RESULT_OK, result);
            } catch (Throwable failure) {
                result.putString("liveDictation", "failed");
                result.putString("failure", failure.toString());
                finish(Activity.RESULT_CANCELED, result);
            }
            return;
        }
        try {
            String expectedBitness = arguments.getString("process64");
            if (expectedBitness != null) {
                require(Boolean.parseBoolean(expectedBitness) == Process.is64Bit(), "Unexpected process bitness");
            }
            verifyWake();
            verifyInfo();
            verifyProvider();
            verifyModelManager();
            try (BufferedReader maps = new BufferedReader(new FileReader("/proc/self/maps"))) {
                String line;
                while ((line = maps.readLine()) != null) {
                    require(!line.contains("liblitertlm_jni.so"), "Smoke unexpectedly loaded LiteRT-LM");
                }
            }
            result.putString("releaseAbiSmoke", "passed");
            result.putString("process64", Boolean.toString(Process.is64Bit()));
            result.putLong("pageSize", Os.sysconf(OsConstants._SC_PAGESIZE));
            finish(Activity.RESULT_OK, result);
        } catch (Throwable failure) {
            result.putString("releaseAbiSmoke", "failed");
            result.putString("failure", failure.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }

    private void verifyWake() throws Exception {
        Intent wake = new Intent("org.autojs.plugin.action.WAKE")
                .addCategory(Intent.CATEGORY_DEFAULT).setPackage(PACKAGE);
        List<ResolveInfo> matches = getTargetContext().getPackageManager()
                .queryIntentActivities(wake, PackageManager.MATCH_DEFAULT_ONLY);
        require(matches.size() == 1, "Wake discovery differs");
        require("org.autojs.permission.PLUGIN".equals(matches.get(0).activityInfo.permission), "Wake permission differs");
        require(matches.get(0).activityInfo.theme == android.R.style.Theme_NoDisplay, "Wake theme differs");
        // Exercise activation from the plugin UID; OEM/host-UID activation is separate evidence.
        runOnMainSync(() -> getTargetContext().startActivity(wake.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        waitForIdleSync();
    }

    @SuppressWarnings("deprecation")
    private void verifyInfo() throws Exception {
        Intent infoIntent = new Intent("org.autojs.plugin.INFO").addCategory("three-stone-ai");
        require(Collections.singletonMap(INFO_SERVICE, PLUGIN_PERMISSION).equals(declaredServices(infoIntent)),
                "INFO service discovery differs");
        withBinder(infoIntent, INFO_SERVICE, binder -> {
            require(IPluginInfoProvider.DESCRIPTOR.equals(binder.getInterfaceDescriptor()), "INFO descriptor differs");
            PluginInfo info = IPluginInfoProvider.Stub.asInterface(binder).getInfo();
            PackageInfo installed = getTargetContext().getPackageManager().getPackageInfo(PACKAGE, 0);
            long code = Build.VERSION.SDK_INT >= 28 ? installed.getLongVersionCode() : installed.versionCode;
            require(info != null && info.getVersionCode() == code, "INFO installed version code differs");
            require(installed.versionName.equals(info.getVersionName()), "INFO installed version name differs");
            require("three-stone-ai".equals(info.getId()), "INFO identity differs");
            require(new HashSet<>(Arrays.asList("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))
                    .equals(new HashSet<>(Arrays.asList(info.getSupportedAbis()))), "INFO ABIs differ");
        });
        // The host and the official index prefer the build-written meta-data to INFO.
        String declared = getTargetContext().getPackageManager()
                .getApplicationInfo(PACKAGE, PackageManager.GET_META_DATA).metaData
                .getString("org.autojs.plugin.contract.SUPPORTED_ABIS");
        require(declared != null && new HashSet<>(Arrays.asList("armeabi-v7a", "arm64-v8a", "x86", "x86_64"))
                .equals(new HashSet<>(Arrays.asList(declared.split(",")))), "SUPPORTED_ABIS meta-data differs");
    }

    private void verifyProvider() throws Exception {
        // Since 1.5.0 the action has two services: the host-facing provider and the runtime service that
        // independently signed apps reach with the AI_RUNTIME permission. Only the host-facing one is bound.
        Intent provider = new Intent("org.autojs.plugin.AI_PROVIDER");
        Map<String, String> services = new HashMap<>();
        services.put(PROVIDER_SERVICE, PLUGIN_PERMISSION);
        services.put(RUNTIME_SERVICE, "org.autojs.permission.AI_RUNTIME");
        require(services.equals(declaredServices(provider)), "AI service discovery differs");
        withBinder(provider, PROVIDER_SERVICE, binder -> {
            require("org.autojs.plugin.ai.provider.api.IAiProvider".equals(binder.getInterfaceDescriptor()), "AI descriptor differs");
            try {
                IAiProvider.Stub.asInterface(binder).getCapabilities();
                throw new AssertionError("Non-host UID unexpectedly accepted");
            } catch (SecurityException expected) {
                // This is a real cross-process Binder call, with the production caller verifier.
            }
        });
    }

    private void verifyModelManager() throws Exception {
        boolean runtimeExpected = false;
        try (ZipFile apk = new ZipFile(getTargetContext().getApplicationInfo().sourceDir)) {
            if (Process.is64Bit()) {
                for (String abi : Build.SUPPORTED_64_BIT_ABIS) {
                    runtimeExpected |= apk.getEntry("lib/" + abi + "/liblitertlm_jni.so") != null;
                }
            }
        }
        final boolean hasRuntime = runtimeExpected;
        Activity activity = startActivitySync(new Intent().setClassName(PACKAGE, PACKAGE + ".ModelManagerActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        try {
            waitForIdleSync();
            runOnMainSync(() -> {
                View root = activity.findViewById(android.R.id.content);
                TextView notice = findText(root, text(activity, "model_local_runtime_unavailable"));
                require((notice == null) == hasRuntime, "Local runtime notice differs from installed APK");
                if (!hasRuntime) {
                    for (String name : Arrays.asList("button_import_model", "button_browse_litert_models")) {
                        TextView button = findText(root, text(activity, name));
                        require(button != null && !button.isEnabled(), "Unavailable local action enabled");
                    }
                }
            });
        } finally {
            runOnMainSync(activity::finish);
        }
    }

    /**
     * Digests of the data an update must keep, read in the app's own process, so that they can also be compared on a
     * release build, where run-as is refused: the documents (and the JSON ones again without the counters a rewrite
     * raises), every preference entry, the names and sizes in files/models and the number of attachment files. The
     * caller prints only which items are the same; neither content nor digests.
     */
    private JSONObject readState() throws Exception {
        File data = new File(getTargetContext().getApplicationInfo().dataDir);
        JSONObject state = new JSONObject();
        for (String path : Arrays.asList("files/ai-default-target/default-target", "files/ai-profiles/profiles.json",
                "files/models/catalog.json", "files/conversation-history.bin")) {
            byte[] content = read(new File(data, path));
            state.put(path, content == null ? "" : digest(content));
            if (content != null && path.endsWith(".json")) {
                state.put(path + " (content)", digest(canonical(
                        new JSONObject(new String(content, StandardCharsets.UTF_8))).getBytes(StandardCharsets.UTF_8)));
            }
        }
        String[] names = new File(data, "shared_prefs").list();
        for (String file : names == null ? new String[0] : names) {
            if (!file.endsWith(".xml")) continue;
            String name = file.substring(0, file.length() - 4);
            JSONObject entries = new JSONObject();
            for (Map.Entry<String, ?> entry : getTargetContext()
                    .getSharedPreferences(name, Context.MODE_PRIVATE).getAll().entrySet()) {
                // Written by the app itself: the daily automatic update check runs when a page opens.
                if (name.equals("app-update-settings") && entry.getKey().equals("last-automatic-attempt")) continue;
                Object value = entry.getValue();
                String text = value instanceof java.util.Set ? new TreeSet<>((java.util.Set<?>) value).toString()
                        : value.getClass().getSimpleName() + ":" + value;
                entries.put(entry.getKey(), digest(text.getBytes(StandardCharsets.UTF_8)));
            }
            state.put("prefs " + name, entries);
        }
        TreeMap<String, Long> models = new TreeMap<>();
        listModels(new File(data, "files/models"), "", models);
        state.put("files/models (names and sizes)", digest(models.toString().getBytes(StandardCharsets.UTF_8)));
        state.put("entries in files/models", models.size());
        state.put("stored attachment files", countFiles(new File(data, "files/attachments")));
        return state;
    }

    private static void listModels(File directory, String prefix, Map<String, Long> into) {
        File[] files = directory.listFiles();
        for (File file : files == null ? new File[0] : files) {
            String path = prefix + file.getName();
            // The catalog is compared by its content.
            if (file.isDirectory()) listModels(file, path + "/", into);
            else if (!path.equals("catalog.json")) into.put(path, file.length());
        }
    }

    private static int countFiles(File directory) {
        int count = 0;
        File[] files = directory.listFiles();
        for (File file : files == null ? new File[0] : files) count += file.isDirectory() ? countFiles(file) : 1;
        return count;
    }

    /** The JSON value with sorted keys and without the counters that every rewrite raises. */
    private static String canonical(Object value) throws Exception {
        StringBuilder text = new StringBuilder();
        if (value instanceof JSONObject) {
            TreeSet<String> keys = new TreeSet<>();
            ((JSONObject) value).keys().forEachRemaining(keys::add);
            text.append('{');
            for (String key : keys) {
                if (key.equals("revision") || key.equals("updatedAtEpochMillis")) continue;
                text.append(JSONObject.quote(key)).append(':').append(canonical(((JSONObject) value).get(key))).append(',');
            }
            return text.append('}').toString();
        }
        if (value instanceof JSONArray) {
            text.append('[');
            for (int index = 0; index < ((JSONArray) value).length(); index++) {
                text.append(canonical(((JSONArray) value).get(index))).append(',');
            }
            return text.append(']').toString();
        }
        return value instanceof String ? JSONObject.quote((String) value) : String.valueOf(value);
    }

    private static byte[] read(File file) throws Exception {
        if (!file.isFile()) return null;
        try (InputStream input = new FileInputStream(file)) {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            byte[] buffer = new byte[65_536];
            for (int count = input.read(buffer); count >= 0; count = input.read(buffer)) output.write(buffer, 0, count);
            return output.toByteArray();
        }
    }

    private static String digest(byte[] content) throws Exception {
        StringBuilder text = new StringBuilder();
        for (byte part : MessageDigest.getInstance("SHA-256").digest(content)) {
            text.append(String.format(Locale.ROOT, "%02x", part));
        }
        return text.toString();
    }

    /**
     * One press on the microphone of the chat page with the real 3-Macaw Speech: the button becomes a stop button, the
     * input box says it listens, en.wav played through the phone's own speaker appears in the box as text, and the
     * second press ends it. Runs only on request, after the maintainer agreed to the sound; the media volume is raised
     * to minVolume percent only when lower and restored. The text is compared here and removed from the box again, and
     * never stored or reported; nothing is sent. The chat page stores every change of the box as the draft and the
     * conversation it shows, asynchronously, and the process ends with this run, so both preference files are written
     * back at the end, once the page is destroyed.
     */
    private void verifyLiveDictation(Bundle result) throws Exception {
        Map<String, Map<String, ?>> kept = new HashMap<>();
        for (String name : Arrays.asList("chat-composer-draft", "conversation-navigation")) {
            kept.put(name, new HashMap<>(getTargetContext().getSharedPreferences(name, Context.MODE_PRIVATE).getAll()));
        }
        Activity activity = startActivitySync(new Intent().setClassName(PACKAGE, PACKAGE + ".ChatActivity")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        View root = activity.getWindow().getDecorView();
        EditText[] input = new EditText[1];
        View[] mic = new View[1];
        String[] draft = new String[1];
        waitFor("the chat page is ready", 20_000L, () -> {
            input[0] = root.findViewWithTag(COMPOSER_INPUT);
            mic[0] = root.findViewWithTag(COMPOSER_MIC);
            return input[0] != null && mic[0] != null && mic[0].isShown() && mic[0].isEnabled() && root.hasWindowFocus();
        });
        String start = text(activity, "speech_dictate");
        String stop = text(activity, "speech_dictation_stop");
        String listening = text(activity, "speech_live_dictation_listening");
        runOnMainSync(() -> {
            require(start.contentEquals(mic[0].getContentDescription()), "The microphone is busy before the press");
            draft[0] = input[0].getText().toString();
            input[0].setText("");
        });
        AudioManager audio = (AudioManager) getTargetContext().getSystemService(Context.AUDIO_SERVICE);
        int volume = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int maximum = audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
        int wanted = (maximum * Integer.parseInt(arguments.getString("minVolume", "70")) + 99) / 100;
        MediaPlayer player = new MediaPlayer();
        try {
            long pressed = SystemClock.elapsedRealtime();
            runOnMainSync(() -> mic[0].performClick());
            waitFor("the microphone button is a stop button", 15_000L, () -> stop.contentEquals(mic[0].getContentDescription()));
            waitFor("the input box says it listens", 20_000L, () -> listening.contentEquals(String.valueOf(input[0].getHint())));
            result.putLong("readyMillis", SystemClock.elapsedRealtime() - pressed);
            if (volume < wanted) audio.setStreamVolume(AudioManager.STREAM_MUSIC, wanted, 0);
            result.putString("volume", Math.max(volume, wanted) + "/" + maximum + "(was " + volume + ")");
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            try (AssetFileDescriptor file = getContext().getAssets().openFd("test-audio/en.wav")) {
                player.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
            }
            player.prepare();
            player.start();
            long played = SystemClock.elapsedRealtime();
            // Offline models show a sentence only when it is over; streaming ones show it while it is spoken.
            waitFor("the sentence appears in the input box", 30_000L, () -> input[0].length() > 0);
            result.putLong("firstTextMillis", SystemClock.elapsedRealtime() - played);
            waitFor("the recording is over", 15_000L, () -> !player.isPlaying());
            SystemClock.sleep(2_500L);
            waitFor("it still listens after the sentence", 1_000L, () -> stop.contentEquals(mic[0].getContentDescription()));
            runOnMainSync(() -> mic[0].performClick());
            waitFor("the second press ends the dictation", 10_000L, () -> start.contentEquals(mic[0].getContentDescription()));
            String[] heard = new String[1];
            runOnMainSync(() -> heard[0] = input[0].getText().toString());
            double cer = cer(EN_REFERENCE, heard[0]);
            result.putInt("characters", heard[0].length());
            result.putString("cer", String.format(Locale.ROOT, "%.3f", cer));
            require(cer < 0.5, "The dictated sentence differs too much");
        } finally {
            player.release();
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0);
            result.putString("volumeRestored",
                    Boolean.toString(audio.getStreamVolume(AudioManager.STREAM_MUSIC) == volume));
            runOnMainSync(() -> {
                if (stop.contentEquals(mic[0].getContentDescription())) mic[0].performClick();
                input[0].setText(draft[0]);
                activity.finish();
            });
            try {
                waitFor("the chat page is destroyed", 10_000L, activity::isDestroyed);
            } finally {
                for (Map.Entry<String, Map<String, ?>> file : kept.entrySet()) {
                    SharedPreferences.Editor editor = getTargetContext()
                            .getSharedPreferences(file.getKey(), Context.MODE_PRIVATE).edit().clear();
                    for (Map.Entry<String, ?> entry : file.getValue().entrySet()) {
                        editor.putString(entry.getKey(), (String) entry.getValue());
                    }
                    require(editor.commit(), "The preferences " + file.getKey() + " were not written back");
                }
            }
        }
    }

    /** Checks on the main thread until it holds; not waitForIdleSync, which never returns while something animates. */
    private void waitFor(String what, long timeoutMillis, Check check) {
        long deadline = SystemClock.elapsedRealtime() + timeoutMillis;
        boolean[] holds = new boolean[1];
        while (true) {
            runOnMainSync(() -> holds[0] = check.holds());
            if (holds[0]) return;
            require(SystemClock.elapsedRealtime() < deadline, "Timed out: " + what);
            SystemClock.sleep(100L);
        }
    }

    /** Character error rate, ignoring case, white space and punctuation (as VoiceTestAudio). */
    private static double cer(String reference, String hypothesis) {
        String r = normalize(reference);
        String h = normalize(hypothesis);
        int[] previous = new int[h.length() + 1];
        for (int i = 0; i <= h.length(); i++) previous[i] = i;
        for (int i = 1; i <= r.length(); i++) {
            int[] current = new int[h.length() + 1];
            current[0] = i;
            for (int j = 1; j <= h.length(); j++) {
                int substitution = previous[j - 1] + (r.charAt(i - 1) == h.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(Math.min(previous[j] + 1, current[j - 1] + 1), substitution);
            }
            previous = current;
        }
        return (double) previous[h.length()] / r.length();
    }

    private static String normalize(String text) {
        StringBuilder kept = new StringBuilder();
        for (char letter : text.toUpperCase(Locale.ROOT).toCharArray()) {
            if (Character.isLetterOrDigit(letter)) kept.append(letter);
        }
        return kept.toString();
    }

    /** Every service of this package that resolves the intent, by class name, with its required permission. */
    private Map<String, String> declaredServices(Intent intent) {
        Map<String, String> services = new HashMap<>();
        for (ResolveInfo match : getTargetContext().getPackageManager()
                .queryIntentServices(new Intent(intent).setPackage(PACKAGE), 0)) {
            require(services.put(match.serviceInfo.name, String.valueOf(match.serviceInfo.permission)) == null,
                    "Service declared twice");
        }
        return services;
    }

    private void withBinder(Intent intent, String service, BinderCheck check) throws Exception {
        String permission = declaredServices(intent).get(service);
        require(permission != null, "Service discovery differs");
        require(PLUGIN_PERMISSION.equals(permission), "Service permission differs");
        intent.setComponent(new ComponentName(PACKAGE, service));
        CountDownLatch ready = new CountDownLatch(1);
        IBinder[] remote = new IBinder[1];
        ServiceConnection connection = new ServiceConnection() {
            @Override public void onServiceConnected(ComponentName name, IBinder binder) {
                remote[0] = binder;
                ready.countDown();
            }
            @Override public void onServiceDisconnected(ComponentName name) { }
        };
        require(getTargetContext().bindService(intent, connection, Context.BIND_AUTO_CREATE), "Service bind rejected");
        try {
            require(ready.await(10, TimeUnit.SECONDS), "Service bind timed out");
            check.run(remote[0]);
        } finally {
            getTargetContext().unbindService(connection);
        }
    }

    private static String text(Activity activity, String name) {
        int id = activity.getResources().getIdentifier(name, "string", PACKAGE);
        require(id != 0, "Missing resource " + name);
        return activity.getString(id);
    }

    private static TextView findText(View view, String text) {
        if (view instanceof TextView && text.contentEquals(((TextView) view).getText())) return (TextView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                TextView found = findText(group.getChildAt(index), text);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }

    private interface Check {
        boolean holds();
    }

    private interface BinderCheck {
        void run(IBinder binder) throws Exception;
    }
}
