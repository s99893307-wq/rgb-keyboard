package com.example.rgbkeyboard;

import android.content.SharedPreferences;
import android.graphics.*;
import android.os.SystemClock;
import android.view.*;
import android.widget.OverScroller;
import java.util.*;

public class KeyboardView extends View {
    static final class Key {
        final String label, alt;
        final float weight;
        final RectF r = new RectF();
        int row;
        float heat, press;
        int pick;                              // popup choice selected at first
        Key(String label, float weight, String alt) { this.label = label; this.weight = weight; this.alt = alt; }
    }
    private static final class Ripple { float x, y; long t; }

    private static final String SHIFT = "⇧", DEL = "⌫", ENTER = "⏎", SPACE = "space", SYM = "?123",
            ABC = "АБВ", LANG = "🌐", EMOJI = "☺", CLIP = "📋", MORE = "»",
            CALC = "🧮", INSERT = "Вставить", EQUALS = "=",
            PREV = "«";
    private String expr = "";
    private final OverScroller scroller;
    private VelocityTracker velocity;
    private float scroll, listDownX, listDownY, listStartScroll;
    private int listPointer = -1;
    private boolean scrolling, confirmClear;
    private static final String[] EMOJIS = {
        "😀 😂 🤣 😊 😍 😘 😎 🤔 😏 😴 😭 😡 🥺 😅 🙃 😉 🥰 😇 🤗 🤫 😱 🤯 🥳 😷",
        "👍 👎 👌 🙏 👏 💪 🤝 ✌ 🤞 👋 ❤️ 💔 🔥 ✨ 🎉 🎁 💯 ✅ ❌ ❓ ❗ 💤 👀 🫶",
        "🐶 🐱 🐭 🐰 🦊 🐻 🐼 🐸 🍎 🍌 🍕 🍔 🍟 🍣 🍰 ☕ ⚽ 🚗 ✈️ 🏠 🌞 🌙 ⭐ ❄️"};

    private final KeyboardService service;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final List<Key> keys = new ArrayList<>();
    private final List<Ripple> ripples = new ArrayList<>();
    private final Map<Integer, Key> down = new HashMap<>();
    private final Effects effects;
    private final Glow glow;
    private final Random random = new Random();
    private static final int SWEEP = 7;
    private boolean searching;                    // letters type into the emoji search field
    private String query = "";
    private List<String> results = new ArrayList<>();
    private int clipTab = 1;                      // 0 pinned, 1 the rest
    private float sweep;
    private Shader letters;
    private boolean underglow = true;
    private final float density = getResources().getDisplayMetrics().density;
    private List<String> suggestions = new ArrayList<>();

    private boolean russian = true, shift, caps, secret;
    private int panel, emojiPage;
    private List<String> recent = new ArrayList<>();   // panels: 0 letters, 1 sym, 2 sym2, 3 emoji, 4 clipboard, 5 calculator
    private int mode, colorMode, hue, bright, speed;
    private boolean numberRow;
    private long lastShift, lastFrame;

    private Key longKey;
    private String[] popup;
    private int popupIndex, popupPointer = -1, popupColumns;
    private float spaceX, downX, downY;
    private boolean cursorMoved, gliding, anim = true, glide = true;
    private final List<float[]> path = new ArrayList<>();
    private final List<float[]> trail = new ArrayList<>();     // x, y, time
    private int glidePointer = -1;
    private Key glideKey;
    private long panelAt, suggestAt, popupAt;
    private String enterLabel = ENTER;
    private boolean flat = true;                  // letters without frames, over a photo
    private Bitmap photo;
    private long photoTime = -1;
    private int dim;
    private final Path shape = new Path();
    private final Sticker sticker = new Sticker();

    public KeyboardView(KeyboardService s) {
        super(s);
        service = s;
        scroller = new OverScroller(s);
        effects = new Effects(density);
        glow = new Glow(density);
    }

    void start(SharedPreferences pr, boolean numeric, boolean isSecret, String enter) {
        secret = isSecret;
        enterLabel = enter;
        anim = pr.getBoolean("anim", true);
        flat = pr.getBoolean("flat", true);
        dim = pr.getInt("dim", 55);
        sticker.load(getContext(), pr);
        java.io.File picture = Background.file(getContext());
        long stamp = picture.exists() ? picture.lastModified() : 0;
        if (stamp != photoTime) {
            photoTime = stamp;
            photo = stamp == 0 ? null : BitmapFactory.decodeFile(picture.getPath());
        }
        glide = pr.getBoolean("glide", true);
        mode = pr.getInt("mode", 1);
        searching = false;
        if (mode > SWEEP) mode = 1;                          // a mode that no longer exists
        colorMode = pr.getInt("colorMode", 1);
        hue = pr.getInt("hue", 190);
        bright = pr.getInt("bright", 100);
        speed = pr.getInt("speed", 50);
        numberRow = pr.getBoolean("numbers", true);
        effects.load(pr);
        underglow = pr.getBoolean("underglow", true);
        panel = numeric ? 1 : 0;
        ripples.clear();
        requestLayout();
        build();
    }

    void autoShift(boolean on) { if (!searching && !caps && down.isEmpty() && shift != on) { shift = on; invalidate(); } }
    boolean isRussian() { return russian; }

    void setSuggestions(List<String> s) {
        if (!s.equals(suggestions)) suggestAt = SystemClock.uptimeMillis();
        suggestions = s;
        invalidate();
    }

    /** 0..1 progress of an animation that began at the given time. */
    private float ease(long since, int millis) {
        if (!anim) return 1;
        float t = Math.min(1, (SystemClock.uptimeMillis() - since) / (float) millis);
        return 1 - (1 - t) * (1 - t) * (1 - t);
    }

