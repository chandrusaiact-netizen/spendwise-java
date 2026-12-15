package com.spendwise.statement;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Reads one bank SMS such as "Sent Rs.250.00 From HDFC Bank A/C *1234 To SWIGGY On 15/12/26 Ref 634912345678".
 * It is strict: a message that isn't clearly a finished payment in the user's own account gives null.
 */
record BankAlert(String type, BigDecimal amount, String title, String paymentMethod, String reference, LocalDate date) {
    private static final int I = Pattern.CASE_INSENSITIVE;
    private static final String MONEY = "(?:\\brs\\b\\.?|\\binr\\b\\.?|₹)\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)";
    private static final String END = "(?=\\s+(?:on|ref|refno|upi|via|avl|avbl|bal|not|if|by|using|for|dt|date|info|is|has|call|from|to|umn|txn|thru|through)\\b|[.;,](?:\\s|$)|\\.(?-i:(?=[A-Z]))|\\s*[\\n(]|\\s+-|\\s*$)";

    private static final Pattern AMOUNT = Pattern.compile("(?:\\brs\\b\\.?|\\brs(?=\\d)|\\binr\\b\\.?|\\binr(?=\\d)|₹)\\s*(\\d[\\d,]*(?:\\.\\d{1,2})?)", I);
    private static final Pattern BARE_AMOUNT = Pattern.compile("\\b(?:debited|credited)\\s+(?:by|for|with)\\s+(\\d[\\d,]*(?:\\.\\d{1,2})?)", I);
    private static final Pattern BALANCE_BEFORE = Pattern.compile("(?:\\bbal(?:ance)?|\\blimit|\\blmt|\\bavl|\\bavbl|\\bavail\\w*)[^\\d]{0,20}$", I);
    private static final Pattern OWN_ACCOUNT = Pattern.compile("\\b(?:a/?c|acct?|account|card)(?:no|number|ending|with|in|[\\s.:#*xX-])*\\d{2,}", I);
    private static final Pattern DEBIT = Pattern.compile("\\b(?:debited|spent|withdrawn|deducted|withdrawal)\\b|\\b(?:sent|paid|txn|transaction|purchase)(?:\\s+of)?\\s+" + MONEY, I);
    private static final Pattern CREDIT = Pattern.compile("\\b(?:credited|deposited)\\b|\\breceived\\s+" + MONEY, I);

    private static final List<Pattern> NOT_DONE = List.of(
            Pattern.compile("\\b(?:otp|one.time password|passcode)\\b(?:.{0,90}\\bis|\\s*[:-])?\\s*\\d{4,8}\\b|\\b\\d{4,8}\\s+(?:is|as)\\b.{0,40}\\b(?:otp|one.time password|passcode)\\b", I | Pattern.DOTALL),
            Pattern.compile("\\b(?:will|shall|would|to) be (?:auto.?)?(?:debited|credited|deducted)|\\bscheduled\\b|\\bupcoming\\b", I),
            Pattern.compile("\\b(?:declined|failed|unsuccessful|insufficient|could not be|not (?:been )?(?:processed|completed|successful))\\b", I),
            Pattern.compile("\\brequest(?:ed|ing)\\b|\\bcollect request\\b|\\bhas requested\\b", I),
            Pattern.compile("\\b(?:pre.?approved|eligible|apply now|loan offer)\\b", I));

    private static final Pattern CASH = Pattern.compile("\\batm\\b|\\bwithdrawn\\b|\\bcash withdrawal\\b", I);
    private static final List<Pattern> PAID_TO = List.of(
            Pattern.compile(";\\s*([^;\\n]{2,60}?)\\s+credited\\b", I),
            Pattern.compile("\\bupi/(?:p2[a-z]/)?\\d{6,}/([^/\\n]{2,60})", I),
            Pattern.compile("\\b(?:trf|transfer(?:red)?|paid|sent)\\s+to\\s+(.{2,60}?)" + END, I),
            Pattern.compile("\\bto\\s+(.{2,60}?)" + END, I),
            Pattern.compile("\\bat\\s+(.{2,60}?)" + END, I),
            Pattern.compile("\\d\\s+on\\s+([a-z].{1,60}?)" + END, I),
            Pattern.compile("\\binfo:?\\s*(.{2,60}?)" + END, I));
    private static final List<Pattern> GOT_FROM = List.of(
            Pattern.compile("\\bfrom\\s+(.{2,60}?)" + END, I),
            Pattern.compile("\\bupi/(?:p2[a-z]/)?\\d{6,}/([^/\\n]{2,60})", I),
            Pattern.compile("\\binfo:?\\s*(.{2,60}?)" + END, I));
    private static final Pattern NOT_A_NAME = Pattern.compile("^(?:(?:your?|the|a/?c|acct?|account|bank|card|rs|inr)\\b|₹|\\d)|\\b(?:a/?c|acct|account)\\b", I);

