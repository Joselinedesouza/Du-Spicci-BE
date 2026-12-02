package it.duspicci.exception;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.core.AuthenticationException;
import java.time.DateTimeException;
import java.util.*;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(ApiException.class)
    ResponseEntity<ProblemDetail> application(ApiException e) { return problem(e.getStatus(), e.getMessage()); }
    @ExceptionHandler(AuthenticationException.class)
    ResponseEntity<ProblemDetail> authentication() { return problem(HttpStatus.UNAUTHORIZED, "Email o password non corretti."); }
    @ExceptionHandler(MethodArgumentNotValidException.class)
    ResponseEntity<ProblemDetail> validation(MethodArgumentNotValidException e) {
        var details = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, "Controlla i campi della richiesta.");
        var errors = new TreeMap<String, String>();
        e.getBindingResult().getFieldErrors().forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        details.setProperty("errors", errors);
        return ResponseEntity.badRequest().body(details);
    }
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class, DateTimeException.class})
    ResponseEntity<ProblemDetail> invalid() { return problem(HttpStatus.BAD_REQUEST, "Richiesta non valida: controlla date, importi e formato dei campi."); }
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    ResponseEntity<ProblemDetail> stale() { return problem(HttpStatus.CONFLICT, "I dati sono cambiati. Ricaricali prima di modificare."); }
    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<ProblemDetail> integrity() { return problem(HttpStatus.CONFLICT, "La richiesta è in conflitto con dati già presenti."); }
    private ResponseEntity<ProblemDetail> problem(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(ProblemDetail.forStatusAndDetail(status, message));
    }
}
