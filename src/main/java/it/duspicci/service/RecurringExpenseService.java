package it.duspicci.service;

import it.duspicci.dto.RecurringDtos.*;
import it.duspicci.entity.*;
import it.duspicci.exception.ApiException;
import it.duspicci.repository.*;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.*;

@Service
@Transactional
public class RecurringExpenseService {
    private final UserRepository users;
    private final CategoryRepository categories;
    private final RecurringExpenseRepository recurringExpenses;
    private final RecurringChangeRepository changes;
    private final RecurringSkipRepository skips;
    private final ExpenseRepository expenses;

    public RecurringExpenseService(
            UserRepository users,
            CategoryRepository categories,
            RecurringExpenseRepository recurringExpenses,
            RecurringChangeRepository changes,
            RecurringSkipRepository skips,
            ExpenseRepository expenses) {
        this.users = users;
        this.categories = categories;
        this.recurringExpenses = recurringExpenses;
        this.changes = changes;
        this.skips = skips;
        this.expenses = expenses;
    }

    @Transactional(readOnly = true)
    public List<RecurringResponse> list(UUID userId, String month) {
        validateMonth(month);
        List<RecurringResponse> result = new ArrayList<>();

        for (RecurringExpense recurring : recurringExpenses.findByUserId(userId)) {
            effectiveChange(recurring.getId(), month)
                    .ifPresent(change -> result.add(RecurringResponse.from(recurring, change)));
        }

        result.sort(Comparator.comparing(RecurringResponse::note, String.CASE_INSENSITIVE_ORDER));
        return result;
    }

    public RecurringResponse create(UUID userId, RecurringRequest request) {
        lockUser(userId);
        validateRequest(userId, request);

        if (request.version() != null) {
            throw new ApiException(
                    HttpStatus.BAD_REQUEST, "Non inviare version per una nuova ricorrenza.");
        }

        RecurringExpense recurring = new RecurringExpense();
        recurring.setUserId(userId);
        recurringExpenses.saveAndFlush(recurring);

        RecurringExpenseChange change = new RecurringExpenseChange();
        change.setRecurringExpenseId(recurring.getId());
        apply(change, request);
        changes.saveAndFlush(change);
        synchronizeMonth(userId, request.effectiveMonth());

        return RecurringResponse.from(recurring, change);
    }

