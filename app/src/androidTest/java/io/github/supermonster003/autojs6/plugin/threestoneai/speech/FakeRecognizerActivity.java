package io.github.supermonster003.autojs6.plugin.threestoneai.speech;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.speech.RecognizerIntent;

import java.util.ArrayList;

/**
 * Answers RECOGNIZE_SPEECH with the reply scripted in the request's test extras. With
 * {@link #EXTRA_ECHO} it returns the standard request extras instead, so the test can check them.
 * A script ({@link #EXTRA_SCRIPT_ID} with codes and texts) answers successive requests in order and
 * repeats its last entry. Its position is kept in this package's preferences, not in memory: with a
 * large local model loaded the system may end this process between two requests (XQ-DQ72 with Gemma 4
 * E4B), which replayed the script from its first entry. With {@link #EXTRA_SHEET_MILLIS} the answer comes
 * from {@link FakeRecognizerSheetActivity}, which has a window and shows for that long: like a real
 * recognizer sheet it takes the window focus, so the keyboard of the chat goes away and comes back.
 */
public final class FakeRecognizerActivity extends Activity {
    static final String EXTRA_RESULT_CODE = "io.github.supermonster003.threestoneai.test.RESULT_CODE";
    static final String EXTRA_RESULT_TEXT = "io.github.supermonster003.threestoneai.test.RESULT_TEXT";
    static final String EXTRA_ECHO = "io.github.supermonster003.threestoneai.test.ECHO";
    static final String EXTRA_SCRIPT_ID = "io.github.supermonster003.threestoneai.test.SCRIPT_ID";
    static final String EXTRA_SCRIPT_CODES = "io.github.supermonster003.threestoneai.test.SCRIPT_CODES";
    static final String EXTRA_SCRIPT_TEXTS = "io.github.supermonster003.threestoneai.test.SCRIPT_TEXTS";

    static final String EXTRA_SHEET_MILLIS = "io.github.supermonster003.threestoneai.test.SHEET_MILLIS";

    private static final String SCRIPT_PREFERENCES = "fake-recognizer-script";
    private static final String KEY_SCRIPT_ID = "id";
    private static final String KEY_SCRIPT_INDEX = "index";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Intent request = getIntent();
        int code = request.getIntExtra(EXTRA_RESULT_CODE, RESULT_CANCELED);
        String text = request.getStringExtra(EXTRA_RESULT_TEXT);
        String id = request.getStringExtra(EXTRA_SCRIPT_ID);
        int[] codes = request.getIntArrayExtra(EXTRA_SCRIPT_CODES);
        String[] texts = request.getStringArrayExtra(EXTRA_SCRIPT_TEXTS);
        if (id != null && codes != null && texts != null && codes.length > 0 && codes.length == texts.length) {
            SharedPreferences position = getSharedPreferences(SCRIPT_PREFERENCES, MODE_PRIVATE);
            int next = id.equals(position.getString(KEY_SCRIPT_ID, null)) ? position.getInt(KEY_SCRIPT_INDEX, 0) : 0;
            position.edit().putString(KEY_SCRIPT_ID, id).putInt(KEY_SCRIPT_INDEX, next + 1).commit();
            int index = Math.min(next, codes.length - 1);
            code = codes[index];
            text = texts[index];
        }
        if (request.getBooleanExtra(EXTRA_ECHO, false)) {
            text = request.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL)
                + "|" + request.getStringExtra(RecognizerIntent.EXTRA_LANGUAGE)
                + "|" + request.getStringExtra(RecognizerIntent.EXTRA_PROMPT)
                + "|" + request.getIntExtra(RecognizerIntent.EXTRA_MAX_RESULTS, -1);
        }
        long sheetMillis = request.getLongExtra(EXTRA_SHEET_MILLIS, 0L);
        if (sheetMillis > 0L) {
            startActivity(new Intent(this, FakeRecognizerSheetActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_FORWARD_RESULT)
                .putExtra(EXTRA_SHEET_MILLIS, sheetMillis)
                .putExtra(EXTRA_RESULT_CODE, code)
                .putExtra(EXTRA_RESULT_TEXT, text));
            finish();
            return;
        }
        answer(this, code, text);
    }

    /** Gives the text back as the only recognizer result and closes the activity. */
    static void answer(Activity activity, int code, String text) {
        Intent data = null;
        if (text != null && !text.isEmpty()) {
            ArrayList<String> results = new ArrayList<>();
            results.add(text);
            data = new Intent().putStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS, results);
        }
        activity.setResult(code, data);
        activity.finish();
    }
}
