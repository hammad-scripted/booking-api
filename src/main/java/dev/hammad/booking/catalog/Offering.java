package dev.hammad.booking.catalog;

import jakarta.persistence.*;

/** A bookable service (named Offering to avoid clashing with Spring's @Service). */
@Entity
@Table(name = "service")
public class Offering {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String name;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "price_cents", nullable = false)
    private int priceCents;

    @Column(nullable = false)
    private boolean active = true;

    protected Offering() {}

    public Offering(String name, int durationMinutes, int priceCents) {
        this.name = name;
        this.durationMinutes = durationMinutes;
        this.priceCents = priceCents;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public int getDurationMinutes() { return durationMinutes; }
    public int getPriceCents() { return priceCents; }
    public boolean isActive() { return active; }
}
