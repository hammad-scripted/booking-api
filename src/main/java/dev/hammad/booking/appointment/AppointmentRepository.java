package dev.hammad.booking.appointment;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public interface AppointmentRepository extends JpaRepository<Appointment, Long> {

    /** Longest bookable service (see CHECK on service.duration_minutes). */
    Duration MAX_SERVICE_LENGTH = Duration.ofMinutes(480);

    /**
     * Booked appointments for one provider that overlap [from, to).
     * The extra "startsAt >= earliest" bound lets idx_appointment_provider_start do a narrow
     * range scan instead of walking the provider's whole booking history.
     */
    @Query("""
            select a from Appointment a
            where a.provider.id = :providerId
              and a.status = dev.hammad.booking.appointment.AppointmentStatus.BOOKED
              and a.startsAt >= :earliest and a.startsAt < :to and a.endsAt > :from
            order by a.startsAt""")
    List<Appointment> findBookedOverlapping(@Param("providerId") Long providerId,
                                            @Param("earliest") Instant earliest,
                                            @Param("from") Instant from,
                                            @Param("to") Instant to);

    default List<Appointment> findBookedOverlapping(Long providerId, Instant from, Instant to) {
        return findBookedOverlapping(providerId, from.minus(MAX_SERVICE_LENGTH), from, to);
    }

    @EntityGraph(attributePaths = {"provider", "service", "customer"})
    Page<Appointment> findByCustomerIdOrderByStartsAtDesc(Long customerId, Pageable pageable);

    @EntityGraph(attributePaths = {"provider", "service", "customer"})
    @Query("""
            select a from Appointment a
            where (:providerId is null or a.provider.id = :providerId)
              and a.startsAt >= :from and a.startsAt < :to
            order by a.startsAt""")
    Page<Appointment> search(@Param("providerId") Long providerId,
                             @Param("from") Instant from,
                             @Param("to") Instant to,
                             Pageable pageable);
}
