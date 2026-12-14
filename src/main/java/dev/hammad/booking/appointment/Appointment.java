package dev.hammad.booking.appointment;

import dev.hammad.booking.auth.User;
import dev.hammad.booking.catalog.Offering;
import dev.hammad.booking.catalog.Provider;
import jakarta.persistence.*;

import java.time.Instant;

@Entity
@Table(name = "appointment")
public class Appointment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "customer_id")
    private User customer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "provider_id")
    private Provider provider;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "service_id")
    private Offering service;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at", nullable = false)
    private Instant endsAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AppointmentStatus status = AppointmentStatus.BOOKED;

    private String notes;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private Instant createdAt;

    @Version
    private long version;

    protected Appointment() {}

    public Appointment(User customer, Provider provider, Offering service, Instant startsAt, String notes) {
        this.customer = customer;
        this.provider = provider;
        this.service = service;
        this.startsAt = startsAt;
        this.endsAt = startsAt.plusSeconds(service.getDurationMinutes() * 60L);
        this.notes = notes;
    }

    public void cancel() {
        this.status = AppointmentStatus.CANCELLED;
    }

    public Long getId() { return id; }
    public User getCustomer() { return customer; }
    public Provider getProvider() { return provider; }
    public Offering getService() { return service; }
    public Instant getStartsAt() { return startsAt; }
    public Instant getEndsAt() { return endsAt; }
    public AppointmentStatus getStatus() { return status; }
    public String getNotes() { return notes; }
}
