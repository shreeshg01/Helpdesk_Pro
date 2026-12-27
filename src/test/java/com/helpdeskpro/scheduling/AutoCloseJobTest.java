package com.helpdeskpro.scheduling;

import com.helpdeskpro.domain.*;
import com.helpdeskpro.repository.TicketRepository;
import com.helpdeskpro.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class AutoCloseJobTest {

    @Autowired AutoCloseJob job;
    @Autowired TicketRepository tickets;
    @Autowired UserRepository users;

    @Test
    void closesOnlyTicketsResolvedLongAgo() {
        User u = users.save(new User("autoclose@test.local", "Auto", "hash", Role.USER));
        Instant longAgo = Instant.now().minus(Duration.ofDays(10));

        Ticket stale = resolvedTicket(u, "stale", longAgo);
        Ticket fresh = resolvedTicket(u, "fresh", Instant.now());

        job.run();

        assertThat(tickets.findById(stale.getId()).orElseThrow().getStatus()).isEqualTo(TicketStatus.CLOSED);
        assertThat(tickets.findById(fresh.getId()).orElseThrow().getStatus()).isEqualTo(TicketStatus.RESOLVED);
    }

    private Ticket resolvedTicket(User u, String title, Instant resolvedAt) {
        Ticket t = new Ticket(title, "d", Priority.LOW, Category.GENERAL, u);
        t.moveTo(TicketStatus.IN_PROGRESS, resolvedAt);
        t.moveTo(TicketStatus.RESOLVED, resolvedAt);
        return tickets.save(t);
    }
}
