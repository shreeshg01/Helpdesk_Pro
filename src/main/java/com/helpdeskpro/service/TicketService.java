package com.helpdeskpro.service;

import com.helpdeskpro.domain.*;
import com.helpdeskpro.exception.ConflictException;
import com.helpdeskpro.exception.NotFoundException;
import com.helpdeskpro.repository.CommentRepository;
import com.helpdeskpro.repository.TicketRepository;
import com.helpdeskpro.repository.UserRepository;
import com.helpdeskpro.security.AuthUser;
import com.helpdeskpro.web.dto.PageResponse;
import com.helpdeskpro.web.dto.TicketDtos.*;
import com.helpdeskpro.web.dto.UserDto;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

/**
 * All ticket business rules live here: who may see a ticket, which status changes are allowed
 * for whom, assignment, comments and the auto-close job.
 */
@Service
@Transactional
public class TicketService {

    private static final Logger log = LoggerFactory.getLogger(TicketService.class);

    private static final Set<TicketStatus> ACTIVE = EnumSet.of(TicketStatus.OPEN, TicketStatus.IN_PROGRESS);

    private final TicketRepository tickets;
    private final CommentRepository comments;
    private final UserRepository users;

    public TicketService(TicketRepository tickets, CommentRepository comments, UserRepository users) {
        this.tickets = tickets;
        this.comments = comments;
        this.users = users;
    }

    // ----- create & read ---------------------------------------------------------------------

    public TicketDetail create(AuthUser me, CreateTicketRequest req) {
        User requester = loadUser(me.id());
        Ticket ticket = tickets.save(new Ticket(req.title().trim(), req.description().trim(),
                req.priority(), req.category(), requester));
        comments.save(Comment.event(ticket, requester, "Ticket created"));
        log.info("Ticket #{} created by {} (priority {})", ticket.getId(), me.email(), req.priority());
        return toDetail(ticket, me);
    }

    @Transactional(readOnly = true)
    public PageResponse<TicketSummary> list(AuthUser me, TicketStatus status, Priority priority, String query,
                                            boolean assignedToMe, Pageable pageable) {
        Specification<Ticket> spec = (root, cq, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (!me.isStaff()) {
                where.add(cb.equal(root.get("createdBy").get("id"), me.id())); // users only see their own
            }
            if (assignedToMe) {
                where.add(cb.equal(root.get("assignee").get("id"), me.id()));
            }
            if (status != null) where.add(cb.equal(root.get("status"), status));
            if (priority != null) where.add(cb.equal(root.get("priority"), priority));
            if (query != null && !query.isBlank()) {
                String q = query.trim();
                Predicate titleMatch = cb.like(cb.lower(root.get("title")), "%" + q.toLowerCase(Locale.ROOT) + "%");
                where.add(q.matches("#?\\d{1,18}")
                        ? cb.or(titleMatch, cb.equal(root.get("id"), Long.parseLong(q.replace("#", ""))))
                        : titleMatch);
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
        return PageResponse.of(tickets.findAll(spec, pageable), TicketSummary::from);
    }

    @Transactional(readOnly = true)
    public TicketDetail get(AuthUser me, Long id) {
        return toDetail(loadVisible(me, id), me);
    }

    // ----- lifecycle -------------------------------------------------------------------------

    public TicketDetail changeStatus(AuthUser me, Long id, StatusChangeRequest req) {
        Ticket ticket = loadVisible(me, id);
        TicketStatus from = ticket.getStatus();
        TicketStatus to = req.status();

        if (!from.canMoveTo(to)) {
            throw new ConflictException("A ticket can't go from " + label(from) + " to " + label(to) + ".");
        }
        if (!allowedTransitions(me, ticket).contains(to)) {
            throw new AccessDeniedException("Only support staff can move a ticket to " + label(to) + ".");
        }

        User actor = loadUser(me.id());
        Instant now = Instant.now();
        // Starting work on an unassigned ticket assigns it to whoever started it.
        if (to == TicketStatus.IN_PROGRESS && me.isStaff() && ticket.getAssignee() == null) {
            ticket.setAssignee(actor);
            comments.save(Comment.event(ticket, actor, "Assigned to " + actor.getFullName()));
        }
        ticket.moveTo(to, now);

        String event = "Status changed from " + label(from) + " to " + label(to);
        if (req.note() != null && !req.note().isBlank()) event += ": " + req.note().trim();
        comments.save(Comment.event(ticket, actor, event));
        log.info("Ticket #{} {} -> {} by {}", id, from, to, me.email());
        return toDetail(ticket, me);
    }

    public TicketDetail assign(AuthUser me, Long id, Long assigneeId) {
        requireStaff(me);
        Ticket ticket = loadVisible(me, id);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("Closed tickets can't be reassigned.");
        }
        User actor = loadUser(me.id());
        User assignee = null;
        if (assigneeId != null) {
            assignee = loadUser(assigneeId);
            if (!assignee.getRole().isStaff()) {
                throw new ConflictException(assignee.getFullName() + " is not an agent, so they can't be assigned tickets.");
            }
        }
        ticket.setAssignee(assignee);
        ticket.touch(Instant.now());
        comments.save(Comment.event(ticket, actor,
                assignee == null ? "Unassigned" : "Assigned to " + assignee.getFullName()));
        log.info("Ticket #{} assigned to {} by {}", id, assignee == null ? "nobody" : assignee.getEmail(), me.email());
        return toDetail(ticket, me);
    }

    public TicketDetail changePriority(AuthUser me, Long id, Priority priority) {
        requireStaff(me);
        Ticket ticket = loadVisible(me, id);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("Closed tickets can't be changed.");
        }
        if (ticket.getPriority() != priority) {
            Priority old = ticket.getPriority();
            ticket.setPriority(priority);
            ticket.touch(Instant.now());
            comments.save(Comment.event(ticket, loadUser(me.id()), "Priority changed from " + old + " to " + priority));
        }
        return toDetail(ticket, me);
    }

