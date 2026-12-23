package com.example.rgbkeyboard;

import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import java.util.*;

public class KeyboardView extends View {
    static final class Key {
        final String label, alt;
        final float weight;
        final RectF r = new RectF();
        int row;
        float heat;
        Key(String label, float weight, String alt) { this.label = label; this.weight = weight; this.alt = alt; }
    }
    private static final class Ripple { float x, y; long t; }

    private static final String SHIFT = "⇧", DEL = "⌫", ENTER = "⏎", SPACE = "space", SYM = "?123",
            ABC = "АБВ", LANG = "🌐", EMOJI = "☺", CLIP = "📋", VOICE = "🎤", SETTINGS = "⚙", MORE = "»",
            CALC = "🧮", INSERT = "Вставить", EQUALS = "=";
    private String expr = "";
    private static final String[] EMOJIS = {
        "😀 😂 🤣 😊 😍 😘 😎 🤔 😏 😴 😭 😡 🥺 😅 🙃 😉 🥰 😇 🤗 🤫 😱 🤯 🥳 😷",
        "👍 👎 👌 🙏 👏 💪 🤝 ✌ 🤞 👋 ❤️ 💔 🔥 ✨ 🎉 🎁 💯 ✅ ❌ ❓ ❗ 💤 👀 🫶",
        "🐶 🐱 🐭 🐰 🦊 🐻 🐼 🐸 🍎 🍌 🍕 🍔 🍟 🍣 🍰 ☕ ⚽ 🚗 ✈️ 🏠 🌞 🌙 ⭐ ❄️"};

    private final KeyboardService service;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Key> keys = new ArrayList<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private final Map<Integer, Key> down = new HashMap<>();
    private final Random random = new Random();
    private final float[][] snow = new float[70][4], rain = new float[60][4];
    private final float density = getResources().getDisplayMetrics().density;
    private List<String> suggestions = new ArrayList<>();

    private boolean russian = true, shift, caps, secret;
    private int panel, emojiPage;                 // 0 letters, 1 sym, 2 sym2, 3 emoji, 4 clipboard, 5 calculator
    private int mode, colorMode, hue, bright, speed;
    private boolean fxSnow, fxRain, fxGlint, numberRow;
    private long lastShift, lastFrame;

    private Key longKey;
    private String[] popup;
    private int popupIndex, popupPointer = -1;
    private float spaceX;
    private boolean cursorMoved;

    public KeyboardView(KeyboardService s) {
        super(s);
        service = s;
        for (float[][] set : new float[][][]{snow, rain})
            for (float[] q : set) for (int i = 0; i < 4; i++) q[i] = random.nextFloat();
    }

    void start(SharedPreferences pr, boolean numeric, boolean isSecret) {
        secret = isSecret;
        mode = pr.getInt("mode", 1);
        colorMode = pr.getInt("colorMode", 1);
        hue = pr.getInt("hue", 190);
        bright = pr.getInt("bright", 90);
        speed = pr.getInt("speed", 50);
        fxSnow = pr.getBoolean("snow", false);
        fxRain = pr.getBoolean("rain", false);
        fxGlint = pr.getBoolean("glint", true);
        numberRow = pr.getBoolean("numbers", true);
        panel = numeric ? 1 : 0;
        ripples.clear();
        requestLayout();
        build();
    }

    void autoShift(boolean on) { if (!caps && down.isEmpty() && shift != on) { shift = on; invalidate(); } }
    void setSuggestions(List<String> s) { suggestions = s; invalidate(); }

    private float dp(float v) { return v * density; }
    private float barHeight() { return dp(48); }

    @Override protected void onMeasure(int w, int h) {
        setMeasuredDimension(MeasureSpec.getSize(w), (int) (barHeight() + dp(numberRow ? 266 : 224)));
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) { build(); }

    private List<Key> row(String chars, String alts) {
        List<Key> r = new ArrayList<>();
        String[] a = alts.split(" ");
        int i = 0;
        for (String c : chars.split(" ")) {
            r.add(new Key(c, 1, i < a.length && !a[i].isEmpty() && !a[i].equals("-") ? a[i] : null));
            i++;
        }
        return r;
    }