    private float dp(float v) { return v * density; }
    private float barHeight() { return dp(94); }
    private float toolHeight() { return dp(50); }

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
        gliding = false;
        path.clear();
        panelAt = SystemClock.uptimeMillis();
        scroller.forceFinished(true);
        scroll = 0;
        listPointer = -1;
        confirmClear = false;
        popup = null;
        removeCallbacks(longPress);
        removeCallbacks(repeat);
        removeCallbacks(emojiHold);
        List<List<Key>> rows = new ArrayList<>();
        if (panel == 0) {
            if (numberRow) rows.add(row("1 2 3 4 5 6 7 8 9 0", "!¹½ @²⅓ #³¾ $⁴¼ %‰⁵ ^⁶ &⁷ *⁸• (⁹<[{ )⁰>]}"));
            if (russian) {
                rows.add(row("й ц у к е н г ш щ з х", "%‰ ^° ~≈ |¦ ё€ =≠± <≤« >≥» [{ ]} \\/"));
                rows.add(row("ф ы в а п р о л д ж э", "@ #№ ₽$€£¥ _ &§ -—– +± (< )> /÷ *×•"));
                rows.add(row("я ч с м и т ь б ю", "\"„“” '‘’` :© ;™ !¡ ?¿ ъ… ,«< .»>"));
            } else {
                rows.add(row("q w e r t y u i o p", "%‰ ^° ~èéêë€ |® =™ <¥ >ùúûü {ìíîï }òóôö \\[]"));
                rows.add(row("a s d f g h j k l", "@àáâä #ß$§ &₽ *×• -—–_ +± (<« )>» /÷"));
                rows.add(row("z x c v b n m", "_ \"„“” 'ç© :✓ ;• !¡ñ ?¿…"));
            }
            if (!numberRow) {                      // digits move to the top letter row
                List<Key> first = rows.get(0);
                for (int n = 0; n < 10; n++) {
                    Key k = first.get(n);
                    String digit = String.valueOf((n + 1) % 10);
                    first.set(n, new Key(k.label, 1, k.label.equals("е") ? k.alt + digit : digit + k.alt));
                }
            }
            List<Key> last = rows.get(rows.size() - 1);
            last.add(0, new Key(SHIFT, 1.4f, null));
            last.add(new Key(DEL, 1.4f, null));
        } else if (panel == 1 || panel == 2) {
            if (panel == 1) {
                rows.add(row("1 2 3 4 5 6 7 8 9 0", ""));
                rows.add(row("@ # ₽ _ & - + ( ) /", ""));
                rows.add(row("* \" ' : ; ! ?", ""));
            } else {
                rows.add(row("~ ` | • √ π ÷ × § Δ", ""));
                rows.add(row("£ € $ ¢ ^ ° = { } \\", ""));
                rows.add(row("% © ® ™ ✓ [ ]", ""));
            }
            List<Key> last = rows.get(rows.size() - 1);
            last.add(0, new Key(MORE, 1.4f, null));
            last.add(new Key(DEL, 1.4f, null));
        } else if (panel == 5) {
            rows.add(row("C ( ) ÷", ""));
            rows.add(row("7 8 9 ×", ""));
            rows.add(row("4 5 6 −", ""));
            rows.add(row("1 2 3 +", ""));
            List<Key> r = row("% 0 .", "");
            r.add(new Key(DEL, 1, null));
            rows.add(r);
        }
        List<Key> bottom = new ArrayList<>();
        bottom.add(new Key(panel == 0 ? SYM : ABC, 1.5f, null));
        if (panel == 5) {
            bottom.add(new Key(INSERT, 3, null));
            bottom.add(new Key(EQUALS, 3, null));
        } else if (panel == 3) {
            bottom.add(new Key(PREV, 1.3f, null));
            bottom.add(new Key(SPACE, 3, null));
            bottom.add(new Key(MORE, 1.3f, null));
            bottom.add(new Key(DEL, 1.3f, null));
        } else if (panel == 4) {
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

        for (List<Key> row : rows)
            for (int n = 0; n < row.size(); n++) {
                Key k = row.get(n);
                Symbols.Set set = panel <= 2 ? Symbols.HOLD.get(k.label) : null;
                if (set == null) continue;
                Key with = new Key(k.label, k.weight, set.chars);
                with.pick = set.pick;
                row.set(n, with);
            }

        float w = getWidth(), top = panel == 3 || panel == 4 ? getHeight() - dp(54) : barHeight(),
                h = (getHeight() - top) / rows.size();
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
        float t = (now % 3600000) * (speed + 5) / 1000f;
        return Palette.color(colorMode, hue, x / getWidth() * 0.8f + y / getHeight() * 0.2f + t / 250);
    }

    private int alpha(int color, float a) {
        return (color & 0xFFFFFF) | ((int) (255 * Math.max(0, Math.min(1, a))) << 24);
    }

