package it.duspicci.dto;

import jakarta.validation.constraints.*;

import java.time.*;
import java.util.UUID;

public final class SharedDtos {
    private SharedDtos() {}

    public record InviteRequest(
            @NotBlank @Pattern(regexp = "[a-zA-Z][a-zA-Z0-9_]{2,39}") String nickname) {}

    public record RespondRequest(@NotNull Boolean accept, @NotNull @PositiveOrZero Long version) {}

    public record ConnectionResponse(
            UUID id,
            UUID otherUserId,
            String otherNickname,
            String otherDisplayName,
            String status,
            boolean incoming,
            Long version) {}

    public record ExpenseRequest(
            @NotNull UUID payerId,
            @NotNull @Positive @Max(100000000000L) Long amountCents,
            @NotNull @PositiveOrZero @Max(100000000000L) Long myShareCents,
            @NotNull LocalDate date,
            @NotBlank @Size(max = 100) String note,
            @PositiveOrZero Long version) {}

    public record SettlementRequest(
            @NotNull @Positive @Max(100000000000L) Long amountCents,
            @NotNull LocalDate date,
            @NotBlank @Size(max = 100) String note) {}

    public record EntryResponse(
            UUID id,
            String kind,
            UUID payerId,
            UUID createdBy,
            long amountCents,
            long myShareCents,
            long otherShareCents,
            LocalDate date,
            String note,
            Long version,
            boolean editable) {}

    public record BalanceResponse(
            long balanceCents,
            long paidThisMonthCents,
            long receivedThisMonthCents,
            long totalSharedThisMonthCents,
            long myShareThisMonthCents) {}
}
