package com.example.rgbkeyboard;

import java.math.BigDecimal;
import java.math.MathContext;

/** + - × ÷ % and brackets. 200+10% = 220, 200×10% = 20. Returns null if it cannot be computed. */
final class Calc {
    private final String s;
    private int pos;
    private boolean percent;

    private Calc(String s) { this.s = s; }

    static String eval(String text) {
        try {
            Calc c = new Calc(text);
            double v = c.sum();
            if (c.pos < c.s.length() || Double.isNaN(v) || Double.isInfinite(v)) return null;
            if (v == 0) return "0";
            return new BigDecimal(v).round(new MathContext(12)).stripTrailingZeros().toPlainString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private boolean eat(char c) {
        if (pos < s.length() && s.charAt(pos) == c) { pos++; return true; }
        return false;
    }

    private double sum() {
        double v = product();
        while (true) {
            int sign = eat('+') ? 1 : eat('−') ? -1 : 0;
            if (sign == 0) return v;
            double t = product();
            v += sign * (percent ? v * t : t);
        }
    }

    private double product() {
        double v = value();
        boolean pure = percent;
        while (true) {
            if (eat('×')) v *= value();
            else if (eat('÷')) v /= value();
            else { percent = pure; return v; }
            pure = false;
        }
    }

    private double value() {
        percent = false;
        if (eat('−')) { double v = value(); return -v; }
        double v;
        if (eat('(')) {
            v = sum();
            eat(')');
            percent = false;
        } else {
            int from = pos;
            while (pos < s.length() && (Character.isDigit(s.charAt(pos)) || s.charAt(pos) == '.')) pos++;
            v = Double.parseDouble(s.substring(from, pos));
        }
        if (eat('%')) { v /= 100; percent = true; }
        return v;
    }
}
