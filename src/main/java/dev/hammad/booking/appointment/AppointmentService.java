package dev.hammad.booking.appointment;

import dev.hammad.booking.auth.User;
import dev.hammad.booking.auth.UserRepository;
import dev.hammad.booking.catalog.Offering;
import dev.hammad.booking.catalog.OfferingRepository;
import dev.hammad.booking.catalog.Provider;
import dev.hammad.booking.catalog.ProviderRepository;
import dev.hammad.booking.common.ApiException;
import dev.hammad.booking.config.AppProperties;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.ArrayList;
import java.util.List;

@Service
public class AppointmentService {

    /** Slots are offered every 15 minutes. */
    static final Duration SLOT_STEP = Duration.ofMinutes(15);

    private final AppointmentRepository appointments;
    private final ProviderRepository providers;
    private final OfferingRepository offerings;
    private final UserRepository users;
    private final ZoneId zone;
    private final Clock clock;

    public AppointmentService(AppointmentRepository appointments, ProviderRepository providers,
                              OfferingRepository offerings, UserRepository users, AppProperties props,
                              Clock clock) {
        this.appointments = appointments;
        this.providers = providers;
        this.offerings = offerings;
        this.users = users;
        this.zone = props.zone();
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AppointmentDtos.AvailabilityResponse availability(Long providerId, Long serviceId, LocalDate date) {
        Provider provider = activeProvider(providerId);
        Offering service = activeService(serviceId);
        Duration length = Duration.ofMinutes(service.getDurationMinutes());

        ZonedDateTime dayStart = date.atTime(provider.getWorkStart()).atZone(zone);
        ZonedDateTime dayEnd = date.atTime(provider.getWorkEnd()).atZone(zone);
        List<Appointment> booked = appointments.findBookedOverlapping(
                providerId, dayStart.toInstant(), dayEnd.toInstant());
        Instant now = clock.instant();

        List<OffsetDateTime> slots = new ArrayList<>();
        for (ZonedDateTime start = dayStart; !start.plus(length).isAfter(dayEnd); start = start.plus(SLOT_STEP)) {
            Instant s = start.toInstant();
            Instant e = s.plus(length);
            boolean free = s.isAfter(now)
                    && booked.stream().noneMatch(a -> a.getStartsAt().isBefore(e) && a.getEndsAt().isAfter(s));
            if (free) {
                slots.add(start.toOffsetDateTime());
            }
        }
        return new AppointmentDtos.AvailabilityResponse(providerId, serviceId, date, zone.getId(), slots);
    }

    @Transactional
    public AppointmentDtos.AppointmentResponse book(Long customerId, AppointmentDtos.BookRequest req) {
        Provider provider = activeProvider(req.providerId());
        Offering service = activeService(req.serviceId());
        Instant start = req.startsAt().toInstant();
        Instant end = start.plus(Duration.ofMinutes(service.getDurationMinutes()));

        if (!start.isAfter(clock.instant())) {
            throw ApiException.badRequest("startsAt must be in the future");
        }
        LocalDateTime localStart = LocalDateTime.ofInstant(start, zone);
        LocalDateTime localEnd = LocalDateTime.ofInstant(end, zone);
        if (!localStart.toLocalDate().equals(localEnd.toLocalDate())
                || localStart.toLocalTime().isBefore(provider.getWorkStart())
                || localEnd.toLocalTime().isAfter(provider.getWorkEnd())) {
            throw ApiException.badRequest("Appointment must be within the provider's working hours ("
                    + provider.getWorkStart() + "-" + provider.getWorkEnd() + " " + zone.getId() + ")");
        }
        // Friendly early check. The real guarantee is the no_double_booking exclusion constraint,
        // which also catches two requests racing for the same slot.
        if (!appointments.findBookedOverlapping(provider.getId(), start, end).isEmpty()) {
            throw ApiException.conflict("That time slot is already booked");
        }
        User customer = users.findById(customerId).orElseThrow(() -> ApiException.notFound("User"));
        Appointment saved = appointments.saveAndFlush(new Appointment(customer, provider, service, start, req.notes()));
        return AppointmentDtos.AppointmentResponse.of(saved);
    }

    @Transactional
    public AppointmentDtos.AppointmentResponse cancel(Long appointmentId, Long userId, boolean isAdmin) {
        Appointment a = appointments.findById(appointmentId)
                .orElseThrow(() -> ApiException.notFound("Appointment"));
        if (!isAdmin && !a.getCustomer().getId().equals(userId)) {
            // Don't reveal that someone else's appointment exists.
            throw ApiException.notFound("Appointment");
        }
        if (a.getStatus() == AppointmentStatus.CANCELLED) {
            throw ApiException.conflict("Appointment is already cancelled");
        }
        if (!a.getStartsAt().isAfter(clock.instant())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "Past appointments cannot be cancelled");
        }
        a.cancel();
        return AppointmentDtos.AppointmentResponse.of(a);
    }

    private Provider activeProvider(Long id) {
        return providers.findById(id).filter(Provider::isActive)
                .orElseThrow(() -> ApiException.notFound("Provider"));
    }

    private Offering activeService(Long id) {
        return offerings.findById(id).filter(Offering::isActive)
                .orElseThrow(() -> ApiException.notFound("Service"));
    }
}
