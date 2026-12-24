package com.example.rgbkeyboard;

import android.content.*;
import android.inputmethodservice.InputMethodService;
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
    Clips clips;
    private Feedback feedback;
    volatile Emoji emoji;
    private final Words russian = new Words(), english = new Words();
    private volatile boolean ready;
    private SharedPreferences pairs;
    private String glided;                        // word just entered by swipe
    private List<String> alternatives;
    private String corrected, original;           // the last automatic correction

    private static final String BASE_RU = "я в не и что это на привет пока спасибо пожалуйста хорошо сегодня завтра "
        + "вчера когда почему конечно сейчас можно нужно буду будет очень только если чтобы потом давай ладно";
    private static final String BASE_EN = "i the and you to a hello thanks please good today tomorrow when what "
        + "where yes okay great because about would";

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("settings", MODE_PRIVATE);
        words = getSharedPreferences("words", MODE_PRIVATE);
        pairs = getSharedPreferences("pairs", MODE_PRIVATE);
        new Thread(() -> {
            load(russian, "ru.txt", BASE_RU);
            load(english, "en.txt", BASE_EN);
            ready = true;
            android.graphics.Paint font = new android.graphics.Paint();
            try (java.io.InputStream in = getAssets().open("emoji.txt")) {
                emoji = Emoji.parse(in, font::hasGlyph);
            } catch (java.io.IOException ignored) { }      // the view falls back to a short set
        }).start();
        clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        feedback = new Feedback(this, prefs);
        clips = new Clips(getSharedPreferences("clips", MODE_PRIVATE));
        clipboard.addPrimaryClipChangedListener(() -> {
            readClip(true);
            if (view != null) view.invalidate();
        });
    }

    /* The full dictionary is added by the build; a short list stands in without it. */
    private void load(Words target, String file, String base) {
        try (java.io.InputStream in = getAssets().open(file)) {
            target.load(in);
        } catch (java.io.IOException e) {
            for (String w : base.split(" ")) target.add(w);
        }
    }

    /* History is kept on the phone; clips marked sensitive are skipped. */
    private void readClip(boolean fresh) {
        try {
            ClipData c = clipboard.getPrimaryClip();
            if (c == null || c.getItemCount() == 0) return;
            if (c.getDescription().getExtras() != null
                    && c.getDescription().getExtras().getBoolean("android.content.extra.IS_SENSITIVE")) return;
            CharSequence t = c.getItemAt(0).getText();
            if (t == null || t.length() == 0) return;
            clips.add(t.toString(), fresh);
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
        readClip(false);
        boolean numeric = cls == InputType.TYPE_CLASS_NUMBER || cls == InputType.TYPE_CLASS_PHONE
                || cls == InputType.TYPE_CLASS_DATETIME;
        int action = info.imeOptions & EditorInfo.IME_MASK_ACTION;
        String enter = (info.imeOptions & EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0 ? "⏎"
                : action == EditorInfo.IME_ACTION_SEARCH ? "Найти"
                : action == EditorInfo.IME_ACTION_SEND ? "Отпр."
                : action == EditorInfo.IME_ACTION_GO ? "Перейти"
                : action == EditorInfo.IME_ACTION_NEXT ? "Далее"
                : action == EditorInfo.IME_ACTION_DONE ? "Готово" : "⏎";
        glided = null;
        corrected = null;
        view.start(prefs, numeric, secret, enter);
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
        view.setSuggestions(suggestions(ic));
        String start = currentWord().toLowerCase();
        Words dictionary = start.matches(".*[a-z].*") || start.isEmpty() && !view.isRussian() ? english : russian;
        view.setLikely(ready && !secret && prefs.getBoolean("smart", true)
                ? dictionary.nextLetters(start) : Collections.<Character, Float>emptyMap());
    }

    private List<String> suggestions(InputConnection ic) {
        if (secret || !prefs.getBoolean("suggest", true)) return new ArrayList<>();
        if (glided != null) {
            CharSequence b = ic.getTextBeforeCursor(glided.length() + 1, 0);
            if (b != null && b.toString().equals(glided + " ")) return alternatives;
            glided = null;
        }
        String typed = currentWord();
        if (typed.isEmpty()) return nextWords();
        String low = typed.toLowerCase();
        Words dictionary = low.matches(".*[а-яё].*") ? russian : english;
        List<String> found = ready ? dictionary.suggest(low, learned()) : new ArrayList<>(Collections.singletonList(low));
        List<String> out = new ArrayList<>();
        for (String w : found) out.add(Character.isUpperCase(typed.charAt(0)) ? capital(w) : w);
        return out;
    }

    private Map<String, Integer> learned() {
        Map<String, Integer> map = new HashMap<>();
        for (Map.Entry<String, ?> e : words.getAll().entrySet()) map.put(e.getKey(), (Integer) e.getValue());
        return map;
    }

    /* Words that have followed the previous one, topped up with common ones. */
    private List<String> nextWords() {
        String previous = previousWord(0) + " ";
        Map<String, Integer> after = new HashMap<>();
        for (Map.Entry<String, ?> e : pairs.getAll().entrySet())
            if (previous.length() > 1 && e.getKey().startsWith(previous))
                after.put(e.getKey().substring(previous.length()), (Integer) e.getValue());
        List<String> out = new ArrayList<>(after.keySet());
        out.sort((x, y) -> after.get(y) - after.get(x));
        for (String w : view.isRussian() ? new String[]{"я", "и", "в"} : new String[]{"I", "the", "and"})
            if (!out.contains(w)) out.add(w);
        return new ArrayList<>(out.subList(0, 3));
    }

    /* The word before the cursor, skipping the given number of characters and trailing spaces. */
    private String previousWord(int skip) {
        InputConnection ic = getCurrentInputConnection();
        CharSequence s = ic == null ? null : ic.getTextBeforeCursor(80, 0);
        if (s == null) return "";
        int end = Math.max(0, s.length() - skip);
        while (end > 0 && s.charAt(end - 1) == ' ') end--;
        int start = end;
        while (start > 0 && Character.isLetter(s.charAt(start - 1))) start--;
        return s.subSequence(start, end).toString().toLowerCase();
    }

    private static String capital(String w) {
        return w.isEmpty() ? w : Character.toUpperCase(w.charAt(0)) + w.substring(1);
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

    private void learn() {
        String w = currentWord().toLowerCase();
        if (noLearn || w.isEmpty()) return;
        if (w.length() > 2) words.edit().putInt(w, words.getInt(w, 0) + 1).apply();
        String before = previousWord(w.length());
        if (!before.isEmpty()) pairs.edit().putInt(before + " " + w, pairs.getInt(before + " " + w, 0) + 1).apply();
    }

    void glide(List<float[]> path, Map<Character, float[]> keys, float unit,
               boolean isRussian, boolean upper, boolean allCaps) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null || !ready) return;
        List<String> found = (isRussian ? russian : english).swipe(path, keys, unit);
        if (found.isEmpty()) return;
        List<String> shown = new ArrayList<>();
        for (String w : found) shown.add(allCaps ? w.toUpperCase() : upper ? capital(w) : w);
        for (String w : new String[]{"и", "в", "не"})        // always three choices
            if (shown.size() < 3 && !shown.contains(w)) shown.add(w);
        CharSequence b = ic.getTextBeforeCursor(1, 0);
        String lead = b != null && b.length() == 1 && Character.isLetterOrDigit(b.charAt(0)) ? " " : "";
        alternatives = shown;
        glided = shown.get(0);
        lastSpace = 0;
        ic.commitText(lead + glided + " ", 1);
    }

    List<String> recentEmoji() {
        String saved = prefs.getString("recent", "");
        return saved.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(saved.split(" ")));
    }

    void typeEmoji(String s) {
        List<String> recent = recentEmoji();
        recent.remove(s);
        recent.add(0, s);
        prefs.edit().putString("recent", String.join(" ", recent.subList(0, Math.min(40, recent.size())))).apply();
        type(s);
    }

    void type(String s) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        if (s.length() == 1 && ".,!?:;".contains(s)) {
            CharSequence b = ic.getTextBeforeCursor(1, 0);
            if (glided != null && b != null && b.toString().equals(" ")) ic.deleteSurroundingText(1, 0);
            else learn();
        }
        glided = null;
        corrected = null;
        ic.commitText(s, 1);
    }

    void space() {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        long now = System.currentTimeMillis();
        if (glided != null) {                 // the swiped word already has its space
            glided = null;
            lastSpace = now;
            updateState();
            return;
        }
        CharSequence b = ic.getTextBeforeCursor(2, 0);
        if (now - lastSpace < 600 && b != null && b.length() == 2
                && Character.isLetterOrDigit(b.charAt(0)) && b.charAt(1) == ' ') {
            ic.deleteSurroundingText(1, 0);
            ic.commitText(". ", 1);
            lastSpace = 0;
        } else {
            autocorrect(ic);
            learn();
            ic.commitText(" ", 1);
            lastSpace = now;
        }
    }

    private void autocorrect(InputConnection ic) {
        corrected = null;
        if (secret || noLearn || !ready || !prefs.getBoolean("autocorrect", true)) return;
        String typed = currentWord();
        String low = typed.toLowerCase();
        if (typed.isEmpty() || words.contains(low) || !low.substring(1).equals(typed.substring(1))) return;
        String found = (low.matches(".*[а-яё].*") ? russian : english).correct(low);
        if (found == null) return;
        original = typed;
        corrected = Character.isUpperCase(typed.charAt(0)) ? capital(found) : found;
        ic.deleteSurroundingText(typed.length(), 0);
        ic.commitText(corrected, 1);
    }

    /* Backspace right after a correction brings back what was typed, and remembers it. */
    private boolean undoCorrection() {
        InputConnection ic = getCurrentInputConnection();
        if (corrected == null || ic == null) return false;
        CharSequence b = ic.getTextBeforeCursor(corrected.length() + 1, 0);
        boolean matches = b != null && b.toString().equals(corrected + " ");
        if (matches) {
            ic.deleteSurroundingText(corrected.length() + 1, 0);
            ic.commitText(original, 1);
            words.edit().putInt(original.toLowerCase(), 1).apply();
        }
        corrected = null;
        return matches;
    }

    void pick(String word) {
        InputConnection ic = getCurrentInputConnection();
        if (ic == null) return;
        ic.beginBatchEdit();
        ic.deleteSurroundingText(glided != null ? glided.length() + 1 : currentWord().length(), 0);
        glided = null;
        ic.commitText(word, 1);
        learn();
        ic.commitText(" ", 1);
        ic.endBatchEdit();
    }

    void delete() {
        glided = null;
        if (!undoCorrection()) sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL);
    }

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

    void picker() { ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).showInputMethodPicker(); }

    void openSettings() {
        startActivity(new Intent(this, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    }

    void feedback(View v) { feedback.key(); }

    @Override public void onDestroy() {
        feedback.release();
        super.onDestroy();
    }
}
