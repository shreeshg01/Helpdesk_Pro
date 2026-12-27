package com.helpdeskpro.domain;

import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketStatusTest {

    @Test
    void followsTheLifecycle() {
        assertThat(TicketStatus.OPEN.nextStatuses()).containsExactlyInAnyOrder(TicketStatus.IN_PROGRESS, TicketStatus.CLOSED);
        assertThat(TicketStatus.IN_PROGRESS.nextStatuses()).containsExactlyInAnyOrder(TicketStatus.RESOLVED, TicketStatus.OPEN);
        assertThat(TicketStatus.RESOLVED.nextStatuses()).containsExactlyInAnyOrder(TicketStatus.CLOSED, TicketStatus.IN_PROGRESS);
        assertThat(TicketStatus.CLOSED.nextStatuses()).isEmpty();
    }

    @Test
    void cannotSkipStraightFromOpenToResolved() {
        assertThat(TicketStatus.OPEN.canMoveTo(TicketStatus.RESOLVED)).isFalse();
    }

    @Test
    void movingSetsAndClearsTimestamps() {
        User requester = new User("a@b.c", "A", "x", Role.USER);
        Ticket t = new Ticket("t", "d", Priority.LOW, Category.GENERAL, requester);
        Instant now = Instant.now();

        t.moveTo(TicketStatus.IN_PROGRESS, now);
        t.moveTo(TicketStatus.RESOLVED, now);
        assertThat(t.getResolvedAt()).isEqualTo(now);

        t.moveTo(TicketStatus.IN_PROGRESS, now); // reopened
        assertThat(t.getResolvedAt()).isNull();

        t.moveTo(TicketStatus.RESOLVED, now);
        t.moveTo(TicketStatus.CLOSED, now);
        assertThat(t.getClosedAt()).isEqualTo(now);
        assertThatThrownBy(() -> t.moveTo(TicketStatus.OPEN, now)).isInstanceOf(IllegalStateException.class);
    }
}
