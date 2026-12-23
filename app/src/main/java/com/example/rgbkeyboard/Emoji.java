package com.example.rgbkeyboard;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.Predicate;

/** The Unicode emoji list (emoji-test.txt): nine groups, with skin tones kept as variants. */
final class Emoji {
    final List<List<String>> groups = new ArrayList<>();
    private final Map<String, List<String>> variants = new HashMap<>();

    /** shown rejects emoji that the phone's font cannot draw. */
    static Emoji parse(InputStream in, Predicate<String> shown) throws IOException {
        Emoji e = new Emoji();
        Map<String, String> bases = new HashMap<>();
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        List<String> group = null;
        String line;
        while ((line = r.readLine()) != null) {
            if (line.startsWith("# group:")) {
                group = line.endsWith("Component") ? null : new ArrayList<>();
                if (group != null) e.groups.add(group);
                continue;
            }
            int semi = line.indexOf(';');
            if (group == null || line.startsWith("#") || semi < 0 || !line.substring(semi + 1).trim().startsWith("fully-qualified"))
                continue;
            StringBuilder all = new StringBuilder(), plain = new StringBuilder();
            int tone = 0;
            boolean mixed = false;
            for (String hex : line.substring(0, semi).trim().split(" +")) {
                int cp = Integer.parseInt(hex, 16);
                all.appendCodePoint(cp);
                if (cp >= 0x1F3FB && cp <= 0x1F3FF) {
                    if (tone != 0 && tone != cp) mixed = true;
                    tone = cp;
                } else if (cp != 0xFE0F) plain.appendCodePoint(cp);
            }
            String s = all.toString();
            if (!shown.test(s)) continue;
            if (tone == 0) {
                group.add(s);
                bases.put(plain.toString(), s);
            } else if (!mixed) {
                String base = bases.get(plain.toString());
                if (base == null) continue;
                List<String> list = e.variants.get(base);
                if (list == null) e.variants.put(base, list = new ArrayList<>(Collections.singletonList(base)));
                list.add(s);
            }
        }
        return e;
    }

    /** The emoji followed by its skin tones, or null if it has none. */
    List<String> tones(String emoji) { return variants.get(emoji); }
}
