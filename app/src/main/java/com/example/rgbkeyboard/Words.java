package com.example.rgbkeyboard;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Frequency-ordered dictionary: completions, one-typo corrections and swipe recognition. */
final class Words {
    private final List<String> list = new ArrayList<>();
    private final Set<String> set = new HashSet<>();

    /** Lines are "word count", most frequent first. */
    void load(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null && list.size() < 45000) {
            int space = line.indexOf(' ');
            add(space < 0 ? line : line.substring(0, space));
        }
    }

    void add(String w) {
        if (w.matches("[а-яё]+|[a-z]+") && set.add(w)) list.add(w);
    }

    /** Up to three distinct words for what has been typed; learned words come first. */
    List<String> suggest(String typed, Map<String, Integer> learned) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        List<String> mine = new ArrayList<>(learned.keySet());
        mine.sort((a, b) -> learned.get(b) - learned.get(a));
        boolean known = set.contains(typed) || learned.containsKey(typed);
        if (!known) out.add(typed);
        for (String w : mine) if (out.size() < 3 && w.startsWith(typed) && !w.equals(typed)) out.add(w);
        if (!known && typed.length() > 2)
            for (String w : list) {
                if (out.size() >= 2) break;
                if (oneTypo(typed, w)) out.add(w);
            }
        for (String w : list) {
            if (out.size() >= 3) break;
            if (w.startsWith(typed)) out.add(w);
        }
        for (String w : list) {
            if (out.size() >= 3 || typed.length() < 2) break;
            if (oneTypo(typed, w)) out.add(w);
        }
        if (out.size() < 3) out.add(typed);
        return new ArrayList<>(out);
    }

    private static final String[] KEYS = {"йцукенгшщзх", "фывапролджэ", "ячсмитьбю",
            "qwertyuiop", "asdfghjkl", "zxcvbnm"};

    /** The likely intended word for an unknown one, or null to leave it alone. */
    String correct(String typed) {
        if (typed.length() < 3 || set.contains(typed)) return null;
        String any = null;
        for (int i = 0; i < list.size() && i < 20000; i++) {
            String w = list.get(i);
            if (!oneTypo(typed, w)) continue;
            if (slip(typed, w)) return w;          // a neighbouring key or swapped letters
            if (any == null && i < 5000 && typed.length() > 3) any = w;
        }
        return any;
    }

    private static boolean slip(String a, String b) {
        if (a.length() != b.length()) return false;
        int i = 0;
        while (a.charAt(i) == b.charAt(i)) i++;
        if (i + 1 < a.length() && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i)) return true;
        return adjacent(a.charAt(i), b.charAt(i));
    }

    static boolean adjacent(char a, char b) {
        for (int set = 0; set < 2; set++) {
            int ar = -1, ac = 0, br = -1, bc = 0;
            for (int r = 0; r < 3; r++) {
                String row = KEYS[set * 3 + r];
                if (row.indexOf(a) >= 0) { ar = r; ac = row.indexOf(a); }
                if (row.indexOf(b) >= 0) { br = r; bc = row.indexOf(b); }
            }
            if (ar >= 0 && br >= 0) return Math.abs(ar - br) <= 1 && Math.abs(ac - bc) <= 1;
        }
        return false;
    }

    /** How likely each letter is to follow the start of a word; the shares add up to 1. */
    Map<Character, Float> nextLetters(String start) {
        Map<Character, Float> out = new HashMap<>();
        float total = 0;
        for (int i = 0; i < list.size() && i < 20000; i++) {
            String w = list.get(i);
            if (w.length() <= start.length() || !w.startsWith(start)) continue;
            float weight = 1f / (i + 10);
            char c = w.charAt(start.length());
            out.put(c, out.containsKey(c) ? out.get(c) + weight : weight);
            total += weight;
        }
        for (Map.Entry<Character, Float> e : out.entrySet()) e.setValue(e.getValue() / total);
        return out;
    }

    /** One wrong, missing, extra or swapped letter. */
    static boolean oneTypo(String a, String b) {
        int n = a.length(), m = b.length();
        if (Math.abs(n - m) > 1 || a.equals(b)) return false;
        int i = 0;
        while (i < n && i < m && a.charAt(i) == b.charAt(i)) i++;
        if (n == m) {
            if (a.regionMatches(i + 1, b, i + 1, n - i - 1)) return true;
            return i + 1 < n && a.charAt(i) == b.charAt(i + 1) && a.charAt(i + 1) == b.charAt(i)
                    && a.regionMatches(i + 2, b, i + 2, n - i - 2);
        }
        return n > m ? a.regionMatches(i + 1, b, i, m - i) : b.regionMatches(i + 1, a, i, n - i);
    }

    /**
     * Words that best fit a finger path. keys maps a letter to its {x, y} centre,
     * path holds {x, y} points, unit is the width of one key.
     */
    List<String> swipe(List<float[]> path, Map<Character, float[]> keys, float unit) {
        List<String> out = new ArrayList<>();
        if (path.size() < 2) return out;
        float[] first = path.get(0), last = path.get(path.size() - 1);
        float[][] drawn = resample(path);
        float drawnLength = length(path);
        List<Map.Entry<String, Float>> found = new ArrayList<>();
        for (int rank = 0; rank < list.size(); rank++) {
            String w = list.get(rank);
            if (w.length() < 2) continue;
            float[] a = key(keys, w.charAt(0)), z = key(keys, w.charAt(w.length() - 1));
            if (a == null || z == null || dist(a, first) > unit * 1.2f || dist(z, last) > unit * 1.4f) continue;
            List<float[]> ideal = new ArrayList<>();
            for (int i = 0; i < w.length(); i++) {
                float[] p = key(keys, w.charAt(i));
                if (p == null) { ideal = null; break; }
                ideal.add(p);
            }
            if (ideal == null) continue;
            float idealLength = length(ideal);
            if (Math.abs(idealLength - drawnLength) > unit * 3 + drawnLength * 0.3f) continue;
            float[][] q = resample(ideal);
            float d = 0;
            for (int i = 0; i < q.length; i++) d += dist(q[i], drawn[i]);
            float score = d / q.length / unit + 0.04f * (float) Math.log(rank + 1)
                    + 0.05f * Math.abs(idealLength - drawnLength) / unit;
            found.add(new AbstractMap.SimpleEntry<>(w, score));
        }
        found.sort((x, y) -> Float.compare(x.getValue(), y.getValue()));
        for (Map.Entry<String, Float> e : found) {
            out.add(e.getKey());
            if (out.size() == 3) break;
        }
        return out;
    }

    private static float[] key(Map<Character, float[]> keys, char c) {
        float[] p = keys.get(c);
        if (p == null && c == 'ё') p = keys.get('е');
        if (p == null && c == 'ъ') p = keys.get('ь');
        return p;
    }

    private static float dist(float[] a, float[] b) {
        return (float) Math.hypot(a[0] - b[0], a[1] - b[1]);
    }

    private static float length(List<float[]> p) {
        float l = 0;
        for (int i = 1; i < p.size(); i++) l += dist(p.get(i - 1), p.get(i));
        return l;
    }

    private static float[][] resample(List<float[]> p) {
        float[][] out = new float[32][2];
        float step = length(p) / 31, done = 0;
        int seg = 1;
        for (int i = 0; i < 32; i++) {
            float want = i * step;
            while (seg < p.size() - 1 && done + dist(p.get(seg - 1), p.get(seg)) < want) {
                done += dist(p.get(seg - 1), p.get(seg));
                seg++;
            }
            float[] a = p.get(seg - 1), b = p.get(seg);
            float l = dist(a, b), t = l == 0 ? 0 : Math.max(0, Math.min(1, (want - done) / l));
            out[i][0] = a[0] + (b[0] - a[0]) * t;
            out[i][1] = a[1] + (b[1] - a[1]) * t;
        }
        return out;
    }
}
