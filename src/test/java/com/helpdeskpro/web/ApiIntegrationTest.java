package com.helpdeskpro.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.helpdeskpro.domain.Role;
import com.helpdeskpro.domain.User;
import com.helpdeskpro.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Full-stack tests: HTTP → security → controller → service → H2 database. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    @Test
    void apiRequiresLogin() throws Exception {
        mvc.perform(get("/api/tickets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Please log in first."));
    }

    @Test
    void healthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }

    @Test
    void fullTicketJourney() throws Exception {
        String userToken = register(unique("user"), "Test User");
        String agentToken = loginAs(staff(Role.AGENT));

        // user raises a ticket
        String body = """
                {"title":"Printer on fire","description":"Smoke everywhere","priority":"URGENT","category":"TECHNICAL"}
                """;
        JsonNode created = read(mvc.perform(post("/api/tickets").header("Authorization", bearer(userToken))
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn().getResponse().getContentAsString());
        long id = created.get("id").asLong();

        // user may not resolve it
        mvc.perform(patch("/api/tickets/{id}/status", id).header("Authorization", bearer(userToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isForbidden());

        // agent starts work and is auto-assigned
        mvc.perform(patch("/api/tickets/{id}/status", id).header("Authorization", bearer(agentToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"IN_PROGRESS\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.assignee").exists());

        // agent comments, then resolves
        mvc.perform(post("/api/tickets/{id}/comments", id).header("Authorization", bearer(agentToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"body\":\"Extinguisher deployed\"}"))
                .andExpect(status().isCreated());
        mvc.perform(patch("/api/tickets/{id}/status", id).header("Authorization", bearer(agentToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"RESOLVED\"}"))
                .andExpect(status().isOk());

        // jumping from RESOLVED back to OPEN is not a legal move
        mvc.perform(patch("/api/tickets/{id}/status", id).header("Authorization", bearer(agentToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"OPEN\"}"))
                .andExpect(status().isConflict());

        // requester confirms and closes it
        mvc.perform(patch("/api/tickets/{id}/status", id).header("Authorization", bearer(userToken))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CLOSED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"));

        // thread shows the history
        mvc.perform(get("/api/tickets/{id}/comments", id).header("Authorization", bearer(userToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(6));
    }

    @Test
    void usersOnlySeeTheirOwnTickets() throws Exception {
        String alice = register(unique("alice"), "Alice");
        String bob = register(unique("bob"), "Bob");
        JsonNode t = read(mvc.perform(post("/api/tickets").header("Authorization", bearer(alice))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Mine\",\"description\":\"x\",\"priority\":\"LOW\",\"category\":\"GENERAL\"}"))
                .andReturn().getResponse().getContentAsString());

        mvc.perform(get("/api/tickets/{id}", t.get("id").asLong()).header("Authorization", bearer(bob)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/tickets").header("Authorization", bearer(bob)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    @Test
    void validationErrorsListTheFields() throws Exception {
        String token = register(unique("val"), "Val");
        mvc.perform(post("/api/tickets").header("Authorization", bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.title").exists())
                .andExpect(jsonPath("$.errors.priority").exists());
    }

    @Test
    void onlyAdminsManageUsers() throws Exception {
        String userToken = register(unique("plain"), "Plain");
        mvc.perform(get("/api/users").header("Authorization", bearer(userToken))).andExpect(status().isForbidden());

        String adminToken = loginAs(staff(Role.ADMIN));
        mvc.perform(get("/api/users").header("Authorization", bearer(adminToken))).andExpect(status().isOk());
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        String email = unique("pw");
        register(email, "Pw");
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"not-the-password\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void duplicateEmailIsAConflict() throws Exception {
        String email = unique("dup");
        register(email, "Dup");
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(email, "Dup")))
                .andExpect(status().isConflict());
    }

    // ----- helpers -----

    private String register(String email, String name) throws Exception {
        String res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(registerJson(email, name)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return read(res).get("token").asText();
    }

    private String staff(Role role) {
        String email = unique(role.name().toLowerCase());
        users.save(new User(email, role.name() + " person", encoder.encode("Password1!"), role));
        return email;
    }

    private String loginAs(String email) throws Exception {
        String res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Password1!\"}"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return read(res).get("token").asText();
    }

    private static String registerJson(String email, String name) {
        return "{\"email\":\"" + email + "\",\"fullName\":\"" + name + "\",\"password\":\"Password1!\"}";
    }

    private static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@test.local";
    }

    private static String bearer(String token) { return "Bearer " + token; }

    private JsonNode read(String s) throws Exception { return json.readTree(s); }
}
