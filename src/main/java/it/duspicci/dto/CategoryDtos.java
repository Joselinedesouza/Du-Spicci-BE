package it.duspicci.dto;

import jakarta.validation.constraints.*;

public final class CategoryDtos {
    private CategoryDtos() {}

    public record CategoryRequest(
            @NotBlank @Size(max = 80) String name,
            @NotNull @PositiveOrZero @Max(100000000000L) Long defaultLimitCents,
            @NotBlank @Pattern(regexp = "#[a-fA-F0-9]{6}") String color,
            @PositiveOrZero Long version) {}
}
