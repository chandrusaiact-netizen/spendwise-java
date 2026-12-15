package com.spendwise.receipt;

import com.spendwise.common.AppTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the shop, date, total and items in receipt text. The user always checks the result before anything is saved. */
@Component
@RequiredArgsConstructor
public class ReceiptParser {
    private static final List<String> MONTHS = List.of("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec");
    private static final Map<String, Pattern> KEYWORDS = new LinkedHashMap<>();
    private static final Pattern NUM = Pattern.compile("\\d{1,3}(?:,\\d{2,3})+(?:\\.\\d{1,2})?|\\d+(?:\\.\\d{1,2})?");
    private static final Pattern DECIMAL = Pattern.compile("\\d+[.,]\\d{2}\\b");
    private static final Pattern SKIP = ci("total|subtotal|sub-total|tax|gst|cgst|sgst|vat|cash|change|balance|tender|card|upi|round|discount|amount|qty|invoice|bill no|date|time|tel|phone|gstin");
    private static final Pattern NOT_MERCHANT = ci("receipt|invoice|tax|gstin|bill|date|tel|phone|www|@");
    private static final Pattern GRAND_TOTAL = ci("grand\\s*total|net\\s*(total|amount|payable)|amount\\s*(due|payable)|total\\s*amount|bill\\s*amount");
    private static final Pattern ANY_TOTAL = ci("(^|\\s)total");
    private static final Pattern NOT_TOTAL = ci("sub\\s*-?total|total\\s*(qty|items|tax)");
    private static final Pattern ITEM = ci("^([A-Za-z][A-Za-z0-9 &'().\\-/]{1,40}?)\\s+(?:\\d+\\s*[x@]\\s*)?(?:₹|rs\\.?)?\\s*(\\d{1,3}(?:,\\d{3})*\\.\\d{2}|\\d+\\.\\d{2})$");
    private static final Pattern ISO = Pattern.compile("\\b(20\\d{2})[-/.](\\d{1,2})[-/.](\\d{1,2})\\b");
    private static final Pattern DAY_FIRST = Pattern.compile("\\b(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})\\b");
    private static final Pattern DAY_MONTH = Pattern.compile("\\b(\\d{1,2})[\\s-]([A-Za-z]{3,9})[\\s,-]*(\\d{4}|\\d{2})\\b");
    private static final Pattern MONTH_DAY = Pattern.compile("\\b([A-Za-z]{3,9})\\s+(\\d{1,2}),?\\s+(\\d{4})\\b");

    static {
        KEYWORDS.put("Food", ci("restaurant|cafe|café|coffee|pizza|burger|kitchen|food|swiggy|zomato|bakery|dhaba|hotel|biryani|tea|grocer|supermarket|mart|fresh|dmart|bigbasket|kfc|mcdonald|domino|subway|starbucks"));
        KEYWORDS.put("Transportation", ci("fuel|petrol|diesel|uber|ola|rapido|metro|parking|toll|taxi|cab|indian oil|hp petrol|bharat petroleum|shell"));
        KEYWORDS.put("Healthcare", ci("pharma|chemist|medical|hospital|clinic|apollo|medplus|diagnostic|lab|health"));
        KEYWORDS.put("Shopping", ci("mall|fashion|apparel|store|retail|electronics|amazon|flipkart|myntra|reliance|trends|lifestyle|decathlon"));
        KEYWORDS.put("Entertainment", ci("cinema|pvr|inox|movie|theatre|bookmyshow|game|concert"));
        KEYWORDS.put("Bills", ci("electricity|water|gas|broadband|recharge|airtel|jio|vodafone|bill|utility"));
        KEYWORDS.put("Education", ci("book|stationery|school|college|tuition|course|academy"));
        KEYWORDS.put("Travel", ci("airline|airways|indigo|irctc|railway|flight|resort|travel|booking"));
    }

    private final AppTime time;

