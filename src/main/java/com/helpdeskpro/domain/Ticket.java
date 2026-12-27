package com.helpdeskpro.domain;

import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "ticket")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(nullable = false, length = 5000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TicketStatus status;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Priority priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private Category category;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignee_id")
    private User assignee;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** Optimistic locking: two agents editing the same ticket at once get a 409 instead of a lost update. */
    @Version
    private long version;

    protected Ticket() { }

    public Ticket(String title, String description, Priority priority, Category category, User createdBy) {
        this.title = title;
        this.description = description;
        this.priority = priority;
        this.category = category;
        this.createdBy = createdBy;
        this.status = TicketStatus.OPEN;
        this.createdAt = Instant.now();
        this.updatedAt = this.createdAt;
    }

    /**
     * Moves the ticket to a new status and keeps the timestamps consistent.
     * Callers must check {@link TicketStatus#canMoveTo} (and permissions) first.
     */
    public void moveTo(TicketStatus target, Instant now) {
        if (!status.canMoveTo(target)) {
            throw new IllegalStateException("Cannot move ticket from " + status + " to " + target);
        }
        this.status = target;
        switch (target) {
            case RESOLVED -> this.resolvedAt = now;
            case CLOSED -> this.closedAt = now;
            case IN_PROGRESS, OPEN -> this.resolvedAt = null; // reopened or sent back
        }
        touch(now);
    }

    public void touch(Instant now) { this.updatedAt = now; }

    public boolean isOwnedBy(Long userId) { return createdBy.getId().equals(userId); }

    public Long getId() { return id; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public TicketStatus getStatus() { return status; }
    public Priority getPriority() { return priority; }
    public Category getCategory() { return category; }
    public User getCreatedBy() { return createdBy; }
    public User getAssignee() { return assignee; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public Instant getResolvedAt() { return resolvedAt; }
    public Instant getClosedAt() { return closedAt; }

    public void setPriority(Priority priority) { this.priority = priority; }
    public void setAssignee(User assignee) { this.assignee = assignee; }

    /** Used by the demo seeder and tests to create back-dated history. */
    public void backdate(Instant createdAt, Instant updatedAt, Instant resolvedAt) {
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        if (resolvedAt != null) this.resolvedAt = resolvedAt;
    }

    public void setIdForTesting(Long id) { this.id = id; }
}
