package it.duspicci.controller;

import it.duspicci.dto.RecurringDtos.*;
import it.duspicci.security.SpicciPrincipal;
import it.duspicci.service.RecurringExpenseService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/recurring-expenses")
public class RecurringExpenseController {
    private final RecurringExpenseService service;

    public RecurringExpenseController(RecurringExpenseService service) {
        this.service = service;
    }

    @GetMapping
    public List<RecurringResponse> list(
            @AuthenticationPrincipal SpicciPrincipal user, @RequestParam String month) {
        return service.list(user.getId(), month);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecurringResponse create(
            @AuthenticationPrincipal SpicciPrincipal user,
            @Valid @RequestBody RecurringRequest request) {
        return service.create(user.getId(), request);
    }

    @PutMapping("/{id}")
    public RecurringResponse update(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @Valid @RequestBody RecurringRequest request) {
        return service.update(user.getId(), id, request);
    }
}
