package com.example.rgbkeyboard;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Russian and English emoji names from the Unicode CLDR annotation files. */
final class EmojiNames {
    private static final Pattern LINE =
            Pattern.compile("<annotation cp=\"([^\"]+)\"( type=\"tts\")?>([^<]*)</annotation>");
    private final Map<String, String> names = new HashMap<>();      // the short name
    private final Map<String, String> words = new HashMap<>();      // " keyword keyword "

    private static String key(String emoji) { return emoji.replace("\uFE0F", ""); }

    private static String plain(String s) {
        return s.toLowerCase(Locale.ROOT).replace('ё', 'е').trim();
    }

    synchronized void load(InputStream in) throws IOException {
        BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
        String line;
        while ((line = r.readLine()) != null) {
            Matcher m = LINE.matcher(line);
            if (!m.find()) continue;
            String emoji = key(m.group(1)), text = plain(m.group(3)).replace("&amp;", "&");
            if (m.group(2) != null) names.merge(emoji, "|" + text + "|", String::concat);
            for (String w : text.split("[ |:,]+"))
                if (!w.isEmpty()) words.merge(emoji, " " + w + " ", String::concat);
        }
    }

    /** Emoji of the list that match every word typed, best first. */
    synchronized List<String> search(String query, List<List<String>> groups, int limit) {
        List<String> out = new ArrayList<>();
        String q = plain(query);
        if (q.isEmpty()) return out;
        List<List<String>> ranks = Arrays.asList(new ArrayList<>(), new ArrayList<>(),
                new ArrayList<>(), new ArrayList<>());
        for (List<String> group : groups)
            for (String emoji : group) {
                String name = names.get(key(emoji)), keywords = words.get(key(emoji));
                if (keywords == null) continue;
                boolean all = true;
                for (String part : q.split(" +")) all &= keywords.contains(" " + part);
                int rank;
                if (name != null && name.contains("|" + q + "|")) rank = 0;
                else if (name != null && name.contains("|" + q)) rank = 1;
                else if (all) rank = 2;
                else if (q.length() > 2 && keywords.contains(q)) rank = 3;
                else continue;
                ranks.get(rank).add(emoji);
            }
        for (List<String> rank : ranks)
            for (String emoji : rank)
                if (out.size() < limit) out.add(emoji);
        return out;
    }
}
