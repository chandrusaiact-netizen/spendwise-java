package com.spendwise.common;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

/** Rounding and Indian-style formatting (1,23,456), shared by every calculation and message. */
public final class Money {
    private Money() {
    }

    public static BigDecimal scale(BigDecimal v) {
        return v == null ? null : v.setScale(2, RoundingMode.HALF_UP);
    }

    public static double d(BigDecimal v) {
        return v == null ? 0 : v.doubleValue();
    }

    public static double round2(double n) {
        return Double.isFinite(n) ? BigDecimal.valueOf(n).setScale(2, RoundingMode.HALF_UP).doubleValue() : 0;
    }

    /** ₹1,250 for whole amounts, ₹1,250.50 when there are paise. */
    public static String format(double n) {
        BigDecimal v = BigDecimal.valueOf(round2(n)).setScale(2, RoundingMode.HALF_UP);
        String[] parts = v.abs().toPlainString().split("\\.");
        String whole = parts[0];
        StringBuilder out = new StringBuilder();
        if (whole.length() > 3) {
            String head = whole.substring(0, whole.length() - 3);
            for (int i = 0; i < head.length(); i++) {
                if (i > 0 && (head.length() - i) % 2 == 0) out.append(',');
                out.append(head.charAt(i));
            }
            out.append(',').append(whole.substring(whole.length() - 3));
        } else {
            out.append(whole);
        }
        if (!"00".equals(parts[1])) out.append('.').append(parts[1]);
        return (v.signum() < 0 ? "-₹" : "₹") + out;
    }

    public static String format(BigDecimal n) {
        return format(d(n));
    }

    /** 20 instead of 20.0, 62.5 stays 62.5. */
    public static String num(double n) {
        return n == Math.rint(n) ? String.format(Locale.ROOT, "%.0f", n) : BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
    }
}
