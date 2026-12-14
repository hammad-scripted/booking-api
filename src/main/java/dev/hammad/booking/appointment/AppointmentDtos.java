package dev.hammad.booking.appointment;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

public final class AppointmentDtos {
    private AppointmentDtos() {}

    public record BookRequest(
            @NotNull Long providerId,
            @NotNull Long serviceId,
            @NotNull @Future OffsetDateTime startsAt,
            @Size(max = 500) String notes) {}

    public record AppointmentResponse(Long id, Long providerId, String providerName, Long serviceId,
                                      String serviceName, String customerEmail, Instant startsAt,
                                      Instant endsAt, AppointmentStatus status, String notes) {
        static AppointmentResponse of(Appointment a) {
            return new AppointmentResponse(a.getId(), a.getProvider().getId(), a.getProvider().getName(),
                    a.getService().getId(), a.getService().getName(), a.getCustomer().getEmail(),
                    a.getStartsAt(), a.getEndsAt(), a.getStatus(), a.getNotes());
        }
    }

    public record AvailabilityResponse(Long providerId, Long serviceId, LocalDate date, String timezone,
                                       List<OffsetDateTime> slots) {}

    public record PageResponse<T>(List<T> items, int page, int size, long totalItems, int totalPages) {}
}
