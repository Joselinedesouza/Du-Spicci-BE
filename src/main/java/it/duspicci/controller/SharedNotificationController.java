package it.duspicci.controller;

import it.duspicci.security.SpicciPrincipal;
import it.duspicci.service.SharedNotificationService;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/shared/notifications")
public class SharedNotificationController {
    public record ReadRequest(@NotNull @PositiveOrZero Long throughId) {}

    private final SharedNotificationService service;

    public SharedNotificationController(SharedNotificationService service) {
        this.service = service;
    }

    @GetMapping
    public SharedNotificationService.Inbox inbox(@AuthenticationPrincipal SpicciPrincipal user) {
        return service.inbox(user.getId());
    }

    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void read(
            @AuthenticationPrincipal SpicciPrincipal user, @Valid @RequestBody ReadRequest body) {
        service.markRead(user.getId(), body.throughId());
    }
}
