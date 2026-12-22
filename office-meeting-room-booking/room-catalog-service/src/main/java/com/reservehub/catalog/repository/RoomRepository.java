package com.reservehub.catalog.repository;

import com.reservehub.catalog.domain.Location;
import com.reservehub.catalog.domain.Room;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RoomRepository extends JpaRepository<Room, UUID> {

    List<Room> findAllByLocationAndActiveTrueOrderByNameAsc(Location location);

    Optional<Room> findByLocationAndNameIgnoreCase(Location location, String name);

    boolean existsByLocationAndNameIgnoreCase(Location location, String name);
}
