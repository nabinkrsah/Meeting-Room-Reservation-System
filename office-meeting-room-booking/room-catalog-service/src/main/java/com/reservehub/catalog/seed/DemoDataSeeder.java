package com.reservehub.catalog.seed;

import com.reservehub.catalog.domain.Location;
import com.reservehub.catalog.domain.Room;
import com.reservehub.catalog.domain.TimeSlot;
import com.reservehub.catalog.repository.LocationRepository;
import com.reservehub.catalog.repository.RoomRepository;
import com.reservehub.catalog.repository.TimeSlotRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Idempotent startup seeder: checks location codes before inserting so repeated restarts
 * never create duplicate buildings, rooms, or slots.
 */
@Component
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private static final LocalTime DAY_START = LocalTime.of(9, 0);
    private static final LocalTime DAY_END = LocalTime.of(17, 0);

    private final LocationRepository locationRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;

    public DemoDataSeeder(LocationRepository locationRepository,
                           RoomRepository roomRepository,
                           TimeSlotRepository timeSlotRepository) {
        this.locationRepository = locationRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedBuilding("MTV-40", "Mountain View Bldg 40", "America/Los_Angeles");
        seedBuilding("NYC-9TH", "NYC 9th Avenue Tower", "America/New_York");
    }

    private void seedBuilding(String code, String name, String timezone) {
        if (locationRepository.findByCode(code).isPresent()) {
            log.info("Seed skipped: location {} already exists", code);
            return;
        }

        Instant now = Instant.now();
        Location location = Location.builder()
                .id(UUID.randomUUID())
                .code(code)
                .name(name)
                .timezone(timezone)
                .createdAt(now)
                .build();
        location = locationRepository.save(location);

        ZoneId zoneId = ZoneId.of(timezone);
        List<LocalDate> businessDays = nextBusinessDays(LocalDate.now(zoneId), 5);

        createRoomWithSlots(location, "Boardroom A", "Floor 2", 12,
                List.of("4K Display", "Video Conf", "Whiteboard"), zoneId, businessDays);
        createRoomWithSlots(location, "Meeting Room B", "Floor 1", 6,
                List.of("Whiteboard", "Video Conf"), zoneId, businessDays);
        createRoomWithSlots(location, "Conference Room C", "Floor 3", 8,
                List.of("Whiteboard", "Video Conf", "Projector"), zoneId, businessDays);

        log.info("Seeded location {} ({}) with 3 rooms across {} business days", code, timezone, businessDays.size());
    }

    private void createRoomWithSlots(Location location, String roomName, String floor, int capacity,
                                      List<String> amenities, ZoneId zoneId, List<LocalDate> businessDays) {
        Instant now = Instant.now();
        Room room = Room.builder()
                .id(UUID.randomUUID())
                .location(location)
                .name(roomName)
                .floor(floor)
                .capacity(capacity)
                .amenities(amenities.toArray(new String[0]))
                .active(true)
                .createdAt(now)
                .build();
        room = roomRepository.save(room);

        List<TimeSlot> slots = new ArrayList<>();
        for (LocalDate day : businessDays) {
            LocalTime cursor = DAY_START;
            while (cursor.isBefore(DAY_END)) {
                LocalTime next = cursor.plusHours(1);
                ZonedDateTime startZoned = ZonedDateTime.of(day, cursor, zoneId);
                ZonedDateTime endZoned = ZonedDateTime.of(day, next, zoneId);
                slots.add(TimeSlot.builder()
                        .id(UUID.randomUUID())
                        .room(room)
                        .slotDate(day)
                        .startTimeUtc(startZoned.toInstant())
                        .endTimeUtc(endZoned.toInstant())
                        .active(true)
                        .createdAt(now)
                        .build());
                cursor = next;
            }
        }
        timeSlotRepository.saveAll(slots);
    }

    private List<LocalDate> nextBusinessDays(LocalDate today, int count) {
        List<LocalDate> days = new ArrayList<>();
        days.add(today);
        LocalDate cursor = today;
        while (days.size() < count) {
            cursor = cursor.plusDays(1);
            DayOfWeek dow = cursor.getDayOfWeek();
            if (dow != DayOfWeek.SATURDAY && dow != DayOfWeek.SUNDAY) {
                days.add(cursor);
            }
        }
        return days;
    }
}