    public record Parsed(String merchant, Instant date, BigDecimal total, List<ReceiptScan.Item> items, String suggestedCategory, String rawText) {
    }

    private static Pattern ci(String regex) {
        return Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    }

    private static boolean has(Pattern p, String s) {
        return p.matcher(s).find();
    }

    private static BigDecimal num(String s) {
        return new BigDecimal(s.replace(",", ""));
    }

    public Parsed parse(String input) {
        String text = input.length() > 5000 ? input.substring(0, 5000) : input;
        List<String> lines = Arrays.stream(text.split("\\r?\\n")).map(l -> l.replaceAll("\\s+", " ").trim()).filter(l -> !l.isEmpty() && l.length() <= 200).toList();

        // Shop: first line near the top that is mostly letters.
        String merchant = lines.stream().limit(6)
                .filter(l -> l.matches(".*[A-Za-z]{3,}.*") && !has(NOT_MERCHANT, l) && l.replaceAll("[^A-Za-z]", "").length() >= l.length() * 0.5)
                .findFirst().orElse(null);

        BigDecimal total = findTotal(lines, GRAND_TOTAL);
        if (total == null) total = findTotal(lines, ANY_TOTAL);

        List<ReceiptScan.Item> items = new ArrayList<>();
        for (String l : lines) {
            Matcher m = ITEM.matcher(l);
            if (items.size() < 30 && !has(SKIP, l) && m.find() && m.group(2).length() <= 12) items.add(new ReceiptScan.Item(m.group(1).trim(), num(m.group(2))));
        }
        if (total == null) {
            total = DECIMAL.matcher(text).results().filter(r -> r.group().length() <= 12).map(r -> new BigDecimal(r.group().replace(',', '.'))).max(BigDecimal::compareTo).orElse(null);
        }
        if (total != null && (total.signum() <= 0 || total.compareTo(BigDecimal.valueOf(10_000_000)) >= 0)) total = null;

        String all = (merchant == null ? "" : merchant) + "\n" + text;
        String category = KEYWORDS.entrySet().stream().filter(e -> has(e.getValue(), all)).map(Map.Entry::getKey).findFirst().orElse("Other Expenses");
        return new Parsed(merchant, findDate(text), total == null ? null : total.setScale(2, RoundingMode.HALF_UP), items, category, text);
    }

    /** The last number on the last matching line, e.g. "Grand Total   301.36". */
    private static BigDecimal findTotal(List<String> lines, Pattern kind) {
        for (String l : lines.reversed()) {
            if (!has(kind, l) || has(NOT_TOTAL, l)) continue;
            List<String> nums = NUM.matcher(l).results().map(r -> r.group()).toList();
            if (!nums.isEmpty()) return num(nums.getLast());
        }
        return null;
    }

    private Instant findDate(String text) {
        Matcher m = ISO.matcher(text);
        Instant d = m.find() ? date(m.group(1), month(m.group(2)), m.group(3)) : null;
        if (d == null && (m = DAY_FIRST.matcher(text)).find()) d = date(m.group(3), month(m.group(2)), m.group(1));
        if (d == null && (m = DAY_MONTH.matcher(text)).find()) d = date(m.group(3), month(m.group(2)), m.group(1));
        if (d == null && (m = MONTH_DAY.matcher(text)).find()) d = date(m.group(3), month(m.group(1)), m.group(2));
        return d;
    }

    private static int month(String s) {
        return Character.isDigit(s.charAt(0)) ? Integer.parseInt(s) : MONTHS.indexOf(s.substring(0, 3).toLowerCase()) + 1;
    }

    private Instant date(String year, int month, String day) {
        try {
            int y = Integer.parseInt(year);
            LocalDate d = LocalDate.of(y < 100 ? 2000 + y : y, month, Integer.parseInt(day));
            return d.getYear() > 2000 && !d.isAfter(time.today()) ? time.noon(d) : null;
        } catch (DateTimeException e) {
            return null;
        }
    }
}
