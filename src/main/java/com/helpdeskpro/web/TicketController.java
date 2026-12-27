package com.helpdeskpro.web;

import com.helpdeskpro.domain.Priority;
import com.helpdeskpro.domain.TicketStatus;
import com.helpdeskpro.security.AuthUser;
import com.helpdeskpro.service.TicketService;
import com.helpdeskpro.web.dto.PageResponse;
import com.helpdeskpro.web.dto.TicketDtos.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.util.List;

@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;

    public TicketController(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    /**
     * Lists tickets. Plain users only ever see their own; staff see the whole queue.
     * sort: "updated" (default), "newest" or "oldest".
     */
    @GetMapping
    public PageResponse<TicketSummary> list(@AuthenticationPrincipal AuthUser me,
                                            @RequestParam(required = false) TicketStatus status,
                                            @RequestParam(required = false) Priority priority,
                                            @RequestParam(required = false) String q,
                                            @RequestParam(defaultValue = "false") boolean assignedToMe,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "20") int size,
                                            @RequestParam(defaultValue = "updated") String sort) {
        Sort order = switch (sort) {
            case "newest" -> Sort.by(Sort.Direction.DESC, "createdAt");
            case "oldest" -> Sort.by(Sort.Direction.ASC, "createdAt");
            default -> Sort.by(Sort.Direction.DESC, "updatedAt");
        };
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100), order.and(Sort.by("id")));
        return ticketService.list(me, status, priority, q, assignedToMe, pageable);
    }

    @PostMapping
    public ResponseEntity<TicketDetail> create(@AuthenticationPrincipal AuthUser me,
                                               @Valid @RequestBody CreateTicketRequest request) {
        TicketDetail created = ticketService.create(me, request);
        var location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    public TicketDetail get(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ticketService.get(me, id);
    }

    @PatchMapping("/{id}/status")
    public TicketDetail changeStatus(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                     @Valid @RequestBody StatusChangeRequest request) {
        return ticketService.changeStatus(me, id, request);
    }

    @PatchMapping("/{id}/assignee")
    public TicketDetail assign(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                               @RequestBody AssignRequest request) {
        return ticketService.assign(me, id, request.assigneeId());
    }

    @PatchMapping("/{id}/priority")
    public TicketDetail changePriority(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                       @Valid @RequestBody PriorityChangeRequest request) {
        return ticketService.changePriority(me, id, request.priority());
    }

    @GetMapping("/{id}/comments")
    public List<CommentDto> comments(@AuthenticationPrincipal AuthUser me, @PathVariable Long id) {
        return ticketService.comments(me, id);
    }

    @PostMapping("/{id}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentDto addComment(@AuthenticationPrincipal AuthUser me, @PathVariable Long id,
                                 @Valid @RequestBody CommentRequest request) {
        return ticketService.addComment(me, id, request.body());
    }

    /** Dashboard numbers for agents and admins. */
    @GetMapping("/stats")
    public Stats stats(@AuthenticationPrincipal AuthUser me) {
        return ticketService.stats(me);
    }
}
