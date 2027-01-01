package com.orbbit.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class AuthFlowIntegrationTest {
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:17-alpine");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void registrationCreatesSessionAndAllowsProfileReadAndUpdate() throws Exception {
        String username = "test" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode csrf = objectMapper.readTree(csrfResult.getResponse().getContentAsString());
        Cookie csrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        String csrfHeader = csrf.get("headerName").asText();
        String csrfValue = csrf.get("token").asText();

        MvcResult registration = mockMvc.perform(post("/api/auth/register")
                        .cookie(csrfCookie)
                        .header(csrfHeader, csrfValue)
                        .contentType("application/json")
                        .content(objectMapper.writeValueAsString(new RegisterPayload(
                                username, "Test User", "secureTestPass123"
                        ))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.username").value(username))
                .andReturn();
        MockHttpSession session = (MockHttpSession) registration.getRequest().getSession(false);

        mockMvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value(username));
        mockMvc.perform(get("/api/profiles/" + username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Test User"));
        mockMvc.perform(patch("/api/profiles/me")
                        .session(session)
                        .cookie(csrfCookie)
                        .header(csrfHeader, csrfValue)
                        .contentType("application/json")
                        .content("{\"displayName\":\"Updated User\",\"bio\":\"A short bio\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Updated User"))
                .andExpect(jsonPath("$.bio").value("A short bio"));
        mockMvc.perform(get("/api/profiles/" + username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bio").value("A short bio"));
        mockMvc.perform(get("/api/rooms/study-lounge/tables/study-reading/messages"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray());
        mockMvc.perform(get("/api/rooms/study-lounge/tables/missing-table/messages"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/auth/login")
                        .cookie(csrfCookie)
                        .header(csrfHeader, csrfValue)
                        .contentType("application/json")
                        .content("{\"username\":\"" + username + "\",\"password\":\"wrongPass123\"}"))
                .andExpect(status().isUnauthorized());
    }

    private record RegisterPayload(String username, String displayName, String password) {
    }
}