    private void build() {
        keys.clear();
        down.clear();
        popup = null;
        removeCallbacks(longPress);
        removeCallbacks(repeat);
        List<List<Key>> rows = new ArrayList<>();
        if (panel == 0) {
            if (numberRow) rows.add(row("1 2 3 4 5 6 7 8 9 0", "! @ # $ % ^ & * ( )"));
            if (russian) {
                rows.add(row("й ц у к е н г ш щ з х", "- - - - ё - - - - - -"));
                rows.add(row("ф ы в а п р о л д ж э", ""));
                rows.add(row("я ч с м и т ь б ю", "- - - - - - ъ"));
            } else {
                rows.add(row("q w e r t y u i o p", "- - èéê - - - ùúû ìíî òóô"));
                rows.add(row("a s d f g h j k l", "àáâ ß"));
                rows.add(row("z x c v b n m", "- - ç - - ñ"));
            }
            List<Key> last = rows.get(rows.size() - 1);
            last.add(0, new Key(SHIFT, 1.4f, null));
            last.add(new Key(DEL, 1.4f, null));
        } else if (panel == 1 || panel == 2) {
            if (panel == 1) {
                rows.add(row("1 2 3 4 5 6 7 8 9 0", ""));
                rows.add(row("@ # ₽ _ & - + ( ) /", "- № $€£ - - —– ± [{< ]}>"));
                rows.add(row("* \" ' : ; ! ?", "- «» - - - ¡ ¿"));
            } else {
                rows.add(row("~ ` | • √ π ÷ × ¶ ∆", ""));
                rows.add(row("£ € $ ¢ ^ ° = { } \\", ""));
                rows.add(row("% © ® ™ ✓ [ ]", ""));
            }
            if (numberRow) rows.add(0, row("< > « » № § … — ≠ ≈", ""));
            List<Key> last = rows.get(rows.size() - 1);
            last.add(0, new Key(MORE, 1.4f, null));
            last.add(new Key(DEL, 1.4f, null));
        } else if (panel == 3) {
            String[] e = EMOJIS[emojiPage].split(" ");
            for (int i = 0; i < e.length; i += 8) {
                List<Key> r = new ArrayList<>();
                for (int j = i; j < i + 8; j++) r.add(new Key(e[j], 1, null));
                rows.add(r);
            }
        } else if (panel == 5) {
            rows.add(row("C ( ) ÷", ""));
            rows.add(row("7 8 9 ×", ""));
            rows.add(row("4 5 6 −", ""));
            rows.add(row("1 2 3 +", ""));
            List<Key> r = row("% 0 .", "");
            r.add(new Key(DEL, 1, null));
            rows.add(r);
        } else {
            for (String c : service.clips) {
                List<Key> r = new ArrayList<>();
                r.add(new Key(c, 1, null));
                rows.add(r);
            }
            if (rows.isEmpty()) rows.add(new ArrayList<>(Collections.singletonList(new Key("Буфер пуст", 1, null))));
        }
        List<Key> bottom = new ArrayList<>();
        bottom.add(new Key(panel == 0 ? SYM : ABC, 1.5f, null));
        if (panel == 5) {
            bottom.add(new Key(INSERT, 3, null));
            bottom.add(new Key(EQUALS, 3, null));
        } else if (panel == 3) {
            bottom.add(new Key(MORE, 1.5f, null));
            bottom.add(new Key(SPACE, 4, null));
            bottom.add(new Key(DEL, 1.5f, null));
        } else {
            bottom.add(new Key(",", 1, null));
            bottom.add(new Key(LANG, 1.1f, null));
            bottom.add(new Key(SPACE, 4, null));
            bottom.add(new Key(".", 1, "?!,:;-@"));
        }
        if (panel != 5) bottom.add(new Key(ENTER, 1.5f, null));
        rows.add(bottom);

        float w = getWidth(), top = barHeight(), h = (getHeight() - top) / rows.size();
        for (int i = 0; i < rows.size(); i++) {
            float total = 0, x = 0;
            for (Key k : rows.get(i)) total += k.weight;
            float unit = w / Math.max(total, i == rows.size() - 1 || panel >= 4 ? total : 10);
            x = (w - unit * total) / 2;
            for (Key k : rows.get(i)) {
                k.row = i;
                k.r.set(x + dp(2), top + i * h + dp(3), x + k.weight * unit - dp(2), top + (i + 1) * h - dp(3));
                x += k.weight * unit;
                keys.add(k);
            }
        }
        invalidate();
    }

    /* ---------- drawing ---------- */

