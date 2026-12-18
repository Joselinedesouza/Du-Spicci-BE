package it.duspicci.service;

import it.duspicci.entity.PasswordResetToken;
import it.duspicci.exception.ApiException;
import it.duspicci.repository.PasswordResetRepository;
import it.duspicci.repository.UserRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.*;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

@Service
public class PasswordResetService {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);
    private final UserRepository users;
    private final PasswordResetRepository tokens;
    private final PasswordEncoder encoder;
    private final PasswordResetMailService mail;
    private final String frontendUrl;
    private final SecureRandom random = new SecureRandom();

    public PasswordResetService(
            UserRepository users,
            PasswordResetRepository tokens,
            PasswordEncoder encoder,
            PasswordResetMailService mail,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl) {
        this.users = users;
        this.tokens = tokens;
        this.encoder = encoder;
        this.mail = mail;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
    }

    @Transactional
    public void requestReset(String email) {
        var account = users.findByEmail(email.trim().toLowerCase(Locale.ROOT));
        if (account.isEmpty()) {
            log.info(
                    "Recupero password: account non presente nel database corrente; nessuna email"
                        + " inviata.");
            return;
        }

        var user = users.findForUpdate(account.get().getId()).orElseThrow();
        var saved = tokens.findById(user.getId());
        var now = Instant.now();
        // Al massimo una nuova email al minuto per account.
        if (saved.isPresent() && saved.get().getRequestedAt().plusSeconds(60).isAfter(now)) {
            log.info(
                    "Recupero password: richiesta ravvicinata; attendere 60 secondi tra gli"
                        + " invii.");
            return;
        }

        var bytes = new byte[32];
        random.nextBytes(bytes);
        var token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        var reset = saved.orElseGet(PasswordResetToken::new);
        reset.setUserId(user.getId());
        reset.setTokenHash(hash(token));
        reset.setRequestedAt(now);
        reset.setExpiresAt(now.plus(Duration.ofMinutes(30)));
        tokens.saveAndFlush(reset);

        // Il frammento # non viene inviato al server né scritto negli access log.
        mail.send(user.getEmail(), frontendUrl + "/#reset-password=" + token);
        log.info(
                "Recupero password: invio completato dal servizio email; la consegna va verificata"
                    + " sul provider.");
    }

    @Transactional
    public void resetPassword(String token, String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "La password deve occupare al massimo 72 byte UTF-8.");
        }
        var tokenHash = hash(token);
        var candidate = tokens.findByTokenHash(tokenHash).orElseThrow(this::invalidLink);
        var user = users.findForUpdate(candidate.getUserId()).orElseThrow(this::invalidLink);

        // Il lock sull'utente rende il consumo sicuro anche con richieste simultanee.
        // Rileggiamo il token dopo il lock, evitando la copia presente nella cache JPA.
        var reset = tokens.findCurrentToken(user.getId());
        if (reset == null
                || !tokenHash.equals(reset.getTokenHash())
                || !reset.getExpiresAt().isAfter(Instant.now())) {
            throw invalidLink();
        }
        user.setPasswordHash(encoder.encode(password));
        user.setCredentialsVersion(user.getCredentialsVersion() + 1);
        tokens.consume(user.getId());
    }

    private String hash(String token) {
        try {
            return HexFormat.of()
                    .formatHex(
                            MessageDigest.getInstance("SHA-256")
                                    .digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private ApiException invalidLink() {
        return new ApiException(
                HttpStatus.BAD_REQUEST,
                "Il link non è valido o è scaduto. Richiedi un nuovo link di recupero.");
    }
}
