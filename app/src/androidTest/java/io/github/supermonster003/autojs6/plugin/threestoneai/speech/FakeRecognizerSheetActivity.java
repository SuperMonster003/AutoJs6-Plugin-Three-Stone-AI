package io.github.supermonster003.autojs6.plugin.threestoneai.speech;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

/**
 * Covers the screen under it for {@link FakeRecognizerActivity#EXTRA_SHEET_MILLIS} with a panel at the bottom, then
 * answers with the result it was given. Other than the fake recognizer it has a window, so the keyboard of the chat
 * under it goes away as it does under a real recognizer sheet. It runs in the test APK process, hence Java.
 */
public final class FakeRecognizerSheetActivity extends Activity {
    private static final long DEFAULT_MILLIS = 1_000L;
    private static final float PANEL_DP = 220f;

    private final Handler handler = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        FrameLayout root = new FrameLayout(this);
        View panel = new View(this);
        panel.setBackgroundColor(Color.GRAY);
        int height = Math.round(PANEL_DP * getResources().getDisplayMetrics().density);
        root.addView(panel, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, height, Gravity.BOTTOM));
        setContentView(root);
        Intent request = getIntent();
        long millis = request.getLongExtra(FakeRecognizerActivity.EXTRA_SHEET_MILLIS, DEFAULT_MILLIS);
        int code = request.getIntExtra(FakeRecognizerActivity.EXTRA_RESULT_CODE, RESULT_CANCELED);
        String text = request.getStringExtra(FakeRecognizerActivity.EXTRA_RESULT_TEXT);
        handler.postDelayed(() -> FakeRecognizerActivity.answer(this, code, text), millis);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