    // ----- comments --------------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<CommentDto> comments(AuthUser me, Long ticketId) {
        loadVisible(me, ticketId);
        return comments.findByTicketIdOrderByCreatedAtAscIdAsc(ticketId).stream().map(CommentDto::from).toList();
    }

    public CommentDto addComment(AuthUser me, Long ticketId, String body) {
        Ticket ticket = loadVisible(me, ticketId);
        if (ticket.getStatus() == TicketStatus.CLOSED) {
            throw new ConflictException("This ticket is closed. Open a new ticket if you still need help.");
        }
        Comment comment = comments.save(Comment.byUser(ticket, loadUser(me.id()), body.trim()));
        ticket.touch(comment.getCreatedAt());
        return CommentDto.from(comment);
    }

    // ----- dashboard & scheduled work --------------------------------------------------------

    @Transactional(readOnly = true)
    public Stats stats(AuthUser me) {
        requireStaff(me);
        Map<TicketStatus, Long> byStatus = new EnumMap<>(TicketStatus.class);
        for (TicketStatus s : TicketStatus.values()) byStatus.put(s, 0L);
        for (Object[] row : tickets.countByStatus()) byStatus.put((TicketStatus) row[0], (Long) row[1]);
        return new Stats(byStatus,
                tickets.countByStatusAndAssigneeIsNull(TicketStatus.OPEN),
                tickets.countByPriorityAndStatusIn(Priority.URGENT, ACTIVE),
                tickets.countByAssigneeIdAndStatusIn(me.id(), ACTIVE));
    }

    /** Closes tickets that have sat in RESOLVED since before {@code cutoff}. Returns how many were closed. */
    public int autoCloseResolvedBefore(Instant cutoff) {
        List<Ticket> stale = tickets.findByStatusAndResolvedAtBefore(TicketStatus.RESOLVED, cutoff);
        Instant now = Instant.now();
        for (Ticket t : stale) {
            t.moveTo(TicketStatus.CLOSED, now);
            comments.save(Comment.event(t, null, "Closed automatically: resolved with no further reply"));
            log.info("Ticket #{} auto-closed", t.getId());
        }
        return stale.size();
    }

    // ----- rules & helpers -------------------------------------------------------------------

    /** Which statuses this user may move this ticket to right now. */
    List<TicketStatus> allowedTransitions(AuthUser me, Ticket ticket) {
        Set<TicketStatus> next = ticket.getStatus().nextStatuses();
        if (me.isStaff()) return List.copyOf(next);
        if (!ticket.isOwnedBy(me.id())) return List.of();
        // The requester can cancel an open ticket, confirm a fix (close) or say it isn't fixed (reopen).
        List<TicketStatus> allowed = new ArrayList<>();
        switch (ticket.getStatus()) {
            case OPEN -> allowed.add(TicketStatus.CLOSED);
            case RESOLVED -> { allowed.add(TicketStatus.CLOSED); allowed.add(TicketStatus.IN_PROGRESS); }
            default -> { }
        }
        return allowed;
    }

    /** Loads a ticket the user is allowed to see. Other people's tickets look "not found" to plain users. */
    private Ticket loadVisible(AuthUser me, Long id) {
        Ticket ticket = tickets.findWithPeopleById(id)
                .orElseThrow(() -> new NotFoundException("Ticket #" + id + " not found"));
        if (!me.isStaff() && !ticket.isOwnedBy(me.id())) {
            throw new NotFoundException("Ticket #" + id + " not found");
        }
        return ticket;
    }

    private User loadUser(Long id) {
        return users.findById(id).orElseThrow(() -> new NotFoundException("User #" + id + " not found"));
    }

    private static void requireStaff(AuthUser me) {
        if (!me.isStaff()) throw new AccessDeniedException("Only support staff can do that.");
    }

    private TicketDetail toDetail(Ticket t, AuthUser me) {
        boolean open = t.getStatus() != TicketStatus.CLOSED;
        return new TicketDetail(t.getId(), t.getTitle(), t.getDescription(), t.getStatus(), t.getPriority(),
                t.getCategory(), UserDto.from(t.getCreatedBy()), UserDto.from(t.getAssignee()),
                t.getCreatedAt(), t.getUpdatedAt(), t.getResolvedAt(), t.getClosedAt(),
                allowedTransitions(me, t), open, open && me.isStaff());
    }

    private static String label(TicketStatus s) {
        return s.name().replace('_', ' ').toLowerCase(Locale.ROOT);
    }
}
