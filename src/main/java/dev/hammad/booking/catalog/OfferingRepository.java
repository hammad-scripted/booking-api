package dev.hammad.booking.catalog;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OfferingRepository extends JpaRepository<Offering, Long> {
    List<Offering> findByActiveTrueOrderByName();
    boolean existsByNameIgnoreCase(String name);
}
