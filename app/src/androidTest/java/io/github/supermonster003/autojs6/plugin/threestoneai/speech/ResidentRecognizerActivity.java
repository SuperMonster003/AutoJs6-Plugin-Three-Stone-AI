package io.github.supermonster003.autojs6.plugin.threestoneai.speech;

import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;

import java.util.ArrayList;

/**
 * Another app in front that recognizes through 3-Macaw Speech's {@code RecognitionService} (roadmap P6-6, Macaw D56 /
 * D57): the service takes the microphone over from the wake session while it listens. The caller needs the microphone
 * permission, which only this test APK holds (device_resident_check.py grants it). What it hears is dropped; {@link Stop}
 * answers its length, or minus the error code, and closes it. Standalone test-APK class: no target APK classes or
 * Kotlin runtime on its process classpath.
 */
public final class ResidentRecognizerActivity extends Activity implements RecognitionListener {
    static final String SERVICE = "io.github.supermonster003.autojs6.plugin.three.macaw.speech/"
        + "io.github.supermonster003.autojs6.plugin.three.macaw.speech.recognition.MacawRecognitionService";
    /** No outcome yet. */
    static final int PENDING = Integer.MIN_VALUE;

    private static volatile ResidentRecognizerActivity current;
    private static volatile int outcome = PENDING;
    private SpeechRecognizer recognizer;

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        current = this;
        outcome = PENDING;
    }

    @Override protected void onResume() {
        super.onResume();
        if (recognizer != null) return;
        recognizer = SpeechRecognizer.createSpeechRecognizer(this, ComponentName.unflattenFromString(SERVICE));
        recognizer.setRecognitionListener(this);
        recognizer.startListening(new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM));
    }

    @Override protected void onDestroy() {
        if (recognizer != null) recognizer.destroy();
        recognizer = null;
        if (current == this) current = null;
        super.onDestroy();
    }

    @Override public void onResults(Bundle results) {
        ArrayList<String> texts = results == null ? null : results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
        outcome = texts == null || texts.isEmpty() ? 0 : texts.get(0).length();
        finish();
    }

    @Override public void onError(int error) {
        outcome = -error;
        finish();
    }

    @Override public void onReadyForSpeech(Bundle params) {}
    @Override public void onBeginningOfSpeech() {}
    @Override public void onRmsChanged(float rmsdB) {}
    @Override public void onBufferReceived(byte[] buffer) {}
    @Override public void onEndOfSpeech() {}
    @Override public void onPartialResults(Bundle partialResults) {}
    @Override public void onEvent(int eventType, Bundle params) {}

    /** Closes the recognizer if it is still open; an ordered broadcast gets the outcome as its result code. */
    public static final class Stop extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            ResidentRecognizerActivity activity = current;
            current = null;
            if (activity != null) activity.finish();
            if (isOrderedBroadcast()) setResultCode(outcome);
        }
    }
}
