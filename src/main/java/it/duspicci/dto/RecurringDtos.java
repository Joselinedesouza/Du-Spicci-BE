package it.duspicci.dto;

import it.duspicci.entity.RecurringExpense;
import it.duspicci.entity.RecurringExpenseChange;

import jakarta.validation.constraints.*;

import java.util.UUID;

public final class RecurringDtos {
    private RecurringDtos() {}

    public record RecurringRequest(
            @NotBlank @Pattern(regexp = "\\d{4}-(0[1-9]|1[0-2])") String effectiveMonth,
            @NotBlank @Size(max = 30) String categoryId,
            @NotNull @Positive @Max(100000000000L) Long amountCents,
            @NotBlank @Size(max = 100) String note,
            @NotNull @Min(1) @Max(31) Integer dayOfMonth,
            boolean active,
            @PositiveOrZero Long version) {}

    public record RecurringResponse(
            UUID id,
            String effectiveMonth,
            String categoryId,
            long amountCents,
            String note,
            int dayOfMonth,
            boolean active,
            Long version) {
        public static RecurringResponse from(
                RecurringExpense expense, RecurringExpenseChange change) {
            return new RecurringResponse(
                    expense.getId(),
                    change.getStartMonth(),
                    change.getCategoryId(),
                    change.getAmountCents(),
                    change.getNote(),
                    change.getDayOfMonth(),
                    change.isActive(),
                    expense.getVersion());
        }
    }
}
