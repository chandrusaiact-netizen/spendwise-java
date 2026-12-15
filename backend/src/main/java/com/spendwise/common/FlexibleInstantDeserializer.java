package com.spendwise.common;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.jackson.JacksonComponent;
import tools.jackson.core.JsonParser;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;

import java.time.Instant;

/** Lets request bodies use "2026-05-01" as well as full ISO timestamps. */
@JacksonComponent
@RequiredArgsConstructor
public class FlexibleInstantDeserializer extends ValueDeserializer<Instant> {
    private final AppTime time;

    @Override
    public Instant deserialize(JsonParser p, DeserializationContext ctx) {
        String text = p.getValueAsString();
        if (text == null || text.isBlank()) return null;
        try {
            return time.parse(text);
        } catch (IllegalArgumentException e) {
            return (Instant) ctx.handleWeirdStringValue(Instant.class, text, "Invalid date");
        }
    }
}
