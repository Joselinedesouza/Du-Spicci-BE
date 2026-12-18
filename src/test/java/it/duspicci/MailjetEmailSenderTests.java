package it.duspicci;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import it.duspicci.service.MailjetEmailSender;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

class MailjetEmailSenderTests {
    @Test
    @SuppressWarnings("unchecked")
    void reportsSafeErrorCodesAndNeverLogsPrivateProviderMessages() throws Exception {
        var client = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        doReturn(response)
                .when(client)
                .send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        var sender =
                new MailjetEmailSender(client, new ObjectMapper(), " test-key\n", " test-secret ");
        when(response.statusCode()).thenReturn(200);
        when(response.body())
                .thenReturn(
                        """
{"Messages":[{"Status":"error","Errors":[{
"ErrorCode":"mj-0003", "ErrorMessage":"private@example.test test-secret secret-reset-token"
}]}]}
""");
        var failure =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                sender.send(
                                        " sender@example.test ",
                                        "recipient@example.test",
                                        "Recupero",
                                        "Test"));
        assertEquals("MAILJET_RICHIESTA_RIFIUTATA HTTP=200 codice=mj-0003", failure.getMessage());
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertEquals(
                "Basic "
                        + Base64.getEncoder()
                                .encodeToString(
                                        "test-key:test-secret".getBytes(StandardCharsets.UTF_8)),
                request.getValue().headers().firstValue("Authorization").orElseThrow());

        when(response.statusCode()).thenReturn(403);
        assertTrue(
                assertThrows(
                                IllegalStateException.class,
                                () ->
                                        sender.send(
                                                "sender@example.test",
                                                "recipient@example.test",
                                                "Recupero",
                                                "Test"))
                        .getMessage()
                        .contains("ACCESSO_MAILJET_NEGATO HTTP=403"));
        when(response.statusCode()).thenReturn(429);
        assertTrue(
                assertThrows(
                                IllegalStateException.class,
                                () ->
                                        sender.send(
                                                "sender@example.test",
                                                "recipient@example.test",
                                                "Recupero",
                                                "Test"))
                        .getMessage()
                        .contains("LIMITE_MAILJET_RAGGIUNTO HTTP=429"));
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("private@example.test invalid json test-secret");
        assertEquals(
                "MAILJET_RISPOSTA_NON_VALIDA",
                assertThrows(
                                IllegalStateException.class,
                                () ->
                                        sender.send(
                                                "sender@example.test",
                                                "recipient@example.test",
                                                "Recupero",
                                                "Test"))
                        .getMessage());
    }

    @Test
    void rejectsUnsafeProviderCodesInDiagnostics() {
        var error =
                new it.duspicci.exception.EmailDeliveryException(
                        it.duspicci.exception.EmailDeliveryException.Reason.RICHIESTA_RIFIUTATA,
                        200,
                        "private@example.test\nsecret");
        assertEquals("MAILJET_RICHIESTA_RIFIUTATA HTTP=200", error.getMessage());
    }

    @Test
    @SuppressWarnings("unchecked")
    void acceptsOnlyAConfirmedSuccessOverHttps() throws Exception {
        var client = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        doReturn(response)
                .when(client)
                .send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        when(response.statusCode()).thenReturn(200);
        when(response.body()).thenReturn("{\"Messages\":[{\"Status\":\"success\"}]}");
        var sender = new MailjetEmailSender(client, new ObjectMapper(), "test-key", "test-secret");
        sender.send("sender@example.test", "recipient@example.test", "Recupero", "Link di prova");
        var request = ArgumentCaptor.forClass(HttpRequest.class);
        verify(client).send(request.capture(), any(HttpResponse.BodyHandler.class));
        assertEquals(URI.create("https://api.mailjet.com/v3.1/send"), request.getValue().uri());
        assertEquals(Duration.ofSeconds(10), request.getValue().timeout().orElseThrow());
        assertTrue(
                request.getValue()
                        .headers()
                        .firstValue("Authorization")
                        .orElseThrow()
                        .startsWith("Basic "));
        when(response.body()).thenReturn("{\"Messages\":[{\"Status\":\"error\"}]}");
        assertThrows(
                IllegalStateException.class,
                () ->
                        sender.send(
                                "sender@example.test",
                                "recipient@example.test",
                                "Recupero",
                                "Link di prova"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsFailedDeliveryAndMissingCredentialsWithoutExposingTheResponse() throws Exception {
        var client = mock(HttpClient.class);
        HttpResponse<String> response = mock(HttpResponse.class);
        doReturn(response)
                .when(client)
                .send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
        when(response.statusCode()).thenReturn(401);
        var sender = new MailjetEmailSender(client, new ObjectMapper(), "test-key", "test-secret");
        var failure =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                sender.send(
                                        "sender@example.test",
                                        "recipient@example.test",
                                        "Recupero",
                                        "Link di prova"));
        assertFalse(failure.getMessage().contains("test-secret"));
        assertTrue(failure.getMessage().contains("CHIAVI_RIFIUTATE HTTP=401"));
        var unconfigured = new MailjetEmailSender(client, new ObjectMapper(), "", "");
        assertFalse(unconfigured.configured());
        assertThrows(
                IllegalStateException.class,
                () ->
                        unconfigured.send(
                                "sender@example.test",
                                "recipient@example.test",
                                "Recupero",
                                "Link di prova"));
        verify(client, times(1)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }
}
