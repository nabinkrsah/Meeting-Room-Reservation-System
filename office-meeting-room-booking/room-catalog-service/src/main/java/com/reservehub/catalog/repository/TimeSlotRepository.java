package com.reservehub.catalog.repository;

import com.reservehub.catalog.domain.Room;
import com.reservehub.catalog.domain.TimeSlot;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface TimeSlotRepository extends JpaRepository<TimeSlot, UUID> {

    List<TimeSlot> findAllByRoomAndSlotDateAndActiveTrueOrderByStartTimeUtcAsc(Room room, LocalDate slotDate);

    @Query("""
            select ts from TimeSlot ts
            where ts.room.id in :roomIds and ts.slotDate = :slotDate and ts.active = true
            order by ts.startTimeUtc asc
            """)
    List<TimeSlot> findActiveSlotsForRooms(@Param("roomIds") List<UUID> roomIds, @Param("slotDate") LocalDate slotDate);

    boolean existsByRoomAndStartTimeUtcAndEndTimeUtc(Room room, java.time.Instant startTimeUtc, java.time.Instant endTimeUtc);
}
