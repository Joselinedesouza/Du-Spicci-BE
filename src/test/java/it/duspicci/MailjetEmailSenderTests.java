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
import java.time.Duration;

class MailjetEmailSenderTests {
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
