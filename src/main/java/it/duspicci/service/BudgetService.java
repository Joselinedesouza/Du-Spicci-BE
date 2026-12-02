package it.duspicci.service;

import it.duspicci.dto.BudgetDtos.*;
import it.duspicci.entity.*;
import it.duspicci.exception.ApiException;
import it.duspicci.repository.*;

import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class BudgetService {
    private final UserRepository users;
    private final CategoryRepository categories;
    private final BudgetRepository budgets;
    private final ExpenseRepository expenses;
    private final SavingRepository savings;
    private final BudgetDefaultRepository defaults;
    private final RecurringExpenseService recurring;
    private final SharedEntryRepository sharedEntries;

    public BudgetService(
            UserRepository users,
            CategoryRepository categories,
            BudgetRepository budgets,
            ExpenseRepository expenses,
            SavingRepository savings,
            BudgetDefaultRepository defaults,
            RecurringExpenseService recurring,
            SharedEntryRepository sharedEntries) {
        this.users = users;
        this.categories = categories;
        this.budgets = budgets;
        this.expenses = expenses;
        this.savings = savings;
        this.defaults = defaults;
        this.recurring = recurring;
        this.sharedEntries = sharedEntries;
    }

    public BudgetResponse budget(UUID userId, String month) {
        parseMonth(month);
        MonthlyBudget selected = budgets.findByUserIdAndMonth(userId, month).orElse(null);
        BudgetDefault usual =
                defaults.findFirstByUserIdAndStartMonthLessThanEqualOrderByStartMonthDesc(
                                userId, month)
                        .orElse(null);

        long amount = 0;
        Map<String, Long> limits = Map.of();

        if (selected != null) {
            amount = selected.getAmountCents();
            limits = selected.getLimits();
        } else if (usual != null) {
            amount = usual.getAmountCents();
            limits = usual.getLimits();
        }

        return new BudgetResponse(
                month,
                amount,
                Map.copyOf(limits),
                selected == null ? null : selected.getVersion(),
                selected == null && usual != null,
                usual == null ? null : usual.getStartMonth(),
                usual == null ? null : usual.getVersion());
    }

    @Transactional
    public BudgetResponse saveBudget(UUID userId, String month, BudgetRequest body) {
        parseMonth(month);
        lock(userId);
        var ids =
                categories.findByUserIdOrderByDisplayOrderAscIdAsc(userId).stream()
                        .map(Category::getId)
                        .collect(Collectors.toSet());
        if (!ids.containsAll(body.limits().keySet()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Categoria non valida nei limiti.");
        var found = budgets.findByUserIdAndMonth(userId, month);
        var budget = found.orElseGet(MonthlyBudget::new);
        if (found.isPresent()) checkVersion(budget.getVersion(), body.version());
        else if (body.version() != null)
            throw new ApiException(
                    HttpStatus.CONFLICT, "Il budget non esiste più: ricarica i dati.");
        budget.setUserId(userId);
        budget.setMonth(month);
        budget.setAmountCents(body.amountCents());
        budget.getLimits().clear();
        budget.getLimits().putAll(body.limits());
        if (Boolean.TRUE.equals(body.applyToFutureMonths())) {
            saveDefault(userId, month, body);
        }
        budgets.saveAndFlush(budget);
        return budget(userId, month);
    }

    private void saveDefault(UUID userId, String month, BudgetRequest request) {
        BudgetDefault previous =
                defaults.findFirstByUserIdAndStartMonthLessThanEqualOrderByStartMonthDesc(
                                userId, month)
                        .orElse(null);
        String expectedMonth = previous == null ? null : previous.getStartMonth();
        Long expectedVersion = previous == null ? null : previous.getVersion();

        if (!Objects.equals(expectedMonth, request.defaultStartMonth())
                || !Objects.equals(expectedVersion, request.defaultVersion())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Il budget abituale è cambiato. Ricarica i dati e riprova.");
        }

        // I mesi personalizzati restano invariati; cambiamo soltanto la base da questo mese in poi.
        defaults.deleteByUserIdAndStartMonthGreaterThan(userId, month);
        BudgetDefault usual =
                defaults.findByUserIdAndStartMonth(userId, month).orElseGet(BudgetDefault::new);
        usual.setUserId(userId);
        usual.setStartMonth(month);
        usual.setAmountCents(request.amountCents());
        usual.getLimits().clear();
        usual.getLimits().putAll(request.limits());
        defaults.saveAndFlush(usual);
    }

    @Transactional
    public PageResponse<ExpenseResponse> expenses(
            UUID userId, String month, String category, String search, int page, int size) {
        var ym = parseMonth(month);
        recurring.synchronizeMonth(userId, month);
        var categoryFilter = category == null ? "" : category.trim();
        if (!categoryFilter.isEmpty() && !categories.existsByIdAndUserId(categoryFilter, userId))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Categoria non valida.");
        if (search != null && search.length() > 100)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Ricerca troppo lunga.");
        var text = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
        var pattern = "%" + text.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        var result =
                expenses.search(
                        userId,
                        ym.atDay(1),
                        ym.plusMonths(1).atDay(1),
                        categoryFilter,
                        pattern,
                        pagination(
                                page,
                                size,
                                Sort.by(Sort.Order.desc("date"), Sort.Order.asc("id"))));
        return new PageResponse<>(
                result.getContent().stream().map(ExpenseResponse::from).toList(),
                page,
                size,
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional
    public ExpenseResponse expense(UUID userId, UUID id) {
        Expense selected = ownedExpense(userId, id);
        recurring.synchronizeMonth(userId, YearMonth.from(selected.getDate()).toString());
        return ExpenseResponse.from(ownedExpense(userId, id));
    }

    @Transactional
    public ExpenseResponse createExpense(UUID userId, ExpenseRequest body) {
        lock(userId);
        if (body.version() != null)
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "Non inviare version quando crei una spesa.");
        var expense = new Expense();
        expense.setUserId(userId);
        apply(expense, body);
        if (Boolean.TRUE.equals(body.recurring())) {
            recurring.makeRecurring(expense);
        }
        return ExpenseResponse.from(expenses.saveAndFlush(expense));
    }

    @Transactional
    public ExpenseResponse updateExpense(UUID userId, UUID id, ExpenseRequest body) {
        lock(userId);
        var expense = ownedExpense(userId, id);
        checkVersion(expense.getVersion(), body.version());
        apply(expense, body);
        if (expense.getRecurringExpenseId() != null) {
            expense.setRecurringEdited(true);
        } else if (Boolean.TRUE.equals(body.recurring())) {
            recurring.makeRecurring(expense);
        }
        return ExpenseResponse.from(expenses.saveAndFlush(expense));
    }

    @Transactional
    public void deleteExpense(UUID userId, UUID id, Long version) {
        lock(userId);
        var expense = ownedExpense(userId, id);
        checkVersion(expense.getVersion(), version);
        recurring.skipOccurrence(expense);
        expenses.delete(expense);
        expenses.flush();
    }

    private void apply(Expense expense, ExpenseRequest body) {
        validDate(body.date());
        if (expense.getRecurringExpenseId() != null
                && !YearMonth.from(body.date()).toString().equals(expense.getRecurringMonth())) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST,
                    "Una mensilità ricorrente deve restare nello stesso mese.");
        }
        if (!categories.existsByIdAndUserId(body.categoryId(), expense.getUserId()))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Categoria non valida.");
        expense.setCategoryId(body.categoryId());
        expense.setAmountCents(body.amountCents());
        expense.setDate(body.date());
        expense.setNote(body.note().trim());
    }

    public SavingBalance savingsBalance(UUID userId) {
        return new SavingBalance(savings.total(userId));
    }

    public PageResponse<SavingResponse> savings(UUID userId, int page, int size) {
        var result =
                savings.findByUserId(
                        userId,
                        pagination(
                                page,
                                size,
                                Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("id"))));
        return new PageResponse<>(
                result.getContent().stream().map(SavingResponse::from).toList(),
                page,
                size,
                result.getTotalElements(),
                result.getTotalPages());
    }

    @Transactional
    public SavingResponse createSaving(UUID userId, SavingRequest body) {
        validDate(body.date());
        lock(userId);
        var total = savings.total(userId);
        if (body.type() == SavingType.WITHDRAWAL && body.amountCents() > total)
            throw new ApiException(
                    HttpStatus.CONFLICT, "L'importo supera il saldo del salvadanaio.");
        if (body.type() == SavingType.DEPOSIT
                && body.amountCents()
                        > summary(userId, YearMonth.from(body.date()).toString()).availableCents())
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "Puoi accantonare solo il disponibile del mese selezionato.");
        var movement = new SavingMovement();
        movement.setUserId(userId);
        movement.setAmountCents(
                body.type() == SavingType.DEPOSIT ? body.amountCents() : -body.amountCents());
        movement.setDate(body.date());
        movement.setNote(body.note().trim());
        return SavingResponse.from(savings.saveAndFlush(movement));
    }

    @Transactional
    public SummaryResponse summary(UUID userId, String month) {
        var ym = parseMonth(month);
        recurring.synchronizeMonth(userId, month);
        var budget = budget(userId, month);
        var list =
                expenses.findByUserIdAndDateGreaterThanEqualAndDateLessThan(
                        userId, ym.atDay(1), ym.plusMonths(1).atDay(1));
        var spent = list.stream().mapToLong(Expense::getAmountCents).sum();
        var shared = sharedEntries.forUserInMonth(userId, ym.atDay(1), ym.plusMonths(1).atDay(1));
        long sharedPaid =
                shared.stream()
                        .filter(e -> e.getPayerId().equals(userId))
                        .mapToLong(SharedEntry::getAmountCents)
                        .sum();
        long sharedReceived =
                shared.stream()
                        .filter(
                                e ->
                                        e.getKind() == SharedEntry.Kind.SETTLEMENT
                                                && !e.getPayerId().equals(userId))
                        .mapToLong(SharedEntry::getAmountCents)
                        .sum();
        spent += sharedPaid;
        var saved = savings.totalForMonth(userId, ym.atDay(1), ym.plusMonths(1).atDay(1));
        var byCategory =
                list.stream()
                        .collect(
                                Collectors.groupingBy(
                                        Expense::getCategoryId,
                                        Collectors.summingLong(Expense::getAmountCents)));
        var byDay =
                list.stream()
                        .collect(
                                Collectors.groupingBy(
                                        Expense::getDate,
                                        TreeMap::new,
                                        Collectors.summingLong(Expense::getAmountCents)));
        for (var entry : shared) {
            if (entry.getPayerId().equals(userId)) {
                byDay.merge(entry.getDate(), entry.getAmountCents(), Long::sum);
            }
        }
        var categoryTotals =
                categories.findByUserIdOrderByDisplayOrderAscIdAsc(userId).stream()
                        .map(
                                c ->
                                        new CategoryTotal(
                                                c.getId(),
                                                byCategory.getOrDefault(c.getId(), 0L),
                                                budget.limits()
                                                        .getOrDefault(
                                                                c.getId(),
                                                                c.getDefaultLimitCents())))
                        .toList();
        return new SummaryResponse(
                month,
                budget.amountCents(),
                spent,
                saved,
                budget.amountCents() - spent - saved + sharedReceived,
                savings.total(userId),
                categoryTotals,
                byDay.entrySet().stream()
                        .map(e -> new DailyTotal(e.getKey(), e.getValue()))
                        .toList(),
                sharedPaid,
                sharedReceived);
    }

    private Expense ownedExpense(UUID userId, UUID id) {
        return expenses.findByIdAndUserId(id, userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Spesa non trovata."));
    }

    private void lock(UUID userId) {
        users.findForUpdate(userId)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessione non valida."));
    }

    private static void checkVersion(Long actual, Long supplied) {
        if (supplied == null || !actual.equals(supplied))
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "I dati sono cambiati o manca version. Ricaricali prima di modificare.");
    }

    private static YearMonth parseMonth(String value) {
        if (value == null || !value.matches("\\d{4}-(0[1-9]|1[0-2])"))
            throw new ApiException(HttpStatus.BAD_REQUEST, "Usa il mese nel formato YYYY-MM.");
        var month = YearMonth.parse(value);
        if (month.getYear() < 1900 || month.getYear() > 9999)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Anno non valido.");
        return month;
    }

    private static void validDate(LocalDate value) {
        if (value.getYear() < 1900 || value.getYear() > 9999)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Data non valida.");
    }

    private static Pageable pagination(int page, int size, Sort sort) {
        if (page < 0 || size < 1 || size > 100)
            throw new ApiException(HttpStatus.BAD_REQUEST, "Usa page >= 0 e size tra 1 e 100.");
        return PageRequest.of(page, size, sort);
    }
}
