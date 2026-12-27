package com.helpdeskpro.repository;

import com.helpdeskpro.domain.Priority;
import com.helpdeskpro.domain.Ticket;
import com.helpdeskpro.domain.TicketStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long>, JpaSpecificationExecutor<Ticket> {

    /** Fetch requester and assignee in the same query to avoid the N+1 problem on the list page. */
    @Override
    @EntityGraph(attributePaths = {"createdBy", "assignee"})
    Page<Ticket> findAll(Specification<Ticket> spec, Pageable pageable);

    @EntityGraph(attributePaths = {"createdBy", "assignee"})
    Optional<Ticket> findWithPeopleById(Long id);

    @Query("select t.status, count(t) from Ticket t group by t.status")
    List<Object[]> countByStatus();

    long countByStatusAndAssigneeIsNull(TicketStatus status);

    long countByPriorityAndStatusIn(Priority priority, Collection<TicketStatus> statuses);

    long countByAssigneeIdAndStatusIn(Long assigneeId, Collection<TicketStatus> statuses);

    List<Ticket> findByStatusAndResolvedAtBefore(TicketStatus status, Instant cutoff);
}
