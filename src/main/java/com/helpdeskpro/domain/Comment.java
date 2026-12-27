package com.helpdeskpro.domain;

import jakarta.persistence.*;

import java.time.Instant;

/**
 * A message on a ticket. System-generated comments record lifecycle events
 * ("Status changed from OPEN to IN_PROGRESS") so the thread doubles as an audit trail.
 */
@Entity
@Table(name = "ticket_comment")
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    /** Null for events raised by the system itself (e.g. the auto-close job). */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "author_id")
    private User author;

    @Column(nullable = false, length = 4000)
    private String body;

    @Column(name = "system_generated", nullable = false)
    private boolean systemGenerated;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Comment() { }

    private Comment(Ticket ticket, User author, String body, boolean systemGenerated, Instant createdAt) {
        this.ticket = ticket;
        this.author = author;
        this.body = body;
        this.systemGenerated = systemGenerated;
        this.createdAt = createdAt;
    }

    public static Comment byUser(Ticket ticket, User author, String body) {
        return new Comment(ticket, author, body, false, Instant.now());
    }

    public static Comment event(Ticket ticket, User actor, String text) {
        return new Comment(ticket, actor, text, true, Instant.now());
    }

    public Long getId() { return id; }
    public Ticket getTicket() { return ticket; }
    public User getAuthor() { return author; }
    public String getBody() { return body; }
    public boolean isSystemGenerated() { return systemGenerated; }
    public Instant getCreatedAt() { return createdAt; }

    public void backdate(Instant createdAt) { this.createdAt = createdAt; }
}
