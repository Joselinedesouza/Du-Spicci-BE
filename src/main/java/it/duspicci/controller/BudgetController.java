package it.duspicci.controller;

import it.duspicci.dto.BudgetDtos.*;
import it.duspicci.security.SpicciPrincipal;
import it.duspicci.service.BudgetService;

import jakarta.validation.Valid;

import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.*;

@RestController
@RequestMapping("/api")
public class BudgetController {
    private final BudgetService service;

    public BudgetController(BudgetService service) {
        this.service = service;
    }

    @GetMapping("/budgets/{month}")
    public BudgetResponse budget(
            @AuthenticationPrincipal SpicciPrincipal user, @PathVariable String month) {
        return service.budget(user.getId(), month);
    }

    @PutMapping("/budgets/{month}")
    public BudgetResponse saveBudget(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable String month,
            @Valid @RequestBody BudgetRequest body) {
        return service.saveBudget(user.getId(), month, body);
    }

    @GetMapping("/summary")
    public SummaryResponse summary(
            @AuthenticationPrincipal SpicciPrincipal user, @RequestParam String month) {
        return service.summary(user.getId(), month);
    }

    @GetMapping("/expenses")
    public PageResponse<ExpenseResponse> expenses(
            @AuthenticationPrincipal SpicciPrincipal user,
            @RequestParam String month,
            @RequestParam(required = false) String categoryId,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.expenses(user.getId(), month, categoryId, search, page, size);
    }

    @GetMapping("/expenses/{id}")
    public ExpenseResponse expense(
            @AuthenticationPrincipal SpicciPrincipal user, @PathVariable UUID id) {
        return service.expense(user.getId(), id);
    }

    @PostMapping("/expenses")
    public ResponseEntity<ExpenseResponse> createExpense(
            @AuthenticationPrincipal SpicciPrincipal user,
            @Valid @RequestBody ExpenseRequest body) {
        var result = service.createExpense(user.getId(), body);
        return ResponseEntity.created(URI.create("/api/expenses/" + result.id())).body(result);
    }

    @PutMapping("/expenses/{id}")
    public ExpenseResponse updateExpense(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @Valid @RequestBody ExpenseRequest body) {
        return service.updateExpense(user.getId(), id, body);
    }

    @DeleteMapping("/expenses/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteExpense(
            @AuthenticationPrincipal SpicciPrincipal user,
            @PathVariable UUID id,
            @RequestParam Long version) {
        service.deleteExpense(user.getId(), id, version);
    }

    @GetMapping("/savings/balance")
    public SavingBalance balance(@AuthenticationPrincipal SpicciPrincipal user) {
        return service.savingsBalance(user.getId());
    }

    @GetMapping("/savings")
    public PageResponse<SavingResponse> savings(
            @AuthenticationPrincipal SpicciPrincipal user,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return service.savings(user.getId(), page, size);
    }

    @PostMapping("/savings")
    @ResponseStatus(HttpStatus.CREATED)
    public SavingResponse createSaving(
            @AuthenticationPrincipal SpicciPrincipal user, @Valid @RequestBody SavingRequest body) {
        return service.createSaving(user.getId(), body);
    }
}
