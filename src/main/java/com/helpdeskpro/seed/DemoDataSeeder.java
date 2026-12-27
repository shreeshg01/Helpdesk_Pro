package com.helpdeskpro.seed;

import com.helpdeskpro.domain.*;
import com.helpdeskpro.repository.CommentRepository;
import com.helpdeskpro.repository.TicketRepository;
import com.helpdeskpro.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;

/**
 * Fills an empty database with demo accounts and tickets so the app is explorable straight away.
 * Runs only when helpdesk.seed-demo-data=true (env SEED_DEMO_DATA) and there are no users yet.
 */
@Component
@ConditionalOnProperty(name = "helpdesk.seed-demo-data", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    public static final String DEMO_PASSWORD = "Password1!";

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository users;
    private final TicketRepository tickets;
    private final CommentRepository comments;
    private final PasswordEncoder encoder;

    public DemoDataSeeder(UserRepository users, TicketRepository tickets, CommentRepository comments,
                          PasswordEncoder encoder) {
        this.users = users;
        this.tickets = tickets;
        this.comments = comments;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (users.count() > 0) return;

        String hash = encoder.encode(DEMO_PASSWORD);
        User admin = users.save(new User("admin@helpdesk.local", "Alex Morgan", hash, Role.ADMIN));
        User priya = users.save(new User("priya@helpdesk.local", "Priya Patel", hash, Role.AGENT));
        User marco = users.save(new User("marco@helpdesk.local", "Marco Rossi", hash, Role.AGENT));
        User sam = users.save(new User("sam@example.com", "Sam Lee", hash, Role.USER));
        User jordan = users.save(new User("jordan@example.com", "Jordan Kim", hash, Role.USER));

        Instant now = Instant.now();

        Ticket t1 = ticket("Can't log in after resetting my password",
                "I reset my password this morning and got the confirmation email, but the login page still says "
                        + "'invalid credentials'. I've tried two browsers.",
                Priority.HIGH, Category.TECHNICAL, sam, hoursAgo(now, 26));
        assign(t1, priya, hoursAgo(now, 25));
        move(t1, TicketStatus.IN_PROGRESS, priya, hoursAgo(now, 25));
        say(t1, priya, "Thanks Sam. I can see two reset requests on your account. Could you try the link from the "
                + "most recent email only?", hoursAgo(now, 24));
        say(t1, sam, "Tried the newest link, same error unfortunately.", hoursAgo(now, 20));

        Ticket t2 = ticket("Charged twice for the December invoice",
                "My card was charged $49 twice on Dec 1. Invoice number INV-20431. Please refund the duplicate.",
                Priority.URGENT, Category.BILLING, jordan, hoursAgo(now, 3));

        Ticket t3 = ticket("How do I export my data to CSV?",
                "I'd like to download all my records as a spreadsheet. Is there an export option somewhere?",
                Priority.LOW, Category.GENERAL, sam, hoursAgo(now, 50));
        assign(t3, marco, hoursAgo(now, 48));
        move(t3, TicketStatus.IN_PROGRESS, marco, hoursAgo(now, 48));
        say(t3, marco, "Go to Settings → Data → Export and choose CSV. The file is emailed to you within a few minutes.",
                hoursAgo(now, 47));
        move(t3, TicketStatus.RESOLVED, marco, hoursAgo(now, 47));

        Ticket t4 = ticket("Please change my account email",
                "I've moved to a new company. Please change my login email to jordan.kim@newco.example.",
                Priority.MEDIUM, Category.ACCOUNT, jordan, hoursAgo(now, 200));
        assign(t4, priya, hoursAgo(now, 199));
        move(t4, TicketStatus.IN_PROGRESS, priya, hoursAgo(now, 199));
        say(t4, priya, "Done. Your login email is updated. You'll get a confirmation at the new address.",
                hoursAgo(now, 190));
        move(t4, TicketStatus.RESOLVED, priya, hoursAgo(now, 190));
        move(t4, TicketStatus.CLOSED, jordan, hoursAgo(now, 180));

        ticket("App crashes when uploading a PDF over 10 MB",
                "Every time I upload a large PDF the page goes white and I lose my form. Smaller files work fine.",
                Priority.HIGH, Category.TECHNICAL, jordan, hoursAgo(now, 6));

        Ticket t6 = ticket("VPN disconnects every 30 minutes",
                "Since last week the VPN drops roughly every half hour and I have to sign in again.",
                Priority.MEDIUM, Category.TECHNICAL, sam, hoursAgo(now, 30));
        assign(t6, marco, hoursAgo(now, 28));
        move(t6, TicketStatus.IN_PROGRESS, marco, hoursAgo(now, 28));
        say(t6, marco, "Looks related to the session timeout policy change. I'm checking with the network team.",
                hoursAgo(now, 27));

        ticket("Dark mode for the dashboard?",
                "Not urgent, but a dark theme would be really nice for late shifts.",
                Priority.LOW, Category.GENERAL, sam, hoursAgo(now, 72));

        Ticket t8 = ticket("Refund for cancelled subscription",
                "I cancelled within the 14-day window. When will the refund arrive?",
                Priority.MEDIUM, Category.BILLING, jordan, hoursAgo(now, 140));
        assign(t8, admin, hoursAgo(now, 139));
        move(t8, TicketStatus.IN_PROGRESS, admin, hoursAgo(now, 139));
        say(t8, admin, "Refund issued today. It usually shows on your statement in 3 to 5 business days.",
                hoursAgo(now, 120));
        move(t8, TicketStatus.RESOLVED, admin, hoursAgo(now, 120)); // old enough for the auto-close job

        log.info("Demo data created: 5 users (password '{}'), {} tickets", DEMO_PASSWORD, tickets.count());
        log.info("Demo logins: admin@helpdesk.local (admin), priya@helpdesk.local (agent), sam@example.com (user)");
    }

    private Ticket ticket(String title, String description, Priority p, Category c, User requester, Instant at) {
        Ticket t = new Ticket(title, description, p, c, requester);
        t.backdate(at, at, null);
        t = tickets.save(t);
        event(t, requester, "Ticket created", at);
        return t;
    }

    private void assign(Ticket t, User agent, Instant at) {
        t.setAssignee(agent);
        t.backdate(t.getCreatedAt(), at, null);
        event(t, agent, "Assigned to " + agent.getFullName(), at);
    }

    private void move(Ticket t, TicketStatus to, User actor, Instant at) {
        TicketStatus from = t.getStatus();
        t.moveTo(to, at);
        t.backdate(t.getCreatedAt(), at, to == TicketStatus.RESOLVED ? at : null);
        event(t, actor, "Status changed from " + label(from) + " to " + label(to), at);
    }

    private void say(Ticket t, User author, String text, Instant at) {
        Comment c = Comment.byUser(t, author, text);
        c.backdate(at);
        comments.save(c);
        t.backdate(t.getCreatedAt(), at, null);
    }

    private void event(Ticket t, User actor, String text, Instant at) {
        Comment c = Comment.event(t, actor, text);
        c.backdate(at);
        comments.save(c);
    }

    private static Instant hoursAgo(Instant now, long hours) {
        return now.minus(Duration.ofHours(hours));
    }

    private static String label(TicketStatus s) {
        return s.name().replace('_', ' ').toLowerCase();
    }
}
