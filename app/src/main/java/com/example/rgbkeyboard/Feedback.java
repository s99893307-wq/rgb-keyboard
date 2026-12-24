package com.example.rgbkeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.os.VibrationEffect;
import android.os.Vibrator;
import java.io.File;
import java.io.IOException;
import java.util.Random;

/** Vibration and sound of a key press. Sound follows the media volume. */
final class Feedback {
    private final SharedPreferences prefs;
    private final Vibrator vibrator;
    private final SoundPool pool;
    private final int[] ids = new int[Synth.NAMES.length];
    private final Random random = new Random();

    Feedback(Context c, SharedPreferences prefs) {
        this.prefs = prefs;
        vibrator = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        pool = new SoundPool.Builder().setMaxStreams(6).setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build();
        for (int i = 0; i < ids.length; i++) {
            try {
                File f = new File(c.getCacheDir(), "key" + i + ".wav");
                Synth.writeWav(i, f);
                ids[i] = pool.load(f.getPath(), 1);
            } catch (IOException ignored) { }
        }
    }

    static final String[] VIBRATIONS = {"Лёгкая", "Обычная", "Сильная", "Двойная", "Нарастание", "Эхо"};

    void vibrate() {
        if (vibrator == null || !vibrator.hasVibrator()) return;
        vibrator.vibrate(effect(prefs.getInt("vibrateType", 1), Math.max(5, prefs.getInt("vibrateMs", 25))));
    }

    /* Timings differ as well as strength, for motors that cannot vary the strength. */
    private static VibrationEffect effect(int type, long ms) {
        switch (type) {
            case 0: return VibrationEffect.createOneShot(Math.max(4, ms / 2), 70);
            case 2: return VibrationEffect.createOneShot(ms * 2, 255);
            case 3: return wave(new long[]{ms / 2 + 3, 45, ms / 2 + 3}, new int[]{200, 0, 200});
            case 4: return wave(new long[]{ms, ms, ms}, new int[]{40, 120, 255});
            case 5: return wave(new long[]{ms, 30, ms * 2 / 3 + 1, 30, ms / 3 + 1}, new int[]{255, 0, 120, 0, 60});
            default: return VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE);
        }
    }

    private static VibrationEffect wave(long[] timings, int[] strengths) {
        return VibrationEffect.createWaveform(timings, strengths, -1);
    }

    void sound() {
        int kind = Math.max(0, Math.min(ids.length - 1, prefs.getInt("soundType", 0)));
        float volume = prefs.getInt("volume", 60) / 100f;
        float pitch = 0.96f + random.nextFloat() * 0.08f;      // tiny variation sounds less mechanical
        pool.play(ids[kind], volume, volume, 1, 0, pitch);
    }

    void key() {
        if (prefs.getBoolean("vibrate", true)) vibrate();
        if (prefs.getBoolean("sound", true)) sound();
    }

    void release() { pool.release(); }
}
