package com.example.rgbkeyboard;

import java.util.HashMap;
import java.util.Map;

/** What holding a digit or symbol offers. A line break starts the upper row of the popup. */
final class Symbols {
    static final class Set {
        final String chars;
        final int pick;                 // index selected when the popup opens
        Set(String chars, int pick) { this.chars = chars; this.pick = pick; }
    }

    static final Map<String, Set> HOLD = new HashMap<>();

    private static void add(String key, String chars, int pick) { HOLD.put(key, new Set(chars, pick)); }

    static {
        add("1", "¹½⅓¼⅕\n⅙⅐⅛⅑⅒", 0);
        add("2", "²⅔⅖", 0);
        add("3", "⅗³¾⅜", 1);
        add("4", "⁴⅘", 0);
        add("5", "⅝⁵⅚", 1);
        add("6", "⁶", 0);
        add("7", "⁷⅞", 0);
        add("8", "⁸", 0);
        add("9", "⁹", 0);
        add("0", "∅ⁿ⁰", 2);
        add("#", "№", 0);
        add("₽", "€$¢£\n₹¥₱", 1);
        add("$", "€¢£\n₹¥₱", 1);
        add("-", "—-–·", 1);
        add("+", "±", 0);
        add("(", "[<{", 1);
        add(")", "]>}", 1);
        add("*", "★†‡", 1);
        add("\"", "”„“«»", 1);
        add("'", "’‚‘‹›", 2);
        add("!", "¡", 0);
        add("?", "¿‽", 0);
        add("•", "♣♠♪♥♦", 2);
        add("π", "ΩΠμ", 1);
        add("§", "¶", 0);
        add("^", "←↑↓→", 1);
        add("°", "′″", 0);
        add("=", "∞≠≈", 1);
        add("{", "(", 0);
        add("}", ")", 0);
        add("%", "‰", 0);
    }
}
