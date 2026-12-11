package it.duspicci.service;

import org.springframework.beans.factory.annotation.*;
import org.springframework.stereotype.Service;

import tools.jackson.databind.ObjectMapper;

import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/** Invio su HTTPS: funziona anche dove le porte SMTP sono bloccate. */
@Service
public class MailjetEmailSender {
    private final HttpClient client;
    private final ObjectMapper json;
    private final String apiKey;
    private final String secretKey;

    @Autowired
    public MailjetEmailSender(
            ObjectMapper json,
            @Value("${MAILJET_API_KEY:}") String apiKey,
            @Value("${MAILJET_SECRET_KEY:}") String secretKey) {
        this(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build(),
                json,
                apiKey,
                secretKey);
    }

    public MailjetEmailSender(
            HttpClient client, ObjectMapper json, String apiKey, String secretKey) {
        this.client = client;
        this.json = json;
        this.apiKey = apiKey;
        this.secretKey = secretKey;
    }

    public boolean configured() {
        return !apiKey.isBlank() && !secretKey.isBlank();
    }

    public void send(String from, String recipient, String subject, String text) {
        if (!configured())
            throw new IllegalStateException(
                    "Configura le chiavi Mailjet per il recupero password online.");
        var message =
                Map.of(
                        "From",
                        Map.of("Email", from, "Name", "DU' SPICCI"),
                        "To",
                        List.of(Map.of("Email", recipient)),
                        "Subject",
                        subject,
                        "TextPart",
                        text);
        String credentials =
                Base64.getEncoder()
                        .encodeToString(
                                (apiKey + ":" + secretKey).getBytes(StandardCharsets.UTF_8));
        var request =
                HttpRequest.newBuilder(URI.create("https://api.mailjet.com/v3.1/send"))
                        .timeout(Duration.ofSeconds(10))
                        .header("Authorization", "Basic " + credentials)
                        .header("Content-Type", "application/json")
                        .POST(
                                HttpRequest.BodyPublishers.ofString(
                                        json.writeValueAsString(
                                                Map.of("Messages", List.of(message)))))
                        .build();
        try {
            var response = client.send(request, HttpResponse.BodyHandlers.ofString());
            if (response.statusCode() != 200)
                throw new IllegalStateException("Invio email non riuscito.");
            var messages = json.readTree(response.body()).path("Messages");
            if (!messages.isArray()
                    || messages.size() != 1
                    || !"success".equals(messages.get(0).path("Status").asText())) {
                throw new IllegalStateException("Il servizio email non ha accettato il messaggio.");
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Invio email interrotto.");
        } catch (java.io.IOException exception) {
            throw new IllegalStateException("Servizio email non raggiungibile.");
        }
    }
}
