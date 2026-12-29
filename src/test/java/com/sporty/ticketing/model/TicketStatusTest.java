package com.sporty.ticketing.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class TicketStatusTest {

    @ParameterizedTest
    @EnumSource(TicketStatus.class)
    void parsesEveryValueRegardlessOfCase(TicketStatus status) {
        assertThat(TicketStatus.fromValue(status.getValue())).isEqualTo(status);
        assertThat(TicketStatus.fromValue(status.getValue().toUpperCase(Locale.ROOT))).isEqualTo(status);
    }

    @Test
    void rejectsUnsupportedValue() {
        assertThatThrownBy(() -> TicketStatus.fromValue("deleted"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unsupported ticket status: deleted");
    }

    @Test
    void parsingDoesNotDependOnDefaultLocale() {
        Locale original = Locale.getDefault();
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));

            assertThat(TicketStatus.fromValue("IN_PROGRESS")).isEqualTo(TicketStatus.IN_PROGRESS);
        } finally {
            Locale.setDefault(original);
        }
    }
}
