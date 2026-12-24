package com.example.rgbkeyboard;

import java.io.*;
import java.util.Random;

/** Generates the key sounds, so the project needs no audio files. */
final class Synth {
    static final String[] NAMES = {"Мягкий", "Капля", "Дерево", "Механика", "Пузырь", "Стекло"};
    private static final int RATE = 44100;

    static double[] samples(int kind) {
        double[] length = {0.045, 0.09, 0.07, 0.05, 0.08, 0.14};
        double[] out = new double[(int) (RATE * length[kind])];
        Random noise = new Random(7);
        double phase = 0, low = 0;
        for (int i = 0; i < out.length; i++) {
            double t = i / (double) RATE, n = noise.nextDouble() * 2 - 1, v;
            low += (n - low) * 0.25;
            switch (kind) {
                case 0:                                   // soft tap
                    v = Math.sin(2 * Math.PI * 320 * t) * Math.exp(-t * 110) * 0.7 + low * Math.exp(-t * 220) * 0.5;
                    break;
                case 1:                                   // water drop: falling pitch
                    phase += 2 * Math.PI * (500 + 900 * Math.exp(-t * 60)) / RATE;
                    v = Math.sin(phase) * Math.exp(-t * 50);
                    break;
                case 2:                                   // wood block
                    v = (Math.sin(2 * Math.PI * 760 * t) + 0.5 * Math.sin(2 * Math.PI * 2090 * t) * Math.exp(-t * 60))
                            * Math.exp(-t * 80) * 0.65;
                    break;
                case 3:                                   // mechanical switch: click, then bottom-out
                    double second = t > 0.018 ? Math.exp(-(t - 0.018) * 320) : 0;
                    v = (n - low) * (Math.exp(-t * 450) * 0.6 + second * 0.45)
                            + Math.sin(2 * Math.PI * 180 * t) * Math.exp(-t * 90) * 0.35;
                    break;
                case 4:                                   // bubble: rising pitch
                    phase += 2 * Math.PI * (300 + 7000 * t) / RATE;
                    v = Math.sin(phase) * Math.sin(Math.PI * t / length[kind]) * 0.8;
                    break;
                default:                                  // glass
                    v = (Math.sin(2 * Math.PI * 1568 * t) + 0.4 * Math.sin(2 * Math.PI * 3136 * t))
                            * Math.exp(-t * 35) * 0.55;
            }
            double fade = Math.min(1, Math.min(i / 40.0, (out.length - 1 - i) / 200.0));   // no pops
            out[i] = Math.max(-1, Math.min(1, v)) * fade;
        }
        return out;
    }

    static void writeWav(int kind, File file) throws IOException {
        double[] s = samples(kind);
        try (DataOutputStream o = new DataOutputStream(new BufferedOutputStream(new FileOutputStream(file)))) {
            o.writeBytes("RIFF");
            o.writeInt(Integer.reverseBytes(36 + s.length * 2));
            o.writeBytes("WAVEfmt ");
            o.writeInt(Integer.reverseBytes(16));
            o.writeShort(Short.reverseBytes((short) 1));          // PCM
            o.writeShort(Short.reverseBytes((short) 1));          // mono
            o.writeInt(Integer.reverseBytes(RATE));
            o.writeInt(Integer.reverseBytes(RATE * 2));
            o.writeShort(Short.reverseBytes((short) 2));
            o.writeShort(Short.reverseBytes((short) 16));
            o.writeBytes("data");
            o.writeInt(Integer.reverseBytes(s.length * 2));
            for (double v : s) o.writeShort(Short.reverseBytes((short) (v * 30000)));
        }
    }
}
