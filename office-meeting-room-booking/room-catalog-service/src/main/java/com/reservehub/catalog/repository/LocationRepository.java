package com.reservehub.catalog.repository;

import com.reservehub.catalog.domain.Location;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LocationRepository extends JpaRepository<Location, UUID> {

    Optional<Location> findByCode(String code);

    List<Location> findAllByOrderByNameAsc();
}