    private static final Pattern UPI_REF = Pattern.compile("\\b(?:ref|refno|upi|utr|rrn|imps|txn)(?:[^\\d\\n]|(?<=p)2){0,25}0*([1-9]\\d{11})(?!\\d)", I);
    private static final Pattern UTR = Pattern.compile("\\b[A-Z]{4}[A-Z0-9]?\\d{11,17}\\b");
    private static final Pattern DATE = Pattern.compile("(?<!\\d)(?:(\\d{4})-(\\d{2})-(\\d{2})|(\\d{1,2})[-/.](\\d{1,2})[-/.](\\d{4}|\\d{2})|(\\d{1,2})[- ]?(jan|feb|mar|apr|may|jun|jul|aug|sep|oct|nov|dec)[a-z]*[- ,]*(\\d{4}|\\d{2}))(?!\\d)", I);
    private static final String MONTHS = "janfebmaraprmayjunjulaugsepoctnovdec";

    static BankAlert read(String message) {
        String s = message.replaceAll("[ \\t\\u00a0]+", " ").trim();
        if (NOT_DONE.stream().anyMatch(p -> p.matcher(s).find()) || !OWN_ACCOUNT.matcher(s).find()) return null;

        int out = first(DEBIT, s);
        int in = first(CREDIT, s);
        if (out < 0 && in < 0) return null;
        // "A/c debited ...; SWIGGY credited": the first word is about the user's own account.
        boolean income = out < 0 || (in >= 0 && in < out);
        BigDecimal amount = amount(s);
        if (amount == null) return null;

        String title = !income && CASH.matcher(s).find() ? "Cash withdrawal" : name(s, income ? GOT_FROM : PAID_TO);
        return new BankAlert(income ? "income" : "expense", amount, title != null ? title : income ? "Money received" : "Bank payment", method(s), reference(s), date(s));
    }

    private static int first(Pattern p, String s) {
        Matcher m = p.matcher(s);
        return m.find() ? m.start() : -1;
    }

    private static BigDecimal amount(String s) {
        Matcher m = AMOUNT.matcher(s);
        while (m.find()) {
            if (!BALANCE_BEFORE.matcher(s.substring(0, m.start())).find()) return number(m.group(1));
        }
        Matcher b = BARE_AMOUNT.matcher(s);
        return b.find() ? number(b.group(1)) : null;
    }

    private static BigDecimal number(String text) {
        String digits = text.replace(",", "");
        BigDecimal n = digits.length() > 13 ? BigDecimal.ZERO : new BigDecimal(digits);
        return n.signum() > 0 && n.compareTo(BigDecimal.valueOf(1_000_000_000)) <= 0 ? n : null;
    }

    private static String name(String s, List<Pattern> patterns) {
        for (Pattern p : patterns) {
            Matcher m = p.matcher(s);
            while (m.find()) {
                String n = m.group(1).replaceFirst("(?i)^(?:vpa|upi|m/s\\.?)\\s+", "").trim();
                if (n.contains("@")) n = n.substring(0, n.indexOf('@')).replaceAll("[._-]+", " ").trim();
                else if (NOT_A_NAME.matcher(n).find()) continue;
                if (n.length() < 2) continue;
                return tidy(n);
            }
        }
        return null;
    }

    /** "SWIGGY" → "Swiggy", the same style the statement reader uses, so categories are remembered across both. */
    private static String tidy(String n) {
        if (!n.equals(n.toUpperCase(Locale.ROOT)) && !n.equals(n.toLowerCase(Locale.ROOT))) return n;
        return Pattern.compile("(^|[\\s.&('])([a-z])").matcher(n.toLowerCase(Locale.ROOT)).replaceAll(r -> Matcher.quoteReplacement(r.group(1) + r.group(2).toUpperCase(Locale.ROOT)));
    }

    private static String method(String s) {
        String t = s.toLowerCase(Locale.ROOT);
        if (t.contains("credit card") || (t.contains("card") && Pattern.compile("\\b(?:limit|lmt)\\b").matcher(t).find())) return "Credit Card";
        if (Pattern.compile("\\bupi\\b|\\bvpa\\b|\\w@\\w").matcher(t).find()) return "UPI";
        if (CASH.matcher(t).find() || Pattern.compile("\\bcard\\b").matcher(t).find()) return "Debit Card";
        return Pattern.compile("\\b(?:neft|imps|rtgs|net ?banking|nach|ach)\\b").matcher(t).find() ? "Net Banking" : "Other";
    }

    private static String reference(String s) {
        Matcher m = UPI_REF.matcher(s);
        if (m.find()) return m.group(1);
        Matcher u = UTR.matcher(s);
        return u.find() ? u.group() : null;
    }

    private static LocalDate date(String s) {
        Matcher m = DATE.matcher(s);
        while (m.find()) {
            try {
                if (m.group(1) != null) return LocalDate.of(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)), Integer.parseInt(m.group(3)));
                boolean word = m.group(8) != null;
                int year = Integer.parseInt(m.group(word ? 9 : 6));
                int month = word ? MONTHS.indexOf(m.group(8).toLowerCase(Locale.ROOT)) / 3 + 1 : Integer.parseInt(m.group(5));
                return LocalDate.of(year < 100 ? 2000 + year : year, month, Integer.parseInt(m.group(word ? 7 : 4)));
            } catch (DateTimeException e) {
                // not a date after all; look further
            }
        }
        return null;
    }
}
