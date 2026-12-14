package dev.hammad.booking.catalog;

import jakarta.persistence.*;

import java.time.LocalTime;

@Entity
@Table(name = "provider")
public class Provider {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String name;

    private String title;

    @Column(name = "work_start", nullable = false)
    private LocalTime workStart;

    @Column(name = "work_end", nullable = false)
    private LocalTime workEnd;

    @Column(nullable = false)
    private boolean active = true;

    protected Provider() {}

    public Provider(String name, String title, LocalTime workStart, LocalTime workEnd) {
        this.name = name;
        this.title = title;
        this.workStart = workStart;
        this.workEnd = workEnd;
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public String getTitle() { return title; }
    public LocalTime getWorkStart() { return workStart; }
    public LocalTime getWorkEnd() { return workEnd; }
    public boolean isActive() { return active; }
}
