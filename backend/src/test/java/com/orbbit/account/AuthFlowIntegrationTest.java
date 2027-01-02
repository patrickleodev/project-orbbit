package com.orbbit.account;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.orbbit.room.RoomAvatarEntity;
import com.orbbit.room.RoomAvatarRepository;
import com.orbbit.room.TableCallService;
import org.springframework.mock.web.MockMultipartFile;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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

    @Autowired
    private RoomAvatarRepository roomAvatarRepository;

    @Autowired
    private TableCallService tableCallService;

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

    @Test
    void friendsCanRequestAcceptMessageAndRemoveEachOther() throws Exception {
        RegisteredAccount alice = registerAccount("alice");
        RegisteredAccount bob = registerAccount("bob");
        RegisteredAccount charlie = registerAccount("charlie");

        mockMvc.perform(get("/api/friends"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/friends/" + bob.username() + "/requests")
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("outgoing"));
        mockMvc.perform(post("/api/friends/" + bob.username() + "/requests")
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken()))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/friends/with/" + alice.username()).session(bob.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("incoming"));
        mockMvc.perform(get("/api/friends").session(bob.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.incomingRequests[0].profile.username").value(alice.username()));
        mockMvc.perform(post("/api/messages/" + bob.username())
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken())
                        .contentType("application/json")
                        .content("{\"content\":\"Hello before accepting\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/friends/" + alice.username() + "/accept")
                        .session(bob.session())
                        .cookie(bob.csrfCookie())
                        .header(bob.csrfHeader(), bob.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("friends"));
        mockMvc.perform(get("/api/friends").session(bob.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.friends[0].username").value(alice.username()))
                .andExpect(jsonPath("$.incomingRequests").isEmpty());

        mockMvc.perform(post("/api/messages/" + bob.username())
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken())
                        .contentType("application/json")
                        .content("{\"content\":\"Hello, friend.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.senderUsername").value(alice.username()))
                .andExpect(jsonPath("$.content").value("Hello, friend."));
        mockMvc.perform(get("/api/messages/" + alice.username()).session(bob.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].content").value("Hello, friend."));

        mockMvc.perform(delete("/api/friends/" + alice.username())
                        .session(bob.session())
                        .cookie(bob.csrfCookie())
                        .header(bob.csrfHeader(), bob.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("none"));
        mockMvc.perform(get("/api/friends").session(bob.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.friends").isEmpty());

        mockMvc.perform(post("/api/friends/" + alice.username() + "/requests")
                        .session(charlie.session())
                        .cookie(charlie.csrfCookie())
                        .header(charlie.csrfHeader(), charlie.csrfToken()))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/friends/" + charlie.username() + "/decline")
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("none"));
    }

    @Test
    void seatedMembersCanShareImagesCalloutsAndSignalTableCalls() throws Exception {
        RegisteredAccount alice = registerAccount("media");
        RegisteredAccount bob = registerAccount("call");
        RegisteredAccount notSeated = registerAccount("seat");
        String aliceSessionId = UUID.randomUUID().toString();
        String bobSessionId = UUID.randomUUID().toString();
        roomAvatarRepository.save(new RoomAvatarEntity(
                aliceSessionId, UUID.randomUUID().toString(), "study-lounge", "study-reading",
                alice.username(), "Media User", "#538d78", 40, 50
        ));
        roomAvatarRepository.save(new RoomAvatarEntity(
                bobSessionId, UUID.randomUUID().toString(), "study-lounge", "study-reading",
                bob.username(), "Call User", "#6278b9", 60, 50
        ));

        byte[] png = createPng();
        mockMvc.perform(multipart("/api/rooms/study-lounge/tables/study-reading/images")
                        .file(new MockMultipartFile("image", "reference.png", "image/png", png))
                        .session(notSeated.session())
                        .cookie(notSeated.csrfCookie())
                        .header(notSeated.csrfHeader(), notSeated.csrfToken()))
                .andExpect(status().isForbidden());
        MvcResult upload = mockMvc.perform(multipart("/api/rooms/study-lounge/tables/study-reading/images")
                        .file(new MockMultipartFile("image", "reference.png", "image/png", png))
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.images[0].fileName").value("reference.png"))
                .andReturn();
        JsonNode snapshot = objectMapper.readTree(upload.getResponse().getContentAsString());
        String imageId = snapshot.path("images").get(0).path("id").asText();
        String calloutPath = "/api/rooms/study-lounge/tables/study-reading/images/" + imageId + "/callouts";

        mockMvc.perform(get("/api/rooms/study-lounge/tables/study-reading/images/" + imageId))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(png));
        mockMvc.perform(post(calloutPath)
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Blue mark\",\"description\":\"Look here\",\"x\":101,\"y\":28.2}"))
                .andExpect(status().isBadRequest());
        MvcResult callout = mockMvc.perform(post(calloutPath)
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Blue mark\",\"description\":\"Look here\",\"x\":73.5,\"y\":28.2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images[0].callouts[0].x").value(73.5))
                .andExpect(jsonPath("$.images[0].callouts[0].y").value(28.2))
                .andReturn();
        String calloutId = objectMapper.readTree(callout.getResponse().getContentAsString())
                .path("images").get(0).path("callouts").get(0).path("id").asText();
        mockMvc.perform(delete(calloutPath + "/" + calloutId)
                        .session(alice.session())
                        .cookie(alice.csrfCookie())
                        .header(alice.csrfHeader(), alice.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.images[0].callouts").isEmpty());

        String aliceParticipantId = UUID.randomUUID().toString();
        String bobParticipantId = UUID.randomUUID().toString();
        tableCallService.join(aliceSessionId, "study-lounge", "study-reading", aliceParticipantId);
        tableCallService.join(bobSessionId, "study-lounge", "study-reading", bobParticipantId);
        tableCallService.signal(aliceSessionId, "study-lounge", "study-reading",
                new TableCallService.CallSignalCommand(
                        "description", bobParticipantId, "offer", "v=0\r\n", null, null, null
                ));
        tableCallService.leave(aliceSessionId, "study-lounge", "study-reading");
        tableCallService.leaveAll(bobSessionId);
    }

    private RegisteredAccount registerAccount(String prefix) throws Exception {
        String username = prefix + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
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
                                username, prefix + " Test", "secureTestPass123"
                        ))))
                .andExpect(status().isCreated())
                .andReturn();
        return new RegisteredAccount(
                username,
                (MockHttpSession) registration.getRequest().getSession(false),
                csrfCookie,
                csrfHeader,
                csrfValue
        );
    }

    private byte[] createPng() throws IOException {
        BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }

    private record RegisterPayload(String username, String displayName, String password) {
    }

    private record RegisteredAccount(
            String username,
            MockHttpSession session,
            Cookie csrfCookie,
            String csrfHeader,
            String csrfToken
    ) {
    }
}
