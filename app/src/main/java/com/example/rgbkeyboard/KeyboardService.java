package com.example.rgbkeyboard;

import android.content.*;
import android.inputmethodservice.InputMethodService;
import android.media.AudioManager;
import android.os.Build;
import android.text.InputType;
import android.view.*;
import android.view.inputmethod.*;
import java.util.*;

public class KeyboardService extends InputMethodService {
    private KeyboardView view;
    private SharedPreferences prefs, words;
    private ClipboardManager clipboard;
    private boolean secret, noLearn;
    private long lastSpace;
    final List<String> clips = new ArrayList<>();

    private static final String BASE = "привет пока спасибо пожалуйста хорошо сегодня завтра вчера когда почему "
        + "конечно сейчас можно нужно буду будет очень только если чтобы потом давай ладно понятно "
        + "hello thanks please good today tomorrow when what where yes okay great because about would";

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        words = getSharedPreferences("words", MODE_PRIVATE);
        clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        clipboard.addPrimaryClipChangedListener(this::readClip);
    }

    /* History lives in memory only; clips marked sensitive are skipped. */
    private void readClip() {
        try {
            ClipData c = clipboard.getPrimaryClip();
            if (c == null || c.getItemCount() == 0) return;
            if (c.getDescription().getExtras() != null
                    && c.getDescription().getExtras().getBoolean("android.content.extra.IS_SENSITIVE")) return;
            CharSequence t = c.getItemAt(0).getText();
            if (t == null || t.length() == 0) return;
            clips.remove(t.toString());
            clips.add(0, t.toString());
            while (clips.size() > 6) clips.remove(clips.size() - 1);
        } catch (Exception ignored) { }
    }

    @Override public View onCreateInputView() {
        view = new KeyboardView(this);
        return view;
    }

    @Override public boolean onEvaluateFullscreenMode() { return false; }

    @Override public void onStartInputView(EditorInfo info, boolean restarting) {
        super.onStartInputView(info, restarting);
        int cls = info.inputType & InputType.TYPE_MASK_CLASS;
        int var = info.inputType & InputType.TYPE_MASK_VARIATION;
        secret = (cls == InputType.TYPE_CLASS_TEXT && (var == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || var == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD))
                || (cls == InputType.TYPE_CLASS_NUMBER && var == InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        noLearn = secret || (info.imeOptions & EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0;
        readClip();
        boolean numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                || cls == InputType.TYPE_CLASS_DATETIME;
        view.start(prefs, numeric, secret);
        updateState();
    }

    @Override public void onUpdateSelection(int a, int b, int c, int d, int e, int f) {
        super.onUpdateSelection(a, b, c, d, e, f);
        updateState();
    }

    private void updateState() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        if (view == null || ic == null || info == null) return;
        view.autoShift(prefs.getBoolean("autocap", true) && ic.getCursorCapsMode(info.inputType) != 0);
        view.setSuggestions(suggest(currentWord()));
    }

    private String currentWord() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || secret) return "";
        CharSequence s = ic.getTextBeforeCursor(40, 0);
        if (s == null) return "";
        int i = s.length();
        while (i > 0 && Character.isLetter(s.charAt(i - 1))) i--;
        return s.subSequence(i, s.length()).toString();
    }

    private List<String> suggest(String prefix) {
        List<String> out = new ArrayList<>();
        if (prefix.isEmpty() || !prefs.getBoolean("suggest", true)) return out;
        String p = prefix.toLowerCase();
        Map<String, Integer> found = new HashMap<>();
        for (String w : BASE.split(" ")) found.put(w, 1);
        for (Map.Entry<String, ?> e : words.getAll().entrySet())
            found.put(e.getKey(), 1 + (Integer) e.getValue());
        List<String> all = new ArrayList<>(found.keySet());
        all.sort((x, y) -> found.get(y) - found.get(x));
        for (String w : all) {
            if (w.startsWith(p) && !w.equals(p)) {
                out.add(Character.isUpperCase(prefix.charAt(0))
                        ? Character.toUpperCase(w.charAt(0)) + w.substring(1) : w);
                if (out.size() == 3) break;
            }
        }
        return out;
    }

    private void learn() {
        String w = currentWord().toLowerCase();
        if (!noLearn && w.length() > 2) words.edit().putInt(w, words.getInt(w, 0) + 1).apply();
    }

    void type(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (s.length() == 1 && ".,!?".contains(s)) learn();
        ic.commitText(s, 1);
    }

    void space() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        long now = System.currentTimeMillis();
        CharSequence b = ic.getTextBeforeCursor(2, 0);
        if (now - lastSpace < 600 && b != null && b.length() == 2
                && Character.isLetterOrDigit(b.charAt(0)) && b.charAt(1) == ' ') {
            ic.deleteSurroundingText(1, 0);
            ic.commitText(". ", 1);
            lastSpace = 0;
        } else {
            learn();
            ic.commitText(" ", 1);
            lastSpace = now;
        }
    }

    void pick(String word) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(currentWord().length(), 0);
        ic.commitText(word, 1);
        learn();
        ic.commitText(" ", 1);
        ic.endBatchEdit();
    }

    void delete() { sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL); }

    void moveCursor(int dir) {
        sendDownUpKeyEvents(dir < 0 ? KeyEvent.KEYCODE_DPAD_LEFT : KeyEvent.KEYCODE_DPAD_RIGHT);
    }

    void enter() {
        InputConnection ic = getCurrentInputConnection();
        EditorInfo info = getCurrentInputEditorInfo();
        if (ic == null || info == null) return;
        learn();
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        if ((info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0
                && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED)
            ic.performEditorAction(action);
        else sendDownUpKeyEvents(KeyEvent.KEYCODE_ENTER);
    }

    void voice() {
        InputMethodManager m = (InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        for (InputMethodInfo i : m.getEnabledInputMethodList())
            for (InputMethodSubtype s : m.getEnabledInputMethodSubtypeList(i, true))
                if ("voice".equals(s.getMode()) && Build.VERSION.SDK_INT >= 28) {
                    switchInputMethod(i.getId(), s);
                    return;
                }
        picker();
    }

    void picker() { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker(); }

    void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    void feedback(View v) {
        if (prefs.getBoolean("vibrate", true)) v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        if (prefs.getBoolean("sound", false))
            ((AudioManager) getSystemService(AUDIO_SERVICE)).playSoundEffect(AudioManager.FX_KEYPRESS_STANDARD);
    }
}
