package com.helpdeskpro.service;

import com.helpdeskpro.domain.*;
import com.helpdeskpro.exception.ConflictException;
import com.helpdeskpro.exception.NotFoundException;
import com.helpdeskpro.repository.CommentRepository;
import com.helpdeskpro.repository.TicketRepository;
import com.helpdeskpro.repository.UserRepository;
import com.helpdeskpro.security.AuthUser;
import com.helpdeskpro.web.dto.TicketDtos.StatusChangeRequest;
import com.helpdeskpro.web.dto.TicketDtos.TicketDetail;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Business rules of the ticket lifecycle, tested without Spring or a database. */
@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock TicketRepository tickets;
    @Mock CommentRepository comments;
    @Mock UserRepository users;
    @InjectMocks TicketService service;

    User sam, priya, other;
    Ticket ticket;

    @BeforeEach
    void setUp() {
        sam = user(1L, "sam@example.com", Role.USER);
        priya = user(2L, "priya@helpdesk.local", Role.AGENT);
        other = user(3L, "other@example.com", Role.USER);
        ticket = new Ticket("VPN drops", "Every 30 min", Priority.MEDIUM, Category.TECHNICAL, sam);
        ticket.setIdForTesting(10L);
        lenient().when(tickets.findWithPeopleById(10L)).thenReturn(Optional.of(ticket));
        lenient().when(comments.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void agentStartingWorkOnUnassignedTicketBecomesAssignee() {
        when(users.findById(2L)).thenReturn(Optional.of(priya));

        TicketDetail result = service.changeStatus(auth(priya), 10L,
                new StatusChangeRequest(TicketStatus.IN_PROGRESS, null));

        assertThat(result.status()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(ticket.getAssignee()).isEqualTo(priya);
        verify(comments, times(2)).save(any()); // "Assigned to…" + "Status changed…"
    }

    @Test
    void requesterCannotResolveTheirOwnTicket() {
        ticket.moveTo(TicketStatus.IN_PROGRESS, java.time.Instant.now());

        assertThatThrownBy(() -> service.changeStatus(auth(sam), 10L,
                new StatusChangeRequest(TicketStatus.RESOLVED, null)))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void requesterCanCancelAnOpenTicket() {
        when(users.findById(1L)).thenReturn(Optional.of(sam));

        TicketDetail result = service.changeStatus(auth(sam), 10L, new StatusChangeRequest(TicketStatus.CLOSED, null));

        assertThat(result.status()).isEqualTo(TicketStatus.CLOSED);
        assertThat(result.canComment()).isFalse();
    }

    @Test
    void illegalTransitionIsAConflict() {
        assertThatThrownBy(() -> service.changeStatus(auth(priya), 10L,
                new StatusChangeRequest(TicketStatus.RESOLVED, null)))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("open");
    }

    @Test
    void usersCannotSeeOtherPeoplesTickets() {
        assertThatThrownBy(() -> service.get(auth(other), 10L)).isInstanceOf(NotFoundException.class);
    }

    @Test
    void ticketsCanOnlyBeAssignedToStaff() {
        when(users.findById(2L)).thenReturn(Optional.of(priya));
        when(users.findById(3L)).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> service.assign(auth(priya), 10L, 3L))
                .isInstanceOf(ConflictException.class)
                .hasMessageContaining("not an agent");
    }

    @Test
    void requesterSeesOnlyTheButtonsTheyMayUse() {
        assertThat(service.get(auth(sam), 10L).allowedTransitions()).containsExactly(TicketStatus.CLOSED);
        assertThat(service.get(auth(priya), 10L).allowedTransitions())
                .containsExactlyInAnyOrder(TicketStatus.IN_PROGRESS, TicketStatus.CLOSED);
    }

    private static User user(Long id, String email, Role role) {
        User u = new User(email, email.substring(0, email.indexOf('@')), "hash", role);
        u.setIdForTesting(id);
        return u;
    }

    private static AuthUser auth(User u) {
        return AuthUser.from(u);
    }
}