    public RecurringResponse update(UUID userId, UUID id, RecurringRequest request) {
        lockUser(userId);

        RecurringExpense recurring =
                recurringExpenses
                        .findByIdAndUserId(id, userId)
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.NOT_FOUND,
                                                "Spesa ricorrente non trovata."));

        validateRequest(userId, request);
        if (!Objects.equals(recurring.getVersion(), request.version())) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "La ricorrenza è cambiata. Ricarica i dati prima di modificarla.");
        }

        // La modifica sostituisce la regola da questo mese in poi, conservando il passato.
        changes.deleteByRecurringExpenseIdAndStartMonthGreaterThan(id, request.effectiveMonth());
        RecurringExpenseChange change =
                changes.findByRecurringExpenseIdAndStartMonth(id, request.effectiveMonth())
                        .orElseGet(RecurringExpenseChange::new);
        change.setRecurringExpenseId(id);
        apply(change, request);
        changes.saveAndFlush(change);

        recurring.setUpdatedAt(Instant.now());
        recurringExpenses.saveAndFlush(recurring);
        synchronizeMonth(userId, request.effectiveMonth());

        return RecurringResponse.from(recurring, change);
    }

    public void makeRecurring(Expense expense) {
        // Il movimento già inserito diventa la prima mensilità: non ne creiamo un duplicato.
        RecurringExpense recurring = new RecurringExpense();
        recurring.setUserId(expense.getUserId());
        recurringExpenses.saveAndFlush(recurring);

        String month = YearMonth.from(expense.getDate()).toString();
        RecurringExpenseChange change = new RecurringExpenseChange();
        change.setRecurringExpenseId(recurring.getId());
        change.setStartMonth(month);
        change.setCategoryId(expense.getCategoryId());
        change.setAmountCents(expense.getAmountCents());
        change.setNote(expense.getNote());
        change.setDayOfMonth(expense.getDate().getDayOfMonth());
        changes.saveAndFlush(change);

        expense.setRecurringExpenseId(recurring.getId());
        expense.setRecurringMonth(month);
    }

    public void skipOccurrence(Expense expense) {
        if (expense.getRecurringExpenseId() == null) {
            return;
        }

        boolean alreadySkipped =
                skips.existsByRecurringExpenseIdAndMonth(
                        expense.getRecurringExpenseId(), expense.getRecurringMonth());

        if (!alreadySkipped) {
            RecurringExpenseSkip skip = new RecurringExpenseSkip();
            skip.setRecurringExpenseId(expense.getRecurringExpenseId());
            skip.setMonth(expense.getRecurringMonth());
            skips.save(skip);
        }
    }

    public void synchronizeMonth(UUID userId, String month) {
        YearMonth selectedMonth = validateMonth(month);
        lockUser(userId);

        // Una proiezione mensile delle regole salvate: il vincolo univoco evita doppie spese.
        for (RecurringExpense recurring : recurringExpenses.findByUserId(userId)) {
            Optional<RecurringExpenseChange> selectedChange =
                    effectiveChange(recurring.getId(), month);
            if (selectedChange.isEmpty()) {
                continue;
            }

            Expense expense =
                    expenses.findByRecurringExpenseIdAndRecurringMonth(recurring.getId(), month)
                            .orElse(null);

            // Le eccezioni inserite dall'utente per una singola mensilità hanno precedenza.
            if (expense != null && expense.isRecurringEdited()) {
                continue;
            }

            RecurringExpenseChange change = selectedChange.get();
            if (!change.isActive()) {
                if (expense != null) {
                    expenses.delete(expense);
                }
                continue;
            }

            if (skips.existsByRecurringExpenseIdAndMonth(recurring.getId(), month)) {
                continue;
            }

            if (expense == null) {
                expense = new Expense();
                expense.setUserId(userId);
                expense.setRecurringExpenseId(recurring.getId());
                expense.setRecurringMonth(month);
            }

            // Per esempio, una scadenza al 31 cade il 28 (o 29) a febbraio.
            int day = Math.min(change.getDayOfMonth(), selectedMonth.lengthOfMonth());
            expense.setDate(selectedMonth.atDay(day));
            expense.setCategoryId(change.getCategoryId());
            expense.setAmountCents(change.getAmountCents());
            expense.setNote(change.getNote());
            expenses.save(expense);
        }

        expenses.flush();
    }

    private Optional<RecurringExpenseChange> effectiveChange(UUID id, String month) {
        return changes.findFirstByRecurringExpenseIdAndStartMonthLessThanEqualOrderByStartMonthDesc(
                id, month);
    }

    private void apply(RecurringExpenseChange change, RecurringRequest request) {
        change.setStartMonth(request.effectiveMonth());
        change.setCategoryId(request.categoryId());
        change.setAmountCents(request.amountCents());
        change.setNote(request.note().trim());
        change.setDayOfMonth(request.dayOfMonth());
        change.setActive(request.active());
    }

    private void validateRequest(UUID userId, RecurringRequest request) {
        validateMonth(request.effectiveMonth());
        if (!categories.existsByIdAndUserId(request.categoryId(), userId)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Categoria non valida.");
        }
    }

    private YearMonth validateMonth(String value) {
        if (value == null || !value.matches("\\d{4}-(0[1-9]|1[0-2])")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Usa il mese nel formato YYYY-MM.");
        }
        YearMonth month = YearMonth.parse(value);
        if (month.getYear() < 1900 || month.getYear() > 9999) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Anno non valido.");
        }
        return month;
    }

    private void lockUser(UUID userId) {
        users.findForUpdate(userId)
                .orElseThrow(
                        () -> new ApiException(HttpStatus.UNAUTHORIZED, "Sessione non valida."));
    }
}
