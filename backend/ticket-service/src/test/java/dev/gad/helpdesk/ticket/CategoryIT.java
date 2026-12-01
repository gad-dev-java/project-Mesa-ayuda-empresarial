package dev.gad.helpdesk.ticket;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class CategoryIT {
    @Container @ServiceConnection
    static PostgreSQLContainer database = new PostgreSQLContainer("postgres:18.7");

    @Autowired MockMvc mvc;

    @Autowired JdbcTemplate jdbc;

    @AfterEach
    void clearCategories() {
        jdbc.update("DELETE FROM category");
    }

    @Test
    void adminCreatesAndDeactivatesWithoutDeletingTheCategory() throws Exception {
        UUID id = createCategory("  Hardware  ");

        mvc.perform(get("/api/v1/categories").with(role("EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Hardware"));

        mvc.perform(
                        patch("/api/v1/categories/{id}", id)
                                .with(role("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(false));

        mvc.perform(get("/api/v1/categories").with(role("EMPLEADO")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get("/api/v1/categories?includeInactive=true").with(role("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(id.toString()))
                .andExpect(jsonPath("$[0].active").value(false));
        org.junit.jupiter.api.Assertions.assertEquals(
                1,
                jdbc.queryForObject(
                        "SELECT count(*) FROM category WHERE id = ?", Integer.class, id));

        mvc.perform(
                        patch("/api/v1/categories/{id}", id)
                                .with(role("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"active\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
    }

    @Test
    void rejectsInvalidAndDuplicateNames() throws Exception {
        createCategory("Hardware");
        mvc.perform(
                        post("/api/v1/categories")
                                .with(role("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"hardware\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_NAME"));
        mvc.perform(
                        post("/api/v1/categories")
                                .with(role("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"   \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/v1/categories")
                                .with(role("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"A\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(
                        post("/api/v1/categories")
                                .with(role("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"  A  \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_NAME"));
        mvc.perform(
                        patch("/api/v1/categories/{id}", UUID.randomUUID())
                                .with(role("ADMIN"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"active\":false}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void databaseAlsoProtectsUniqueNormalizedNames() throws Exception {
        createCategory("Hardware");
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        jdbc.update(
                                "INSERT INTO category (id, name, active) VALUES (?, ?, true)",
                                UUID.randomUUID(),
                                "hardware"));
        assertThrows(
                DataIntegrityViolationException.class,
                () ->
                        jdbc.update(
                                "INSERT INTO category (id, name, active) VALUES (?, ?, true)",
                                UUID.randomUUID(),
                                " Hardware "));
    }

    @Test
    void employeeCannotMutateOrListInactiveCategories() throws Exception {
        UUID id = createCategory("Hardware");
        mvc.perform(
                        post("/api/v1/categories")
                                .with(role("EMPLEADO"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"name\":\"Software\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(
                        patch("/api/v1/categories/{id}", id)
                                .with(role("EMPLEADO"))
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"active\":false}"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/categories?includeInactive=true").with(role("EMPLEADO")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/v1/categories")).andExpect(status().isUnauthorized());
    }

    private UUID createCategory(String name) throws Exception {
        String body =
                mvc.perform(
                                post("/api/v1/categories")
                                        .with(role("ADMIN"))
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("{\"name\":\"" + name + "\"}"))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.id"));
    }

    private static RequestPostProcessor role(String role) {
        return jwt().authorities(new SimpleGrantedAuthority("ROLE_" + role));
    }
}
