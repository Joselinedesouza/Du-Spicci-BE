package it.duspicci;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import it.duspicci.repository.PasswordResetRepository;
import it.duspicci.repository.UserRepository;
import it.duspicci.service.PasswordResetMailService;
import it.duspicci.service.PasswordResetService;

import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.*;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.*;

@SpringBootTest
class PasswordRecoveryIntegrationTests {
    @Autowired WebApplicationContext context;
    @Autowired ObjectMapper json;
    @Autowired PasswordResetService service;
    @Autowired PasswordResetRepository tokens;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    @MockitoBean PasswordResetMailService mail;

    @Autowired
    @Qualifier("passwordResetExecutor")
    Executor executor;

    MockMvc mvc;
    String email;
    UUID userId;
    static final String OLD_PASSWORD = "Password-iniziale-2026!";
    static final String NEW_PASSWORD = "Password-nuova-2026!";

    @BeforeEach
    void setup() throws Exception {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        email = "recupero-" + UUID.randomUUID() + "@example.test";
        var registration =
                postJson(
                        "/api/auth/register",
                        Map.of(
                                "email",
                                email,
                                "password",
                                OLD_PASSWORD,
                                "displayName",
                                "Prova recupero"),
                        201);
        userId =
                UUID.fromString(
                        json.readTree(registration.getResponse().getContentAsString())
                                .get("id")
                                .asText());
    }

    MvcResult postJson(String path, Object body, int expected) throws Exception {
        var result =
                mvc.perform(
                                post(path)
                                        .with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(json.writeValueAsString(body)))
                        .andReturn();
        assertEquals(
                expected,
                result.getResponse().getStatus(),
                result.getResponse().getContentAsString());
        return result;
    }

    String issueLink() {
        clearInvocations(mail);
        service.requestReset(email);
        var link = ArgumentCaptor.forClass(String.class);
        verify(mail).send(eq(email), link.capture());
        return link.getValue().split("#reset-password=")[1];
    }

    void reset(String token, String password, int expected) throws Exception {
        postJson(
                "/api/auth/reset-password", Map.of("token", token, "password", password), expected);
    }

