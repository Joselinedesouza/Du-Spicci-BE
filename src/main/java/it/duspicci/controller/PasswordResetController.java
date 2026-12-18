package it.duspicci.controller;

import it.duspicci.dto.PasswordResetDtos.*;
import it.duspicci.exception.ApiException;
import it.duspicci.exception.EmailDeliveryException;
import it.duspicci.service.PasswordResetService;

import jakarta.validation.Valid;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;

@RestController
@RequestMapping("/api/auth")
public class PasswordResetController {
    private static final Logger log = LoggerFactory.getLogger(PasswordResetController.class);
    private final PasswordResetService service;
    private final Executor executor;

    public PasswordResetController(
            PasswordResetService service, @Qualifier("passwordResetExecutor") Executor executor) {
        this.service = service;
        this.executor = executor;
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public MessageResponse forgot(@Valid @RequestBody ForgotPasswordRequest body) {
        try {
            executor.execute(
                    () -> {
                        try {
                            service.requestReset(body.email());
                        } catch (EmailDeliveryException exception) {
                            // Questa eccezione contiene solo codici sicuri, mai chiavi o indirizzi.
                            log.error("Recupero password: {}", exception.getMessage());
                        } catch (Exception exception) {
                            // Le eccezioni SMTP possono contenere dati sensibili: non le stampiamo.
                            log.error(
                                    "Recupero password: errore interno di tipo {}. Nessun dettaglio"
                                        + " privato registrato.",
                                    exception.getClass().getSimpleName());
                        }
                    });
        } catch (RejectedExecutionException exception) {
            throw new ApiException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Troppe richieste di recupero. Riprova tra qualche minuto.");
        }
        return new MessageResponse(
                "Se l'indirizzo è registrato, riceverai un link per cambiare la password.");
    }

    @PostMapping("/reset-password")
    public MessageResponse reset(@Valid @RequestBody ResetPasswordRequest body) {
        service.resetPassword(body.token(), body.password());
        return new MessageResponse("Password aggiornata. Ora puoi accedere con la nuova password.");
    }
}
