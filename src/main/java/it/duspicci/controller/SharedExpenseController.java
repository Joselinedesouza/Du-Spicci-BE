package it.duspicci.controller;

import it.duspicci.dto.BudgetDtos.PageResponse;
import it.duspicci.dto.SharedDtos.*;
import it.duspicci.security.SpicciPrincipal;
import it.duspicci.service.SharedExpenseService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/shared")
public class SharedExpenseController {
    private final SharedExpenseService service;

    public SharedExpenseController(SharedExpenseService service) {
        this.service = service;
    }

    @GetMapping("/connections")
    public List<ConnectionResponse> connections(@AuthenticationPrincipal SpicciPrincipal user) {
        return service.connections(user.getId());
    }

    @PostMapping("/connections")
    @ResponseStatus(HttpStatus.CREATED)
    public ConnectionResponse invite(
            @AuthenticationPrincipal SpicciPrincipal user, @Valid @RequestBody InviteRequest body) {
        return service.invite(user.getId(), body);
    }

    @PostMapping("/connections/{id}/respond")
    public ConnectionResponse respond(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @Valid @RequestBody RespondRequest body) {
        return service.respond(user.getId(), id, body);
    }

    @DeleteMapping("/connections/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @RequestParam Long version) {
        service.cancel(user.getId(), id, version);
    }

    @GetMapping("/connections/{id}/entries")
    public PageResponse<EntryResponse> entries(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.ledger(user.getId(), id, page, size);
    }

    @GetMapping("/connections/{id}/balance")
    public BalanceResponse balance(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @RequestParam String month) {
        return service.balance(user.getId(), id, month);
    }

    @PostMapping("/connections/{id}/expenses")
    @ResponseStatus(HttpStatus.CREATED)
    public EntryResponse create(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @Valid @RequestBody ExpenseRequest body) {
        return service.createExpense(user.getId(), id, body);
    }

    @PutMapping("/connections/{connectionId}/expenses/{id}")
    public EntryResponse update(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID connectionId,
            @PathVariable UUID id,
            @Valid @RequestBody ExpenseRequest body) {
        return service.updateExpense(user.getId(), connectionId, id, body);
    }

    @PostMapping("/connections/{id}/settlements")
    @ResponseStatus(HttpStatus.CREATED)
    public EntryResponse settle(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @Valid @RequestBody SettlementRequest body) {
        return service.settle(user.getId(), id, body);
    }

    @DeleteMapping("/connections/{connectionId}/entries/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID connectionId,
            @PathVariable UUID id,
            @RequestParam Long version) {
        service.delete(user.getId(), connectionId, id, version);
    }
}