    @Test
    void requestIsAnonymousGenericThrottledAndStoresOnlyHash() throws Exception {
        var unknown =
                postJson(
                        "/api/auth/forgot-password",
                        Map.of("email", "assente-" + UUID.randomUUID() + "@example.test"),
                        202);
        var known =
                postJson(
                        "/api/auth/forgot-password",
                        Map.of("email", email.toUpperCase(Locale.ROOT)),
                        202);
        assertEquals(
                unknown.getResponse().getContentAsString(),
                known.getResponse().getContentAsString());
        var link = ArgumentCaptor.forClass(String.class);
        verify(mail, timeout(5000)).send(eq(email), link.capture());
        CompletableFuture.runAsync(() -> {}, executor).get(5, TimeUnit.SECONDS);
        var token = link.getValue().split("#reset-password=")[1];
        assertTrue(token.matches("[A-Za-z0-9_-]{43}"));
        var stored = tokens.findById(userId).orElseThrow();
        assertNotEquals(token, stored.getTokenHash());
        assertEquals(64, stored.getTokenHash().length());
        assertTrue(stored.getExpiresAt().isAfter(Instant.now().plusSeconds(1700)));
        service.requestReset(email);
        verify(mail, times(1)).send(anyString(), anyString());
        assertEquals(
                403,
                mvc.perform(
                                post("/api/auth/forgot-password")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(json.writeValueAsString(Map.of("email", email))))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        assertEquals(
                403,
                mvc.perform(
                                post("/api/auth/reset-password")
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(
                                                json.writeValueAsString(
                                                        Map.of(
                                                                "token",
                                                                token,
                                                                "password",
                                                                NEW_PASSWORD))))
                        .andReturn()
                        .getResponse()
                        .getStatus());
    }

    @Test
    void resetChangesPasswordConsumesLinkAndRevokesAllPreviousSessions() throws Exception {
        var firstSession = login(OLD_PASSWORD);
        var secondSession = login(OLD_PASSWORD);
        var token = issueLink();
        reset(token, "breve", 400);
        reset(token, "à".repeat(40), 400);
        reset(token, NEW_PASSWORD, 200);
        assertNull(tokens.findById(userId).orElseThrow().getTokenHash());
        assertTrue(
                encoder.matches(
                        NEW_PASSWORD, users.findById(userId).orElseThrow().getPasswordHash()));
        reset(token, "Un-altra-password-2026!", 400);
        postJson("/api/auth/login", Map.of("email", email, "password", OLD_PASSWORD), 401);
        assertEquals(
                401,
                mvc.perform(get("/api/auth/me").session(firstSession))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        assertEquals(
                401,
                mvc.perform(get("/api/auth/me").session(secondSession))
                        .andReturn()
                        .getResponse()
                        .getStatus());
        var newSession = login(NEW_PASSWORD);
        assertEquals(
                200,
                mvc.perform(get("/api/auth/me").session(newSession))
                        .andReturn()
                        .getResponse()
                        .getStatus());
    }

    MockHttpSession login(String password) throws Exception {
        return (MockHttpSession)
                postJson("/api/auth/login", Map.of("email", email, "password", password), 200)
                        .getRequest()
                        .getSession(false);
    }

    @Test
    void expiredMalformedAndUnknownLinksDoNotChangePassword() throws Exception {
        var token = issueLink();
        var stored = tokens.findById(userId).orElseThrow();
        stored.setExpiresAt(Instant.now().minusSeconds(1));
        tokens.saveAndFlush(stored);
        reset(token, NEW_PASSWORD, 400);
        reset("non-valido", NEW_PASSWORD, 400);
        reset("x".repeat(43), NEW_PASSWORD, 400);
        assertTrue(
                encoder.matches(
                        OLD_PASSWORD, users.findById(userId).orElseThrow().getPasswordHash()));
    }

    @Test
    void newerRequestReplacesTheOlderLink() throws Exception {
        var oldToken = issueLink();
        var stored = tokens.findById(userId).orElseThrow();
        stored.setRequestedAt(Instant.now().minusSeconds(120));
        tokens.saveAndFlush(stored);
        var newToken = issueLink();
        assertNotEquals(oldToken, newToken);
        reset(oldToken, NEW_PASSWORD, 400);
        reset(newToken, NEW_PASSWORD, 200);
    }

    @Test
    void simultaneousResetsConsumeTheLinkOnlyOnce() throws Exception {
        var token = issueLink();
        var start = new CountDownLatch(1);
        try (var workers = Executors.newFixedThreadPool(2)) {
            Callable<Integer> operation =
                    () -> {
                        start.await();
                        return mvc.perform(
                                        post("/api/auth/reset-password")
                                                .with(csrf())
                                                .contentType(MediaType.APPLICATION_JSON)
                                                .content(
                                                        json.writeValueAsString(
                                                                Map.of(
                                                                        "token",
                                                                        token,
                                                                        "password",
                                                                        NEW_PASSWORD))))
                                .andReturn()
                                .getResponse()
                                .getStatus();
                    };
            var first = workers.submit(operation);
            var second = workers.submit(operation);
            start.countDown();
            var statuses =
                    new ArrayList<>(
                            List.of(
                                    first.get(15, TimeUnit.SECONDS),
                                    second.get(15, TimeUnit.SECONDS)));
            Collections.sort(statuses);
            assertEquals(List.of(200, 400), statuses);
        }
        assertEquals(1, users.findById(userId).orElseThrow().getCredentialsVersion());
    }

    @Test
    void failedDeliveryRollsBackTheReplacementToken() {
        var oldToken = issueLink();
        var stored = tokens.findById(userId).orElseThrow();
        stored.setRequestedAt(Instant.now().minusSeconds(120));
        tokens.saveAndFlush(stored);
        var oldHash = stored.getTokenHash();
        doThrow(new IllegalStateException("Invio non disponibile"))
                .when(mail)
                .send(anyString(), anyString());
        assertThrows(IllegalStateException.class, () -> service.requestReset(email));
        assertEquals(oldHash, tokens.findById(userId).orElseThrow().getTokenHash());
        assertNotNull(oldToken);
    }
}