    /* 0 static, 1 wave, 2 breathing, 3 key, 4 row, 5 ripple, 6 off, 7 running light */
    private float level(Key k, long now) {
        float t = now * (speed + 10) / 1000f;
        switch (mode) {
            case 0: return 1;
            case 1: return 0.72f + 0.28f * (float) Math.sin(k.r.centerX() / dp(55) - t / 9);
            case 2: return 0.62f + 0.38f * (float) Math.sin(t / 18);
            case 3: case 4: return 0.22f + 0.78f * k.heat;
            case SWEEP: return 0.1f + 0.9f * Glow.strength(k.r.centerX(), k.r.centerY(), sweep, getWidth());
            case 5: {
                float v = 0.22f;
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
        if (photo != null) {                       // fill the keyboard, cropping the rest
            float zoom = Math.max(w / photo.getWidth(), h / photo.getHeight());
            float left = (w - photo.getWidth() * zoom) / 2, top = (h - photo.getHeight() * zoom) / 2;
            p.setColor(0xFFFFFFFF);
            p.setFilterBitmap(true);
            c.drawBitmap(photo, null, new RectF(left, top, w - left, h - top), p);
            c.drawColor(alpha(0x000000, dim / 100f));
        }
        p.setTextAlign(Paint.Align.CENTER);
        float power = bright / 100f;

        if (!sticker.above) sticker.draw(c, w, h);
        float in = ease(panelAt, 220);
        Shader ink = null;                                            // colours the letters in running light
        if (mode == SWEEP) {
            sweep = Glow.center(w, h, now, speed);
            int first = light(w * 0.15f, 0, now), middle = light(w * 0.5f, 0, now), last = light(w * 0.85f, 0, now);
            if (underglow) glow.band(c, w, barHeight(), h, sweep, first, middle, last);
            ink = Glow.wave(sweep, w, 0xFFFFFFFF, first, middle, last);
        }
        letters = ink;
        for (Key k : keys) {
            boolean held = down.containsValue(k) && !gliding || gliding && k == glideKey;
            if (held) k.heat = 1;
            else k.heat = Math.max(0, k.heat - dt * (0.5f + speed / 50f));
            float target = held ? 1 : 0;
            k.press = anim ? k.press + (target - k.press) * Math.min(1, dt * (held ? 30 : 12)) : target;
            int col = light(k.r.centerX(), k.r.centerY(), now);
            float v = level(k, now) * power * in;
            c.save();
            c.translate(0, (1 - in) * dp(14));
            float scale = 1 - 0.09f * k.press;
            c.scale(scale, scale, k.r.centerX(), k.r.centerY());
            if (underglow && mode != SWEEP) glow.under(c, k.r, col, v);
            if (flat) {
                drawFlatKey(c, k, col, v, in);
                c.restore();
                continue;
            }
            p.setStyle(Paint.Style.STROKE);
            for (int i = 3; i >= 1; i--) {            // soft halo
                p.setStrokeWidth(dp(i * 2));
                p.setColor(alpha(col, v * 0.3f));
                c.drawRoundRect(k.r, dp(9), dp(9), p);
            }
            p.setStyle(Paint.Style.FILL);
            p.setColor(alpha(0x1C1E27, (underglow ? 0.82f : 1) * in));   // light shows through
            c.drawRoundRect(k.r, dp(9), dp(9), p);
            p.setColor(alpha(col, v * 0.28f + 0.4f * k.press));
            c.drawRoundRect(k.r, dp(9), dp(9), p);

            String s = k.label.equals(SPACE) ? (russian ? "‹ Русский ›" : "‹ English ›") : k.label;
            if (k.label.equals(ENTER)) s = enterLabel;
            if (shift && panel == 0 && s.length() == 1) s = s.toUpperCase();
            if (k.label.equals(SHIFT) && caps) s = "⇪";
            p.setColor(alpha(k.label.equals(SHIFT) && shift ? col : 0xF2F4FF, in));
            p.setTextSize(dp(k.label.equals(SPACE) || s.length() > 2 ? 14 : 22));
            c.drawText(s, k.r.centerX(), k.r.centerY() - (p.ascent() + p.descent()) / 2, p);
            if (k.alt != null && panel == 0) {
                p.setColor(alpha(0xFFFFFF, 0.5f * in));
                p.setTextSize(dp(10));
                c.drawText(k.alt.substring(0, 1), k.r.right - dp(7), k.r.top + dp(11), p);
            }
            c.restore();
        }

        if (panel == 3) drawEmoji(c, w);
        if (panel == 4) drawClips(c, w, now);
        drawToolbar(c, w, now);
        drawSuggestions(c, w, now);
        p.setColor(alpha(light(w / 2, 0, now), power));
        c.drawRect(0, barHeight() - dp(2), w, barHeight(), p);

        for (float[] t : trail) t[2] += dt * 1000;
        trail.removeIf(t -> t[2] > 280);
        p.setStrokeCap(Paint.Cap.ROUND);
        for (int i = 1; i < trail.size(); i++) {
            float[] a = trail.get(i - 1), b = trail.get(i);
            float life = Math.max(0, 1 - b[2] / 280f);
            p.setStrokeWidth(dp(3 + 8 * life));
            p.setColor(alpha(light(b[0], b[1], now), life * 0.85f));
            c.drawLine(a[0], a[1], b[0], b[1], p);
        }
        p.setStrokeCap(Paint.Cap.BUTT);

        if (sticker.above && panel != 3 && panel != 4) sticker.draw(c, w, h);
        effects.draw(c, w, h, dt, now);

        if (popup != null) {
            RectF r = popupRect();
            float grow = 0.6f + 0.4f * ease(popupAt, 140);
            c.save();
            c.scale(grow, grow, r.centerX(), r.bottom);
            p.setColor(0xFF3A4649);
            c.drawRoundRect(r, dp(24), dp(24), p);
            float cell = r.width() / popupColumns;
            p.setTextSize(dp(22));
            for (int i = 0; i < popup.length; i++) {
                float x = r.left + (i % popupColumns + 0.5f) * cell;
                float y = r.bottom - dp(24) - (i / popupColumns) * dp(48);
                if (i == popupIndex) {
                    p.setColor(0xFF5E97F6);
                    c.drawCircle(x, y, dp(19), p);
                }
                p.setColor(0xFFFFFFFF);
                c.drawText(popup[i], x, y + dp(8), p);
            }
            c.restore();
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

    /* Frameless style: large letters, pills for ?123 and space, a blue oval for enter. */
    private void drawFlatKey(Canvas c, Key k, int col, float v, float in) {
        float x = k.r.centerX(), y = k.r.centerY(), tall = Math.min(k.r.height(), dp(44)) / 2;
        p.setStyle(Paint.Style.FILL);
        boolean pill = k.label.equals(SPACE) || k.label.equals(SYM) || k.label.equals(ABC)
                || k.label.equals(INSERT) || k.label.equals(EQUALS);
        if (pill || k.label.equals(ENTER)) {
            p.setColor(k.label.equals(ENTER) ? alpha(0x5E97F6, in) : alpha(0xFFFFFF, (0.3f + 0.25f * k.press) * in));
            c.drawRoundRect(k.r.left + dp(2), y - tall, k.r.right - dp(2), y + tall, tall, tall, p);
        } else if (k.press > 0.02f) {
            p.setColor(alpha(col, 0.55f * k.press));
            c.drawCircle(x, y, dp(24), p);
        }
        // the lighting colours the symbols themselves
        float tint = k.label.equals(ENTER) || pill ? 0 : Math.min(1, v * 1.15f);
        int ink = Color.rgb((int) (255 + (Color.red(col) - 255) * tint),
                (int) (255 + (Color.green(col) - 255) * tint), (int) (255 + (Color.blue(col) - 255) * tint));
        ink = alpha(ink, in);
        p.setColor(ink);
        if (letters != null && !pill && !k.label.equals(ENTER)) {
            p.setColor(alpha(0xFFFFFF, in));
            p.setShader(letters);
        }
        p.setStrokeWidth(dp(2));
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        if (k.label.equals(SHIFT)) {
            shape.reset();
            shape.moveTo(x, y - dp(12));
            shape.lineTo(x + dp(12), y);
            shape.lineTo(x + dp(6), y);
            shape.lineTo(x + dp(6), y + dp(10));
            shape.lineTo(x - dp(6), y + dp(10));
            shape.lineTo(x - dp(6), y);
            shape.lineTo(x - dp(12), y);
            shape.close();
            p.setStyle(shift ? Paint.Style.FILL_AND_STROKE : Paint.Style.STROKE);
            c.drawPath(shape, p);
            if (caps) c.drawLine(x - dp(7), y + dp(15), x + dp(7), y + dp(15), p);
        } else if (k.label.equals(DEL)) {
            p.setStyle(Paint.Style.STROKE);
            shape.reset();
            shape.moveTo(x - dp(15), y);
            shape.lineTo(x - dp(6), y - dp(10));
            shape.lineTo(x + dp(13), y - dp(10));
            shape.lineTo(x + dp(13), y + dp(10));
            shape.lineTo(x - dp(6), y + dp(10));
            shape.close();
            c.drawPath(shape, p);
            c.drawLine(x - dp(1), y - dp(4), x + dp(7), y + dp(4), p);
            c.drawLine(x + dp(7), y - dp(4), x - dp(1), y + dp(4), p);
        } else if (k.label.equals(LANG)) {
            p.setStyle(Paint.Style.STROKE);
            c.drawCircle(x, y, dp(12), p);
            c.drawOval(x - dp(5.5f), y - dp(12), x + dp(5.5f), y + dp(12), p);
            c.drawLine(x - dp(12), y, x + dp(12), y, p);
        } else if (k.label.equals(ENTER) && enterLabel.equals(ENTER)) {
            p.setStyle(Paint.Style.STROKE);
            p.setStrokeWidth(dp(2.6f));
            c.drawLine(x - dp(10), y + dp(2), x + dp(10), y + dp(2), p);
            c.drawLine(x + dp(10), y + dp(2), x + dp(10), y - dp(6), p);
            c.drawLine(x - dp(10), y + dp(2), x - dp(4), y - dp(4), p);
            c.drawLine(x - dp(10), y + dp(2), x - dp(4), y + dp(8), p);
        } else {
            String s = k.label.equals(SPACE) ? (russian ? "Русский" : "English")
                    : k.label.equals(ENTER) ? enterLabel : k.label;
            if (shift && panel == 0 && s.length() == 1) s = s.toUpperCase();
            p.setTextSize(dp(s.length() > 4 ? 16 : s.length() > 2 ? 20 : 27));
            c.drawText(s, x, y - (p.ascent() + p.descent()) / 2, p);
            if (k.label.equals(",")) {             // hold the comma for emoji
                p.setTextSize(dp(13));
                c.drawText("☺", x, y - dp(13), p);
            }
        }
        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setStrokeCap(Paint.Cap.BUTT);
    }

    private void startSearch() {
        searching = true;
        query = "";
        results.clear();
        shift = caps = false;
        panel = 0;
        build();
    }

    private void search(String text) {
        query = text;
        Emoji all = service.emoji;
        results = all == null ? new ArrayList<>() : service.emojiNames.search(query, all.groups, 8);
        invalidate();
    }

    private void openEmoji() {
        searching = false;
        recent = service.recentEmoji();
        emojiPage = recent.isEmpty() ? 1 : 0;
        panel = 3;
        build();
    }

    private void drawToolbar(Canvas c, float w, long now) {
        if (searching) {
            p.setColor(0xFFF2F4FF);
            p.setTextSize(dp(results.isEmpty() ? 14 : 26));
            if (results.isEmpty())
                c.drawText(query.isEmpty() ? "Например: огонь, сердце, кот" : "Ничего не найдено", w / 2, dp(31), p);
            for (int i = 0; i < results.size(); i++)
                c.drawText(results.get(i), w * (i + 0.5f) / 8, dp(35), p);
            return;
        }
        String[] names = {"Эмодзи", "Буфер", "Счёт", "Настройки"};
        for (int i = 0; i < 4; i++) {
            float x = w * (i + 0.5f) / 4;
            if (panel == i + 3 && i < 3) {
                p.setColor(alpha(light(x, 0, now), 0.3f));
                c.drawRoundRect(w * i / 4 + dp(4), dp(4), w * (i + 1) / 4 - dp(4), toolHeight() - dp(2), dp(12), dp(12), p);
            }
            drawIcon(c, i, x, dp(flat ? 27 : 20));
            if (flat) continue;                    // icons only, as in the frameless style
            p.setColor(0xFFB9BED0);
            p.setTextSize(dp(11));
            c.drawText(names[i], x, dp(43), p);
        }
    }

    /* Toolbar icons: one line weight and colour, on a 24 dp grid. */
    private void drawIcon(Canvas c, int icon, float x, float y) {
        c.save();
        c.translate(x, y);
        c.scale(density, density);
        p.setStyle(Paint.Style.STROKE);
        p.setStrokeWidth(1.7f);
        p.setStrokeCap(Paint.Cap.ROUND);
        p.setStrokeJoin(Paint.Join.ROUND);
        p.setColor(0xFFF2F4FF);
        switch (icon) {
            case 0:                                   // smile
                c.drawCircle(0, 0, 10, p);
                c.drawArc(-5, -5, 5, 5, 30, 120, false, p);
                c.drawLine(-3.5f, -3, -3.5f, -2, p);
                c.drawLine(3.5f, -3, 3.5f, -2, p);
                break;
            case 1:                                   // clipboard
                c.drawRoundRect(-8, -8, 8, 10, 3, 3, p);
                c.drawRoundRect(-4, -10, 4, -6, 1.5f, 1.5f, p);
                c.drawLine(-4, -1, 4, -1, p);
                c.drawLine(-4, 4, 2, 4, p);
                break;
            case 2:                                   // calculator
                c.drawRoundRect(-8, -10, 8, 10, 3, 3, p);
                c.drawLine(-4, -5, 4, -5, p);
                for (int column = -1; column <= 1; column++)
                    for (int line = 0; line < 2; line++)
                        c.drawPoint(column * 4, 1 + line * 4.5f, p);
                break;
            default:                                  // settings: three sliders
                for (int line = -1; line <= 1; line++) {
                    float knob = line == 0 ? 4 : -3;
                    c.drawLine(-9, line * 7, knob - 2.5f, line * 7, p);
                    c.drawLine(knob + 2.5f, line * 7, 9, line * 7, p);
                    c.drawCircle(knob, line * 7, 2.5f, p);
                }
        }
        p.setStrokeCap(Paint.Cap.BUTT);
        p.setStyle(Paint.Style.FILL);
        c.restore();
    }

    private void drawSuggestions(Canvas c, float w, long now) {
        float top = toolHeight() + dp(2), bottom = barHeight() - dp(6), mid = (top + bottom) / 2 + dp(6);
        if (searching) {
            p.setColor(0xFF1C1E27);
            c.drawRoundRect(dp(6), top, w - dp(6), bottom, dp(12), dp(12), p);
            p.setTextSize(dp(16));
            p.setColor(query.isEmpty() ? 0xFF9298AD : 0xFFF2F4FF);
            c.drawText(query.isEmpty() ? "🔍 Название эмодзи" : "🔍 " + query, w / 2, mid, p);
            p.setColor(0xFFF2F4FF);
            c.drawText("✕", w - dp(28), mid, p);
            return;
        }
        if (panel == 5) {
            String result = Calc.eval(expr);
            p.setColor(0xFFF2F4FF);
            p.setTextSize(dp(20));
            c.drawText((expr.isEmpty() ? "0" : expr) + (result == null ? "" : "  = " + result), w / 2, mid, p);
            return;
        }
        if (panel == 3) {
            String[] tabs = {"🕘", "😀", "👋", "🐶", "🍎", "✈️", "⚽", "💡", "❤️", "🏁"};
            int n = pages() + 1;                       // the magnifier comes first
            p.setTextSize(dp(16));
            for (int i = 0; i < n; i++) {
                if (i == emojiPage + 1) {
                    p.setColor(alpha(light(w / 2, top, now), 0.35f));
                    c.drawRoundRect(w * i / n + dp(1), top, w * (i + 1) / n - dp(1), bottom, dp(10), dp(10), p);
                }
                p.setColor(0xFFF2F4FF);
                c.drawText(i == 0 ? "🔍" : tabs[i - 1], w * (i + 0.5f) / n, mid, p);
            }
            return;
        }
        if (panel == 4) {
            p.setTextSize(dp(14));
            int pinned = service.clips.pinnedCount();
            String[] parts = {"📌 " + pinned, "Без 📌 " + (service.clips.items.size() - pinned),
                    confirmClear ? "Точно?" : "Очистить"};
            for (int i = 0; i < (clipTab == 1 ? 3 : 2); i++) {
                float left = w * (i == 0 ? 0 : i == 1 ? 0.37f : 0.74f), right = w * (i == 0 ? 0.37f : i == 1 ? 0.74f : 1);
                p.setColor(i == clipTab ? alpha(light(w / 2, top, now), 0.35f)
                        : i == 2 && confirmClear ? 0xFF8E2F3C : 0xFF1C1E27);
                c.drawRoundRect(left + dp(3), top, right - dp(3), bottom, dp(10), dp(10), p);
                p.setColor(0xFFF2F4FF);
                c.drawText(parts[i], (left + right) / 2, mid, p);
            }
            return;
        }
        if (suggestions.isEmpty()) {
            p.setColor(0xFF7D8296);
            p.setTextSize(dp(13));
            c.drawText(secret ? "Пароль: подсказки скрыты" : "Подсказки выключены", w / 2, mid, p);
            return;
        }
        float in = ease(suggestAt, 180);
        for (int i = 0; i < suggestions.size() && i < 3; i++) {
            int slot = i == 0 ? 1 : i == 1 ? 0 : 2;          // best word in the middle
            float left = w * slot / 3 + dp(3), right = w * (slot + 1) / 3 - dp(3);
            p.setColor(slot == 1 ? alpha(light(w / 2, top, now), 0.28f) : 0xFF1C1E27);
            c.drawRoundRect(left, top, right, bottom, dp(10), dp(10), p);
            String s = suggestions.get(i);
            if (s.length() > 14) s = s.substring(0, 13) + "…";
            p.setColor(alpha(0xF2F4FF, in));
            p.setTextSize(dp(16));
            c.drawText(s, (left + right) / 2, mid + (1 - in) * dp(6), p);
        }
    }

    /* ---------- clipboard list ---------- */

    private float itemHeight() { return dp(62); }
    private float listBottom() { return getHeight() - dp(56); }

    private float maxScroll() {
        float content = panel == 3 ? (emojiList().size() + 7) / 8 * cellHeight()
                : clipCount() * itemHeight();
        return Math.max(0, content - (listBottom() - barHeight()));
    }

    /* ---------- emoji grid: page 0 is recent, the rest are groups ---------- */

    private float cellHeight() { return dp(46); }

    private int pages() {
        Emoji all = service.emoji;
        return 1 + (all != null ? all.groups.size() : EMOJIS.length);
    }

    private List<String> emojiList() {
        if (emojiPage == 0) return recent;
        Emoji all = service.emoji;
        if (all != null) return all.groups.get(Math.min(emojiPage, all.groups.size()) - 1);
        return Arrays.asList(EMOJIS[Math.min(emojiPage, EMOJIS.length) - 1].split(" "));
    }

    private void drawEmoji(Canvas c, float w) {
        if (scroller.computeScrollOffset()) scroll = scroller.getCurrY();
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        List<String> list = emojiList();
        c.save();
        c.clipRect(0, barHeight(), w, listBottom());
        p.setColor(0xFFFFFFFF);
        if (list.isEmpty()) {
            p.setColor(0xFF9298AD);
            p.setTextSize(dp(15));
            c.drawText("Здесь появятся недавние", w / 2, barHeight() + dp(60), p);
        }
        p.setTextSize(dp(26));
        for (int i = (int) (scroll / cellHeight()) * 8; i < list.size(); i++) {
            float top = barHeight() + i / 8 * cellHeight() - scroll;
            if (top > listBottom()) break;
            c.drawText(list.get(i), (i % 8 + 0.5f) * w / 8, top + dp(33), p);
        }
        c.restore();
    }

    private int cellAt(float x, float y) {
        int i = (int) ((y - barHeight() + scroll) / cellHeight()) * 8 + Math.min(7, (int) (x / getWidth() * 8));
        return i >= 0 && i < emojiList().size() ? i : -1;
    }

    private final Runnable emojiHold = new Runnable() {
        @Override public void run() {
            int i = listPointer < 0 || scrolling ? -1 : cellAt(listDownX, listDownY);
            Emoji all = service.emoji;
            List<String> tones = i < 0 || all == null ? null : all.tones(emojiList().get(i));
            if (tones == null) return;
            longKey = new Key("", 1, null);
            float cell = getWidth() / 8f, top = barHeight() + i / 8 * cellHeight() - scroll;
            longKey.r.set(i % 8 * cell, top, (i % 8 + 1) * cell, top + cellHeight());
            popup = tones.toArray(new String[0]);
            popupColumns = popup.length;
            popupIndex = 0;
            popupAt = SystemClock.uptimeMillis();
            invalidate();
        }
    };

    private void drawClips(Canvas c, float w, long now) {
        if (scroller.computeScrollOffset()) scroll = scroller.getCurrY();
        scroll = Math.max(0, Math.min(scroll, maxScroll()));
        int pinned = service.clips.pinnedCount();           // pinned entries are stored first
        List<Clips.Item> items = clipTab == 0 ? service.clips.items.subList(0, pinned)
                : service.clips.items.subList(pinned, service.clips.items.size());
        c.save();
        c.clipRect(0, barHeight(), w, listBottom());
        if (items.isEmpty()) {
            p.setColor(0xFF9298AD);
            p.setTextSize(dp(15));
            c.drawText("Пока пусто", w / 2, barHeight() + dp(60), p);
            c.drawText(clipTab == 0 ? "Нажмите 📌 у записи, чтобы закрепить" : "Скопируйте текст, и он появится здесь", w / 2, barHeight() + dp(88), p);
        }
        for (int i = (int) (scroll / itemHeight()); i < items.size(); i++) {
            float top = barHeight() + i * itemHeight() - scroll;
            if (top > listBottom()) break;
            Clips.Item item = items.get(i);
            p.setColor(item.pinned ? alpha(light(w / 2, top, now), 0.25f) : 0xFF1C1E27);
            c.drawRoundRect(dp(6), top + dp(3), w - dp(6), top + itemHeight() - dp(3), dp(12), dp(12), p);

            // two lines of preview; only the start of a long text is measured
            String text = item.text.substring(0, Math.min(200, item.text.length())).replace('\n', ' ').trim();
            float room = w - dp(130);
            p.setTextAlign(Paint.Align.LEFT);
            p.setTextSize(dp(15));
            p.setColor(0xFFF2F4FF);
            int first = p.breakText(text, true, room, null);
            String one = text.substring(0, first), two = text.substring(first);
            int second = p.breakText(two, true, room, null);
            if (second < two.length() || item.text.length() > 200)
                two = two.substring(0, Math.max(0, second - 1)) + "…";
            c.drawText(one, dp(18), top + (two.isEmpty() ? dp(36) : dp(27)), p);
            c.drawText(two, dp(18), top + dp(47), p);
            p.setTextAlign(Paint.Align.CENTER);

            p.setTextSize(dp(19));
            p.setColor(item.pinned ? 0xFFFFFFFF : 0x55FFFFFF);
            c.drawText("📌", w - dp(82), top + dp(38), p);
            p.setColor(0xFFB9BED0);
            c.drawText("✕", w - dp(32), top + dp(38), p);
        }
        c.restore();
    }

    private int clipCount() {
        int pinned = service.clips.pinnedCount();
        return clipTab == 0 ? pinned : service.clips.items.size() - pinned;
    }

    private void tapClip(float x, float y) {
        int i = (int) ((y - barHeight() + scroll) / itemHeight());
        if (i < 0 || i >= clipCount()) return;
        if (clipTab == 1) i += service.clips.pinnedCount();
        if (x > getWidth() - dp(57)) service.clips.remove(i);
        else if (x > getWidth() - dp(107)) service.clips.togglePin(i);
        else service.type(service.clips.items.get(i).text);
    }

    /** Returns true when the event belongs to the scrolling list. */
    private boolean onListTouch(MotionEvent e) {
        int action = e.getActionMasked(), i = e.getActionIndex();
        if (listPointer < 0) {
            if (panel != 3 && panel != 4 || action != MotionEvent.ACTION_DOWN && action != MotionEvent.ACTION_POINTER_DOWN
                    || e.getY(i) < barHeight() || e.getY(i) > listBottom()) return false;
            listPointer = e.getPointerId(i);
            listDownX = e.getX(i);
            listDownY = e.getY(i);
            listStartScroll = scroll;
            scrolling = !scroller.isFinished();           // a touch during a fling only stops it
            scroller.forceFinished(true);
            velocity = VelocityTracker.obtain();
            velocity.addMovement(e);
            popup = null;
            if (panel == 3) postDelayed(emojiHold, 350);
            return true;
        }
        int j = e.findPointerIndex(listPointer);
        if (j < 0) return false;
        velocity.addMovement(e);
        float y = e.getY(j);
        if (action == MotionEvent.ACTION_MOVE) {
            float dx = e.getX(j) - listDownX;
            if (popup != null) {                              // choosing a skin tone
                if (Math.abs(dx) > dp(12))
                    popupIndex = Math.max(0, Math.min(popup.length - 1, (int) ((e.getX(j) - popupRect().left) / dp(40))));
                invalidate();
                return true;
            }
            if (panel == 3 && !scrolling && Math.abs(dx) > dp(60) && Math.abs(dx) > Math.abs(y - listDownY) * 1.5f) {
                velocity.recycle();
                velocity = null;
                emoji(emojiPage + (dx < 0 ? 1 : -1));       // build() ends the gesture
                return true;
            }
            if (Math.abs(y - listDownY) > dp(8)) {
                scrolling = true;
                removeCallbacks(emojiHold);
            }
            if (scrolling) scroll = Math.max(0, Math.min(maxScroll(), listStartScroll + listDownY - y));
        } else if (action == MotionEvent.ACTION_CANCEL || e.getPointerId(i) == listPointer
                && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP)) {
            removeCallbacks(emojiHold);
            if (popup != null) {
                if (action != MotionEvent.ACTION_CANCEL) service.typeEmoji(popup[popupIndex]);
                popup = null;
            } else if (action != MotionEvent.ACTION_CANCEL) {
                if (!scrolling && panel == 3) {
                    int cell = cellAt(listDownX, listDownY);
                    if (cell >= 0) {
                        service.typeEmoji(emojiList().get(cell));
                    }
                } else if (!scrolling) tapClip(listDownX, listDownY);
                else {
                    velocity.computeCurrentVelocity(1000);
                    scroller.fling(0, (int) scroll, 0, (int) -velocity.getYVelocity(listPointer),
                            0, 0, 0, (int) maxScroll());
                }
            }
            velocity.recycle();
            velocity = null;
            listPointer = -1;
        } else return false;                              // another finger on the bottom row
        invalidate();
        return true;
    }

    private void emoji(int page) {
        emojiPage = (page + pages()) % pages();
        build();
    }

    private RectF popupRect() {
        float cell = dp(40), width = cell * popupColumns;
        float height = dp(48) * ((popup.length + popupColumns - 1) / popupColumns);
        float left = longKey.r.centerX() - (longKey.pick + 0.5f) * cell;
        left = Math.max(0, Math.min(getWidth() - width, left));
        float top = Math.max(0, longKey.r.top - height - dp(4));
        return new RectF(left, top, left + width, top + height);
    }

    /* The popup entry under the finger; the upper row is reached by sliding up into it. */
    private int popupAtPoint(float x, float y) {
        RectF r = popupRect();
        int column = Math.max(0, Math.min(popupColumns - 1, (int) ((x - r.left) / dp(40))));
        int row = y < r.bottom - dp(48) ? 1 : 0;
        return Math.min(popup.length - 1, row * popupColumns + column);
    }

    /* ---------- touch ---------- */

    private final Runnable longPress = new Runnable() {
        @Override public void run() {
            if (longKey == null) return;
            if (longKey.label.equals(LANG)) { down.clear(); service.picker(); return; }
            if (longKey.label.equals(",")) { down.clear(); openEmoji(); return; }
            if (longKey.alt == null) return;
            popup = longKey.alt.replace("\n", "").split("");
            int line = longKey.alt.indexOf('\n');
            popupColumns = line < 0 ? popup.length : line;
            popupIndex = longKey.pick;
            popupAt = SystemClock.uptimeMillis();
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
        if (onListTouch(e)) return true;
        int i = e.getActionIndex(), id = e.getPointerId(i);
        float x = e.getX(i), y = e.getY(i);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
            case MotionEvent.ACTION_POINTER_DOWN: {
                if (gliding) finishGlide();
                if (y < barHeight()) { tapBar(x, y); return true; }
                Key k = find(x, y);
                if (k == null) return true;
                removeCallbacks(longPress);
                popup = null;
                for (Map.Entry<Integer, Key> held : new ArrayList<>(down.entrySet())) {
                    String label = held.getValue().label;
                    if (Arrays.asList(SHIFT, DEL, SYM, ABC, LANG, MORE, PREV).contains(label)) continue;
                    down.remove(held.getKey());
                    release(held.getValue());
                }
                down.put(id, k);
                downX = x;
                downY = y;
                glidePointer = id;
                if (!secret) press(k);
                if (k.label.equals(DEL)) { erase(); postDelayed(repeat, 380); }
                if (k.label.equals(SPACE)) { spaceX = x; cursorMoved = false; }
                if (k.alt != null || k.label.equals(LANG) || k.label.equals(",")) {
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
                    float mx = e.getX(j), my = e.getY(j);
                    if (!gliding && glide && !searching && !secret && panel == 0 && popup == null && pid == glidePointer
                            && e.getPointerCount() == 1 && isLetter(k)
                            && Math.hypot(mx - downX, my - downY) > k.r.width() * 0.6f && find(mx, my) != k) {
                        gliding = true;
                        glideKey = k;
                        removeCallbacks(longPress);
                        path.clear();
                        addPoint(downX, downY);
                    }
                    if (gliding && pid == glidePointer) {
                        for (int h = 0; h < e.getHistorySize(); h++)
                            addPoint(e.getHistoricalX(j, h), e.getHistoricalY(j, h));
                        addPoint(mx, my);
                        Key under = find(mx, my);
                        if (under != null && under != glideKey && isLetter(under)) {
                            glideKey = under;
                            press(under);
                        }
                    } else if (popup != null && pid == popupPointer) {
                        if (Math.hypot(mx - downX, my - downY) < dp(12)) continue;
                        popupIndex = popupAtPoint(mx, my);
                    } else if (k.label.equals(SPACE) && !searching) {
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
                if (gliding && id == glidePointer) {
                    addPoint(x, y);
                    finishGlide();
                    break;
                }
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
                gliding = false;
                trail.clear();
                down.clear();
                popup = null;
                removeCallbacks(longPress);
                removeCallbacks(repeat);
                break;
        }
        invalidate();
        return true;
    }

    private boolean isLetter(Key k) {
        return k.label.length() == 1 && Character.isLetter(k.label.charAt(0));
    }

    private void addPoint(float x, float y) {
        path.add(new float[]{x, y});
        trail.add(new float[]{x, y, 0});      // third value is age in ms
    }

    private void finishGlide() {
        gliding = false;
        removeCallbacks(longPress);
        down.remove(glidePointer);
        popupPointer = -1;
        Map<Character, float[]> centres = new HashMap<>();
        float unit = 0;
        for (Key k : keys)
            if (isLetter(k)) {
                centres.put(k.label.charAt(0), new float[]{k.r.centerX(), k.r.centerY()});
                unit = k.r.width() + dp(4);
            }
        boolean upper = shift;
        if (!caps) shift = false;
        service.glide(path, centres, unit, russian, upper, caps);
        path.clear();
        invalidate();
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
        if (searching) {
            if (query.length() < 30) search(query + s);
            return;
        }
        boolean upper = shift && panel == 0;
        if (upper && !caps) shift = false;
        service.type(upper ? s.toUpperCase() : s);
        invalidate();
    }

    private void erase() {
        if (searching) {
            if (!query.isEmpty()) search(query.substring(0, query.length() - 1));
            return;
        }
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
            case PREV: emoji(emojiPage - 1); return;
            case SPACE:
                if (searching) commit(" ");
                else if (!cursorMoved) service.space();
                return;
            case ENTER:
                if (searching) openEmoji();
                else service.enter();
                return;
            case LANG: russian = !russian; build(); return;
            case SYM: panel = 1; build(); return;
            case ABC: panel = 0; build(); return;
            case MORE:
                if (panel == 3) { emoji(emojiPage + 1); return; }
                panel = panel == 1 ? 2 : 1;
                build();
                return;
            default:
                if (panel == 5) calculate(k.label);
                else commit(k.label);
        }
    }

    private void tapBar(float x, float y) {
        if (searching) {
            if (y < toolHeight()) {
                int i = (int) (x / getWidth() * 8);
                if (i < results.size()) service.typeEmoji(results.get(i));
            } else if (x > getWidth() - dp(56)) {
                searching = false;
                openEmoji();
            }
            return;
        }
        if (y >= toolHeight()) {
            if (panel == 3) {
                int tab = (int) (x / getWidth() * (pages() + 1));
                if (tab == 0) startSearch();
                else emoji(tab - 1);
                return;
            }
            if (panel == 4) {
                float share = x / getWidth();
                if (share < 0.74f) {
                    clipTab = share < 0.37f ? 0 : 1;
                    scroller.forceFinished(true);
                    scroll = 0;
                    confirmClear = false;
                } else if (clipTab == 1) {
                    if (confirmClear) service.clips.clearUnpinned();
                    confirmClear = !confirmClear;
                }
                invalidate();
                return;
            }
            if (panel == 5 || suggestions.isEmpty()) return;
            int slot = Math.min(2, (int) (x / getWidth() * 3));
            int i = slot == 1 ? 0 : slot == 0 ? 1 : 2;
            if (i < suggestions.size()) service.pick(suggestions.get(i));
            return;
        }
        switch (Math.min(3, (int) (x / getWidth() * 4))) {
            case 0: openEmoji(); break;
            case 1: clipTab = 1; panel = 4; build(); break;
            case 2: panel = 5; build(); break;
            default: service.openSettings();
        }
    }
}