    private int light(float x, float y, long now) {
        float t = now * (speed + 5) / 1000f;
        float h = colorMode == 0 ? hue : (x / getWidth() * 300 + y / getHeight() * 60 + t * 2) % 360;
        return Color.HSVToColor(new float[]{h, 0.9f, 1});
    }

    private int alpha(int color, float a) {
        return (color & 0xFFFFFF) | ((int) (255 * Math.max(0, Math.min(1, a))) << 24);
    }

    /* 0 static, 1 wave, 2 breathing, 3 key, 4 row, 5 ripple, 6 off */
    private float level(Key k, long now) {
        float t = now * (speed + 10) / 1000f;
        switch (mode) {
            case 0: return 1;
            case 1: return 0.6f + 0.4f * (float) Math.sin(k.r.centerX() / dp(55) - t / 9);
            case 2: return 0.55f + 0.45f * (float) Math.sin(t / 18);
            case 3: case 4: return 0.08f + 0.92f * k.heat;
            case 5: {
                float v = 0.08f;
                for (Ripple r : ripples) {
                    float radius = (now - r.t) * dp(0.25f + speed / 200f);
                    float d = Math.abs((float) Math.hypot(k.r.centerX() - r.x, k.r.centerY() - r.y) - radius);
                    v += Math.max(0, 1 - d / dp(45)) * Math.max(0, 1 - (now - r.t) / 1200f);
                }
                return Math.min(1, v);
            }
            default: return 0;
        }
    }

