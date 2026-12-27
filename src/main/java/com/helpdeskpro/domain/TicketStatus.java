package com.helpdeskpro.domain;

import java.util.EnumSet;
import java.util.Set;

/**
 * The ticket lifecycle as a small state machine.
 *
 * <pre>
 *   OPEN ──start──▶ IN_PROGRESS ──resolve──▶ RESOLVED ──close──▶ CLOSED
 *    │  ◀──back to queue──┘          ▲            │
 *    │                               └──reopen────┘
 *    └──────────────cancel──────────────────────────▶ CLOSED
 * </pre>
 */
public enum TicketStatus {
    OPEN, IN_PROGRESS, RESOLVED, CLOSED;

    public Set<TicketStatus> nextStatuses() {
        return switch (this) {
            case OPEN -> EnumSet.of(IN_PROGRESS, CLOSED);
            case IN_PROGRESS -> EnumSet.of(RESOLVED, OPEN);
            case RESOLVED -> EnumSet.of(CLOSED, IN_PROGRESS);
            case CLOSED -> EnumSet.noneOf(TicketStatus.class);
        };
    }

    public boolean canMoveTo(TicketStatus target) {
        return nextStatuses().contains(target);
    }
}
