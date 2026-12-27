package com.helpdeskpro.web.dto;

import com.helpdeskpro.domain.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/** Request/response bodies for /api/tickets. */
public final class TicketDtos {
    private TicketDtos() { }

    public record CreateTicketRequest(
            @NotBlank @Size(max = 150) String title,
            @NotBlank @Size(max = 5000) String description,
            @NotNull Priority priority,
            @NotNull Category category) { }

    public record StatusChangeRequest(@NotNull TicketStatus status, @Size(max = 1000) String note) { }

    /** assigneeId null means "unassign". */
    public record AssignRequest(Long assigneeId) { }

    public record PriorityChangeRequest(@NotNull Priority priority) { }

    public record CommentRequest(@NotBlank @Size(max = 4000) String body) { }

    public record TicketSummary(Long id, String title, TicketStatus status, Priority priority, Category category,
                                String requesterName, String assigneeName, Instant createdAt, Instant updatedAt) {
        public static TicketSummary from(Ticket t) {
            return new TicketSummary(t.getId(), t.getTitle(), t.getStatus(), t.getPriority(), t.getCategory(),
                    t.getCreatedBy().getFullName(),
                    t.getAssignee() == null ? null : t.getAssignee().getFullName(),
                    t.getCreatedAt(), t.getUpdatedAt());
        }
    }

    /**
     * Full ticket, plus what the current user is allowed to do with it,
     * so the frontend can show exactly the right buttons.
     */
    public record TicketDetail(Long id, String title, String description, TicketStatus status, Priority priority,
                               Category category, UserDto requester, UserDto assignee,
                               Instant createdAt, Instant updatedAt, Instant resolvedAt, Instant closedAt,
                               List<TicketStatus> allowedTransitions, boolean canComment, boolean canManage) { }

    public record CommentDto(Long id, String body, String authorName, Role authorRole,
                             boolean systemGenerated, Instant createdAt) {
        public static CommentDto from(Comment c) {
            User a = c.getAuthor();
            return new CommentDto(c.getId(), c.getBody(),
                    a == null ? "System" : a.getFullName(), a == null ? null : a.getRole(),
                    c.isSystemGenerated(), c.getCreatedAt());
        }
    }

    public record Stats(Map<TicketStatus, Long> byStatus, long unassignedOpen, long urgentActive, long assignedToMe) { }
}