    @Override protected void onDraw(Canvas c) {
        long now = SystemClock.uptimeMillis();
        float dt = Math.min(50, lastFrame == 0 ? 16 : now - lastFrame) / 1000f;
        lastFrame = now;
        float w = getWidth(), h = getHeight();
        ripples.removeIf(r -> now - r.t > 1200);
        c.drawColor(0xFF0E0F14);
        p.setTextAlign(Paint.Align.CENTER);
        float power = bright / 100f;

        for (Key k : keys) {
            if (down.containsValue(k)) k.heat = 1;
            else k.heat = Math.max(0, k.heat - dt * (0.5f + speed / 50f));
            int col = light(k.r.centerX(), k.r.centerY(), now);
            float v = level(k, now) * power;
            p.setStyle(Paint.Style.STROKE);
            for (int i = 3; i >= 1; i--) {            // soft halo
                p.setStrokeWidth(dp(i * 2));
                p.setColor(alpha(col, v * 0.22f));
                c.drawRoundRect(k.r, dp(8), dp(8), p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(down.containsValue(k) ? 0xFF3A3D4C : 0xFF1C1E27);
            c.drawRoundRect(k.r, dp(8), dp(8), p);
            p.setColor(alpha(col, v * 0.18f));
            c.drawRoundRect(k.r, dp(8), dp(8), p);

            String s = k.label.equals(SPACE) ? (russian ? "Русский" : "English") : k.label;
            if (shift && panel == 0 && s.length() == 1) s = s.toUpperCase();
            if (k.label.equals(SHIFT) && caps) s = "⇪";
            p.setColor(k.label.equals(SHIFT) && shift ? col : 0xFFF2F4FF);
            p.setTextSize(dp(k.label.equals(SPACE) || s.length() > 4 ? 14 : 21));
            if (panel == 4) {
                s = s.replace('\n', ' ');
                if (s.length() > 40) s = s.substring(0, 40) + "…";
            }
            c.drawText(s, k.r.centerX(), k.r.centerY() - (p.ascent() + p.descent()) / 2, p);
            if (k.alt != null && panel == 0) {
                p.setColor(0x88FFFFFF);
                p.setTextSize(dp(10));
                c.drawText(k.alt.substring(0, 1), k.r.right - dp(7), k.r.top + dp(11), p);
            }
        }

        String[] bar = suggestions.isEmpty() ? new String[]{EMOJI, CLIP, CALC, VOICE, SETTINGS}
                : suggestions.toArray(new String[0]);
        p.setColor(0xFFF2F4FF);
        p.setTextSize(dp(18));
        if (panel == 5) {
            String result = Calc.eval(expr);
            bar = new String[]{(expr.isEmpty() ? "0" : expr) + (result == null ? "" : "  = " + result)};
        }
        for (int i = 0; i < bar.length; i++)
            c.drawText(bar[i], w * (i + 0.5f) / bar.length, barHeight() / 2 + dp(6), p);
        p.setColor(alpha(light(w / 2, 0, now), power));
        c.drawRect(0, barHeight() - dp(2), w, barHeight(), p);

        if (fxSnow) {
            for (float[] f : snow) {
                f[1] = (f[1] + dt * (0.08f + f[2] * 0.14f)) % 1;
                p.setColor(alpha(0xFFFFFF, 0.25f + f[3] * 0.45f));
                float x = f[0] * w + (float) Math.sin(now / 900.0 + f[3] * 20) * dp(9);
                c.drawCircle(x, f[1] * h, dp(1 + f[2] * 2), p);
            }
        }
        if (fxRain) {
            p.setStrokeWidth(dp(1.3f));
            for (float[] f : rain) {
                f[1] = (f[1] + dt * (0.9f + f[2])) % 1;
                p.setColor(alpha(0x9FD4FF, 0.2f + f[3] * 0.35f));
                float x = f[0] * w, y = f[1] * h;
                c.drawLine(x, y, x - dp(3), y + dp(14), p);
            }
        }
        if (fxGlint) {
            float x = (now % 3500) / 3500f * (w * 2) - w * 0.5f;
            p.setShader(new LinearGradient(x, 0, x + dp(90), dp(40),
                    new int[]{0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
            c.drawRect(0, 0, w, h, p);
            p.setShader(null);
        }

        if (popup != null) {
            RectF r = popupRect();
            p.setColor(0xFF2D3040);
            c.drawRoundRect(r, dp(10), dp(10), p);
            float cell = r.width() / popup.length;
            p.setTextSize(dp(22));
            for (int i = 0; i < popup.length; i++) {
                if (i == popupIndex) {
                    p.setColor(alpha(light(r.left, r.top, now), 0.8f));
                    c.drawRoundRect(r.left + i * cell, r.top, r.left + (i + 1) * cell, r.bottom, dp(10), dp(10), p);
                }
                p.setColor(0xFFFFFFFF);
                c.drawText(popup[i], r.left + (i + 0.5f) * cell, r.centerY() + dp(8), p);
            }
        }
        if (isShown()) postInvalidateOnAnimation();   // stops when the keyboard is hidden
    }

    @Override protected void onVisibilityChanged(View v, int visibility) {
        super.onVisibilityChanged(v, visibility);
        if (visibility == VISIBLE) { lastFrame = 0; invalidate(); }
    }

    @Override public void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == VISIBLE) { lastFrame = 0; invalidate(); }
    }

    private RectF popupRect() {
        float cell = dp(40), width = cell * popup.length;
        float left = Math.max(0, Math.min(getWidth() - width, longKey.r.centerX() - width / 2));
        float top = Math.max(0, longKey.r.top - dp(52));
        return new RectF(left, top, left + width, top + dp(48));
    }

    /* ---------- touch ---------- */

    private final Runnable longPress = new Runnable() {
        @Override public void run() {
            if (longKey == null) return;
            if (longKey.label.equals(LANG)) { down.clear(); service.picker(); return; }
            if (longKey.alt == null) return;
            popup = longKey.alt.split("");
            popupIndex = 0;
            invalidate();
        }
    };

    private final Runnable repeat = new Runnable() {
        @Override public void run() {
            erase();
            postDelayed(this, 55);
        }
    };

    @Override public boolean onTouchEvent(MotionEvent e) {
        int i = e.getActionIndex(), id = e.getPointerId(i);
        float x = e.getX(i), y = e.getY(i);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (y < barHeight()) { tapBar(x); return true; }
                Key k = find(x, y);
                if (k == null) return true;
                removeCallbacks(longPress);
                popup = null;
                for (Map.Entry<Integer, Key> held : new ArrayList<>(down.entrySet())) {
                    String label = held.getValue().label;
                    if (Arrays.asList(SHIFT, DEL, SYM, ABC, LANG, MORE).contains(label)) continue;
                    down.remove(held.getKey());
                    release(held.getValue());
                }
                down.put(id, k);
                service.feedback(this);
                if (!secret) press(k);
                if (k.label.equals(DEL)) { erase(); postDelayed(repeat, 380); }
                if (k.label.equals(SPACE)) { spaceX = x; cursorMoved = false; }
                if (k.alt != null || k.label.equals(LANG)) {
                    longKey = k;
                    popupPointer = id;
                    postDelayed(longPress, 350);
                }
                break;
            }
            case MotionEvent.ACTION_MOVE:
                for (int j = 0; j < e.getPointerCount(); j++) {
                    int pid = e.getPointerId(j);
                    Key k = down.get(pid);
                    if (k == null) continue;
                    if (popup != null && pid == popupPointer) {
                        RectF r = popupRect();
                        popupIndex = Math.max(0, Math.min(popup.length - 1,
                                (int) ((e.getX(j) - r.left) / dp(40))));
                    } else if (k.label.equals(SPACE)) {
                        while (Math.abs(e.getX(j) - spaceX) > dp(14)) {
                            int dir = e.getX(j) > spaceX ? 1 : -1;
                            service.moveCursor(dir);
                            spaceX += dir * dp(14);
                            cursorMoved = true;
                        }
                    }
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_POINTER_UP: {
                Key k = down.remove(id);
                if (k == null) return true;
                if (k.label.equals(DEL)) removeCallbacks(repeat);
                if (id == popupPointer) {
                    removeCallbacks(longPress);
                    popupPointer = -1;
                    if (popup != null) {
                        String s = popup[popupIndex];
                        popup = null;
                        commit(s);
                        return true;
                    }
                }
                release(k);
                break;
            }
            case MotionEvent.ACTION_CANCEL:
                down.clear();
                popup = null;
                removeCallbacks(longPress);
                removeCallbacks(repeat);
                break;
        }
        invalidate();
        return true;
    }

    private Key find(float x, float y) {
        Key best = null;
        float bd = dp(20);
        for (Key k : keys) {
            float dx = Math.max(0, Math.max(k.r.left - x, x - k.r.right));
            float dy = Math.max(0, Math.max(k.r.top - y, y - k.r.bottom));
            if (dx + dy < bd) { bd = dx + dy; best = k; }
        }
        return best;
    }

    private void press(Key k) {
        k.heat = 1;
        if (mode == 4) for (Key o : keys) if (o.row == k.row) o.heat = 1;
        if (mode == 5) {
            Ripple r = new Ripple();
            r.x = k.r.centerX();
            r.y = k.r.centerY();
            r.t = SystemClock.uptimeMillis();
            ripples.add(r);
        }
    }

    private void commit(String s) {
        boolean upper = shift && panel == 0;
        if (upper && !caps) shift = false;
        service.type(upper ? s.toUpperCase() : s);
        invalidate();
    }

    private void erase() {
        if (panel != 5) service.delete();
        else if (!expr.isEmpty()) expr = expr.substring(0, expr.length() - 1);
        invalidate();
    }

    private void calculate(String label) {
        if (label.equals("C")) expr = "";
        else if (label.equals(EQUALS) || label.equals(INSERT)) {
            String result = Calc.eval(expr);
            if (result == null) return;
            if (label.equals(INSERT)) service.type(result);
            else expr = result.replace('-', '−');
        } else if (expr.length() < 40) expr += label;
        invalidate();
    }

    private void release(Key k) {
        switch (k.label) {
            case DEL: return;
            case SHIFT: {
                long now = SystemClock.uptimeMillis();
                if (caps) { caps = false; shift = false; }
                else if (now - lastShift < 350) { caps = true; shift = true; }
                else shift = !shift;
                lastShift = now;
                return;
            }
            case SPACE: if (!cursorMoved) service.space(); return;
            case ENTER: service.enter(); return;
            case LANG: russian = !russian; build(); return;
            case SYM: panel = 1; build(); return;
            case ABC: panel = 0; build(); return;
            case MORE:
                if (panel == 3) emojiPage = (emojiPage + 1) % EMOJIS.length;
                else panel = panel == 1 ? 2 : 1;
                build();
                return;
            default:
                if (panel == 5) calculate(k.label);
                else if (panel == 4) { if (!service.clips.isEmpty()) service.type(k.label); }
                else if (panel == 3) service.type(k.label);
                else commit(k.label);
        }
    }

    private void tapBar(float x) {
        service.feedback(this);
        if (panel == 5) return;
        if (!suggestions.isEmpty()) {
            int n = suggestions.size();
            service.pick(suggestions.get(Math.min(n - 1, (int) (x / getWidth() * n))));
            return;
        }
        switch (Math.min(4, (int) (x / getWidth() * 5))) {
            case 0: panel = 3; build(); break;
            case 1: panel = 4; build(); break;
            case 2: panel = 5; build(); break;
            case 3: service.voice(); break;
            default: service.openSettings();
        }
    }
}
