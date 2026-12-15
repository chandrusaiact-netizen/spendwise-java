package com.spendwise.common;

import com.spendwise.config.AppProperties;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.Locale;

/** All "today / this month" logic uses one configured timezone, whatever the server's own clock is set to. */
@Component
public class AppTime {
    private static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter NICE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter LONG = DateTimeFormatter.ofPattern("EEE MMM dd yyyy", Locale.ENGLISH);

    private final ZoneId zone;
    private final Clock clock;

    public AppTime(AppProperties props) {
        this.zone = ZoneId.of(props.timezone());
        this.clock = Clock.system(zone);
    }

    public Instant now() {
        return clock.instant();
    }

    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public LocalDate dateOf(Instant i) {
        return i.atZone(zone).toLocalDate();
    }

    public Instant startOf(LocalDate d) {
        return d.atStartOfDay(zone).toInstant();
    }

    /** Plain dates are stored at local noon, so "2026-05-01" never slips into April in another timezone. */
    public Instant noon(LocalDate d) {
        return d.atTime(12, 0).atZone(zone).toInstant();
    }

    /** Accepts YYYY-MM-DD or an ISO timestamp. */
    public Instant parse(String text) {
        String s = text.trim();
        try {
            Instant i = s.matches("\\d{4}-\\d{2}-\\d{2}") ? noon(LocalDate.parse(s)) : ZonedDateTime.parse(s).toInstant();
            int year = dateOf(i).getYear();
            if (year < 1970 || year > 9998) throw new DateTimeException("out of range");
            return i;
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Invalid date");
        }
    }

    public Instant parseQuery(String field, String text) {
        if (text == null || text.isBlank()) return null;
        try {
            return parse(text);
        } catch (IllegalArgumentException e) {
            throw ApiException.invalid(field, "Invalid date");
        }
    }

    public int daysBetween(Instant a, Instant b) {
        return (int) ChronoUnit.DAYS.between(dateOf(a), dateOf(b));
    }

    public DateRange days(LocalDate from, LocalDate toExclusive, String label) {
        return new DateRange(startOf(from), startOf(toExclusive), label);
    }

    public DateRange month(int year, int month) {
        LocalDate first = LocalDate.of(year, month, 1);
        return days(first, first.plusMonths(1), null);
    }

    public DateRange week() {
        LocalDate monday = today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return days(monday, monday.plusDays(7), "This week");
    }

    public DateRange lastWeek() {
        LocalDate monday = today().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return days(monday.minusDays(7), monday, "Last week");
    }

    public DateRange thisMonth() {
        LocalDate first = today().withDayOfMonth(1);
        return days(first, first.plusMonths(1), "This month");
    }

    public DateRange lastMonth() {
        LocalDate first = today().withDayOfMonth(1);
        return days(first.minusMonths(1), first, "Last month");
    }

    public DateRange last30() {
        return days(today().minusDays(29), today().plusDays(1), "Last 30 days");
    }

    public DateRange year(int year) {
        return days(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1), "This year");
    }

    /** period: week | month | last_month | year | last_30 | custom */
    public DateRange resolve(String period, String from, String to) {
        return switch (period == null || period.isBlank() ? "month" : period) {
            case "week" -> week();
            case "month" -> thisMonth();
            case "last_month" -> lastMonth();
            case "year" -> year(today().getYear());
            case "last_30" -> last30();
            case "custom" -> {
                Instant f = parseQuery("from", from);
                Instant t = parseQuery("to", to);
                yield days(f == null ? today().minusDays(29) : dateOf(f), (t == null ? today() : dateOf(t)).plusDays(1), "Custom range");
            }
            default -> throw ApiException.invalid("period", "Invalid period");
        };
    }

    /**
     * The equal-length window just before this one. A period still in progress is compared with the
     * same number of elapsed days, not with the whole previous period.
     */
    public DateRange previous(DateRange r) {
        Duration len = Duration.between(r.start(), r.end());
        Instant tomorrow = startOf(today().plusDays(1));
        Duration elapsed = r.end().isAfter(tomorrow) && tomorrow.isAfter(r.start()) ? Duration.between(r.start(), tomorrow) : len;
        Instant start = r.start().minus(len);
        return new DateRange(start, start.plus(elapsed));
    }

    public Instant advance(Instant date, String cycle) {
        ZonedDateTime d = date.atZone(zone);
        return (switch (cycle) {
            case "weekly" -> d.plusWeeks(1);
            case "quarterly" -> d.plusMonths(3);
            case "yearly" -> d.plusYears(1);
            default -> d.plusMonths(1);
        }).toInstant();
    }

    public String monthYear(LocalDate d) {
        return MONTH_YEAR.format(d);
    }

    public String nice(LocalDate d) {
        return NICE.format(d);
    }

    public String longDate(Instant i) {
        return LONG.format(dateOf(i));
    }
}
