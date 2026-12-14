package dev.hammad.booking.catalog;

import jakarta.validation.constraints.*;

import java.time.LocalTime;

public final class CatalogDtos {
    private CatalogDtos() {}

    public record ServiceResponse(Long id, String name, int durationMinutes, int priceCents) {
        static ServiceResponse of(Offering o) {
            return new ServiceResponse(o.getId(), o.getName(), o.getDurationMinutes(), o.getPriceCents());
        }
    }

    public record CreateServiceRequest(
            @NotBlank @Size(max = 120) String name,
            @Min(5) @Max(480) int durationMinutes,
            @PositiveOrZero int priceCents) {}

    public record ProviderResponse(Long id, String name, String title, LocalTime workStart, LocalTime workEnd) {
        static ProviderResponse of(Provider p) {
            return new ProviderResponse(p.getId(), p.getName(), p.getTitle(), p.getWorkStart(), p.getWorkEnd());
        }
    }

    public record CreateProviderRequest(
            @NotBlank @Size(max = 120) String name,
            @Size(max = 120) String title,
            @NotNull LocalTime workStart,
            @NotNull LocalTime workEnd) {}
}
