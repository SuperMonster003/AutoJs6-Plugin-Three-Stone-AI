package io.github.supermonster003.autojs6.plugin.threestoneai.speech;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Handler;
import android.os.Looper;

import java.io.File;

/**
 * Plays a pushed wake word from the test APK's own process, so that a check needs no instrumentation (roadmap P6-5): with
 * one, Android lets the app under test open screens it may not open on its own. The media volume is raised to the asked
 * percentage only while the word plays. Standalone test-APK class: no target APK classes or Kotlin runtime.
 */
public final class ResidentPlayerReceiver extends BroadcastReceiver {
    /** Nothing else keeps the player while it plays. */
    private static MediaPlayer playing;

    @Override public void onReceive(Context context, Intent intent) {
        // A leaf name only: the files are the ones the script put into this app's own directory.
        File file = new File(context.getFilesDir(), new File(String.valueOf(intent.getStringExtra("file"))).getName());
        AudioManager audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
        int before = audio.getStreamVolume(AudioManager.STREAM_MUSIC);
        int wanted = (audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) * intent.getIntExtra("volume", 70) + 99) / 100;
        PendingResult result = goAsync();
        MediaPlayer player = new MediaPlayer();
        playing = player;
        try {
            player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build());
            player.setDataSource(file.getPath());
            player.prepare();
        } catch (java.io.IOException e) {
            player.release();
            result.setResultCode(2);
            result.finish();
            return;
        }
        if (wanted > before) audio.setStreamVolume(AudioManager.STREAM_MUSIC, wanted, 0);
        Handler main = new Handler(Looper.getMainLooper());
        Runnable end = () -> {
            if (playing != player) return;
            playing = null;
            player.release();
            audio.setStreamVolume(AudioManager.STREAM_MUSIC, before, 0);
            result.setResultCode(1);
            result.finish();
        };
        player.setOnCompletionListener(done -> end.run());
        player.start();
        // The completion may not arrive on a phone that dozes.
        main.postDelayed(end, player.getDuration() + 1_500L);
    }
}
