package com.helpdeskpro;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.security.servlet.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * HelpDesk Pro: a support-ticket system.
 * Users raise tickets, agents work them through OPEN → IN_PROGRESS → RESOLVED → CLOSED,
 * admins manage roles. Login is stateless JWT; the frontend lives in src/main/resources/static.
 */
// We authenticate with our own JWT filter, so Spring Boot's default in-memory user is not needed.
@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@ConfigurationPropertiesScan
@EnableScheduling
public class HelpDeskProApplication {

    public static void main(String[] args) {
        SpringApplication.run(HelpDeskProApplication.class, args);
    }
}
