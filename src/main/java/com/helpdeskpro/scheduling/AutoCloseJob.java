package com.helpdeskpro.scheduling;

import com.helpdeskpro.config.HelpdeskProperties;
import com.helpdeskpro.service.TicketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;

/**
 * Housekeeping: a ticket that stays RESOLVED for longer than helpdesk.auto-close.after
 * (default 3 days) without the requester reopening it is closed automatically.
 */
@Component
public class AutoCloseJob {

    private static final Logger log = LoggerFactory.getLogger(AutoCloseJob.class);

    private final TicketService ticketService;
    private final HelpdeskProperties props;

    public AutoCloseJob(TicketService ticketService, HelpdeskProperties props) {
        this.ticketService = ticketService;
        this.props = props;
    }

    @Scheduled(cron = "${helpdesk.auto-close.cron:0 0 * * * *}")
    public void run() {
        Instant cutoff = Instant.now().minus(props.autoClose().after());
        int closed = ticketService.autoCloseResolvedBefore(cutoff);
        if (closed > 0) {
            log.info("Auto-close job closed {} ticket(s) resolved before {}", closed, cutoff);
        } else {
            log.debug("Auto-close job: nothing to close");
        }
    }
}
