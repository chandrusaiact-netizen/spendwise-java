package com.spendwise.common;

import java.time.Instant;

/** start is inclusive, end is exclusive. */
public record DateRange(Instant start, Instant end, String label) {
    public DateRange(Instant start, Instant end) {
        this(start, end, null);
    }
}
