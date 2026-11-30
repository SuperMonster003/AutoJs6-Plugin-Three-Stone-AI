package io.github.supermonster003.autojs6.plugin.threestoneai.speech;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;

/**
 * Another app recording in front (roadmap P6-4): the system then gives the microphone to it and silence to 3-Macaw Speech.
 * What it reads is dropped. {@link Stop} closes it and answers the loudest sample. Standalone test-APK class: no target APK
 * classes or Kotlin runtime on its process classpath.
 */
public final class ResidentRecorderActivity extends Activity {
    private static volatile ResidentRecorderActivity current;
    private static volatile int peak;
    private volatile boolean recording;

    @Override protected void onResume() {
        super.onResume();
        current = this;
        peak = 0;
        recording = true;
        new Thread(this::record).start();
    }

    @Override protected void onPause() {
        recording = false;
        super.onPause();
    }

    @SuppressLint("MissingPermission")
    private void record() {
        short[] block = new short[1600];
        AudioRecord record = new AudioRecord(MediaRecorder.AudioSource.MIC, 16000, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, 32000);
        try {
            record.startRecording();
            while (recording) {
                int read = record.read(block, 0, block.length);
                for (int i = 0; i < read; i++) peak = Math.max(peak, Math.abs(block[i]));
            }
        } catch (IllegalStateException ignored) {
            // Without the permission there is nothing to record; the peak stays 0.
        } finally {
            record.release();
        }
    }

    /** Closes the recorder; an ordered broadcast gets the loudest sample as its result code. */
    public static final class Stop extends BroadcastReceiver {
        @Override public void onReceive(Context context, Intent intent) {
            ResidentRecorderActivity activity = current;
            current = null;
            if (activity != null) activity.finish();
            if (isOrderedBroadcast()) setResultCode(peak);
        }
    }
}
