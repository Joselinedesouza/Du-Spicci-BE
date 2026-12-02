package it.duspicci.dto;

import it.duspicci.entity.*;

import jakarta.validation.constraints.*;

import java.time.*;
import java.util.*;

public final class BudgetDtos {
    private BudgetDtos() {}

    public record BudgetRequest(
            @NotNull @PositiveOrZero @Max(100000000000L) Long amountCents,
            @NotNull
                    Map<@NotBlank String, @NotNull @PositiveOrZero @Max(100000000000L) Long> limits,
            @PositiveOrZero Long version,
            Boolean applyToFutureMonths,
            String defaultStartMonth,
            @PositiveOrZero Long defaultVersion) {}

    /**
     * Il record BudgetResponse rappresenta la risposta per un busget mensile, che include il mese
     * si rif. l'importo totale di tale, i limiti per categorie e anche le versioni.
     */
    public record BudgetResponse(
            String month,
            long amountCents,
            Map<String, Long> limits,
            Long version,
            boolean inherited,
            String defaultStartMonth,
            Long defaultVersion) {}

    public record CategoryResponse(
            String id, String name, long defaultLimitCents, String color, Long version) {
        public static CategoryResponse from(Category c) {
            return new CategoryResponse(
                    c.getId(), c.getName(), c.getDefaultLimitCents(), c.getColor(), c.getVersion());
        }
    }

    public record ExpenseRequest(
            @NotBlank @Size(max = 30) String categoryId,
            @NotNull @Positive @Max(100000000000L) Long amountCents,
            @NotNull LocalDate date,
            @NotBlank @Size(max = 100) String note,
            @PositiveOrZero Long version,
            Boolean recurring) {}

    public record ExpenseResponse(
            UUID id,
            String categoryId,
            long amountCents,
            LocalDate date,
            String note,
            Long version,
            UUID recurringExpenseId,
            boolean recurringEdited) {
        public static ExpenseResponse from(Expense e) {
            return new ExpenseResponse(
                    e.getId(),
                    e.getCategoryId(),
                    e.getAmountCents(),
                    e.getDate(),
                    e.getNote(),
                    e.getVersion(),
                    e.getRecurringExpenseId(),
                    e.isRecurringEdited());
        }
    }

    public enum SavingType {
        DEPOSIT,
        WITHDRAWAL
    }

    public record SavingRequest(
            @NotNull SavingType type,
            @NotNull @Positive @Max(100000000000L) Long amountCents,
            @NotNull LocalDate date,
            @NotNull @Size(max = 100) String note) {}

    public record SavingResponse(
            UUID id,
            SavingType type,
            long amountCents,
            LocalDate date,
            String note,
            Instant createdAt) {
        public static SavingResponse from(SavingMovement s) {
            return new SavingResponse(
                    s.getId(),
                    s.getAmountCents() > 0 ? SavingType.DEPOSIT : SavingType.WITHDRAWAL,
                    Math.abs(s.getAmountCents()),
                    s.getDate(),
                    s.getNote(),
                    s.getCreatedAt());
        }
    }

    public record PageResponse<T>(
            List<T> items, int page, int size, long totalElements, int totalPages) {}

    public record SavingBalance(long balanceCents) {}

    public record CategoryTotal(String categoryId, long spentCents, long limitCents) {}

    public record DailyTotal(LocalDate date, long spentCents) {}

    public record SummaryResponse(
            String month,
            long budgetCents,
            long spentCents,
            long savedCents,
            long availableCents,
            long savingsBalanceCents,
            List<CategoryTotal> categories,
            List<DailyTotal> dailyExpenses,
            long sharedPaidCents,
            long sharedReceivedCents) {}
}
