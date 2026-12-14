package dev.hammad.booking.appointment;

import dev.hammad.booking.config.AppProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@RestController
@RequestMapping("/api")
@Validated
@Tag(name = "Appointments")
public class AppointmentController {

    private final AppointmentService service;
    private final AppointmentRepository appointments;
    private final ZoneId zone;

    public AppointmentController(AppointmentService service, AppointmentRepository appointments, AppProperties props) {
        this.service = service;
        this.appointments = appointments;
        this.zone = props.zone();
    }

    @GetMapping("/providers/{providerId}/availability")
    @Operation(summary = "Free start times for a provider, service and date")
    public AppointmentDtos.AvailabilityResponse availability(
            @PathVariable Long providerId,
            @RequestParam Long serviceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        return service.availability(providerId, serviceId, date);
    }

    @PostMapping("/appointments")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Book an appointment")
    public AppointmentDtos.AppointmentResponse book(@AuthenticationPrincipal Jwt jwt,
                                                    @Valid @RequestBody AppointmentDtos.BookRequest req) {
        return service.book(userId(jwt), req);
    }

    @GetMapping("/appointments/me")
    @Operation(summary = "My appointments, newest first")
    public AppointmentDtos.PageResponse<AppointmentDtos.AppointmentResponse> mine(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return toPage(appointments.findByCustomerIdOrderByStartsAtDesc(userId(jwt), PageRequest.of(page, size)));
    }

    @GetMapping("/appointments")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "All appointments for a day (admin)")
    public AppointmentDtos.PageResponse<AppointmentDtos.AppointmentResponse> search(
            @RequestParam(required = false) Long providerId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        var from = date.atStartOfDay(zone).toInstant();
        var to = date.plusDays(1).atStartOfDay(zone).toInstant();
        return toPage(appointments.search(providerId, from, to, PageRequest.of(page, size)));
    }

    @PostMapping("/appointments/{id}/cancel")
    @Operation(summary = "Cancel an upcoming appointment (owner or admin)")
    public AppointmentDtos.AppointmentResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        List<String> roles = jwt.getClaimAsStringList("roles");
        boolean admin = roles != null && roles.contains("ADMIN");
        return service.cancel(id, userId(jwt), admin);
    }

    private static Long userId(Jwt jwt) {
        return ((Number) jwt.getClaim("uid")).longValue();
    }

    private static AppointmentDtos.PageResponse<AppointmentDtos.AppointmentResponse> toPage(Page<Appointment> p) {
        return new AppointmentDtos.PageResponse<>(
                p.getContent().stream().map(AppointmentDtos.AppointmentResponse::of).toList(),
                p.getNumber(), p.getSize(), p.getTotalElements(), p.getTotalPages());
    }
}
