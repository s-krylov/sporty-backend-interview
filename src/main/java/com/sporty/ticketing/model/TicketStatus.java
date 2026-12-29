package com.sporty.ticketing.model;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Arrays;
import java.util.Locale;

public enum TicketStatus {
    OPEN("open"),
    IN_PROGRESS("in_progress"),
    RESOLVED("resolved"),
    CLOSED("closed");

    private final String value;

    TicketStatus(String value) {
        this.value = value;
    }

    @JsonValue
    public String getValue() {
        return value;
    }

    @JsonCreator
    public static TicketStatus fromValue(String value) {
        final String lowerCasedValue = value.toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
            .filter(status -> status.value.equals(lowerCasedValue))
            .findFirst()
            .orElseThrow(() -> new IllegalArgumentException("Unsupported ticket status: " + value));
    }
}
