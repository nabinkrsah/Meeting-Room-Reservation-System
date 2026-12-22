package com.reservehub.catalog.service;

import com.reservehub.catalog.domain.Location;
import com.reservehub.catalog.domain.Room;
import com.reservehub.catalog.domain.TimeSlot;
import com.reservehub.catalog.error.DuplicateRoomException;
import com.reservehub.catalog.error.LocationNotFoundException;
import com.reservehub.catalog.error.RoomSlotNotFoundException;
import com.reservehub.catalog.repository.LocationRepository;
import com.reservehub.catalog.repository.RoomRepository;
import com.reservehub.catalog.repository.TimeSlotRepository;
import com.reservehub.catalog.web.dto.CreateRoomRequest;
import com.reservehub.catalog.web.dto.CreateRoomResponse;
import com.reservehub.catalog.web.dto.LocationResponse;
import com.reservehub.catalog.web.dto.RoomSummary;
import com.reservehub.catalog.web.dto.RoomsResponse;
import com.reservehub.catalog.web.dto.SlotSummary;
import com.reservehub.catalog.web.dto.SlotValidationResponse;
import com.reservehub.catalog.web.dto.SlotWindowRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class RoomCatalogService {

    private final LocationRepository locationRepository;
    private final RoomRepository roomRepository;
    private final TimeSlotRepository timeSlotRepository;

    public RoomCatalogService(LocationRepository locationRepository,
                               RoomRepository roomRepository,
                               TimeSlotRepository timeSlotRepository) {
        this.locationRepository = locationRepository;
        this.roomRepository = roomRepository;
        this.timeSlotRepository = timeSlotRepository;
    }

    @Transactional(readOnly = true)
    public List<LocationResponse> listLocations() {
        return locationRepository.findAllByOrderByNameAsc().stream()
                .map(loc -> new LocationResponse(loc.getCode(), loc.getName(), loc.getTimezone()))
                .toList();
    }

    @Transactional(readOnly = true)
    public RoomsResponse listRooms(String locationCode, LocalDate date) {
        Location location = locationRepository.findByCode(locationCode)
                .orElseThrow(() -> new LocationNotFoundException("Unknown location code: " + locationCode));

        List<Room> rooms = roomRepository.findAllByLocationAndActiveTrueOrderByNameAsc(location);
        List<UUID> roomIds = rooms.stream().map(Room::getId).toList();

        var slotsByRoom = roomIds.isEmpty()
                ? List.<TimeSlot>of()
                : timeSlotRepository.findActiveSlotsForRooms(roomIds, date);

        List<RoomSummary> roomSummaries = rooms.stream().map(room -> {
            List<SlotSummary> slots = slotsByRoom.stream()
                    .filter(slot -> slot.getRoom().getId().equals(room.getId()))
                    .map(this::toSlotSummary)
                    .toList();
            return new RoomSummary(
                    room.getId(),
                    room.getName(),
                    room.getFloor(),
                    room.getCapacity(),
                    Arrays.asList(room.getAmenities()),
                    slots
            );
        }).toList();

        return new RoomsResponse(location.getCode(), location.getName(), location.getTimezone(), date, roomSummaries);
    }

    @Transactional(readOnly = true)
    public SlotValidationResponse validateSlot(UUID roomId, UUID slotId) {
        Room room = roomRepository.findById(roomId)
                .orElseThrow(() -> new RoomSlotNotFoundException("Unknown roomId: " + roomId));
        TimeSlot slot = timeSlotRepository.findById(slotId)
                .orElseThrow(() -> new RoomSlotNotFoundException("Unknown slotId: " + slotId));
        if (!slot.getRoom().getId().equals(room.getId())) {
            throw new RoomSlotNotFoundException("Slot " + slotId + " does not belong to room " + roomId);
        }
        Location location = room.getLocation();
        return new SlotValidationResponse(
                room.getId(),
                slot.getId(),
                location.getCode(),
                room.getName(),
                location.getTimezone(),
                slot.getSlotDate(),
                slot.getStartTimeUtc(),
                slot.getEndTimeUtc(),
                room.isActive(),
                slot.isActive()
        );
    }

    @Transactional
    public CreateRoomResponse createRoom(CreateRoomRequest request) {
        Location location = locationRepository.findByCode(request.locationCode())
                .orElseThrow(() -> new LocationNotFoundException("Unknown location code: " + request.locationCode()));

        if (roomRepository.existsByLocationAndNameIgnoreCase(location, request.name())) {
            throw new DuplicateRoomException("Room '" + request.name() + "' already exists in " + request.locationCode());
        }

        Instant now = Instant.now();
        Room room = Room.builder()
                .id(UUID.randomUUID())
                .location(location)
                .name(request.name())
                .floor(request.floor())
                .capacity(request.capacity())
                .amenities(request.amenities() == null ? new String[0] : request.amenities().toArray(new String[0]))
                .active(true)
                .createdAt(now)
                .build();
        Room savedRoom = roomRepository.save(room);

        ZoneId zoneId = ZoneId.of(location.getTimezone());
        List<TimeSlot> slots = request.slots().stream()
                .map(window -> toTimeSlot(savedRoom, request.slotDate(), window, zoneId, now))
                .toList();
        slots = timeSlotRepository.saveAll(slots);

        List<SlotSummary> slotSummaries = slots.stream().map(this::toSlotSummary).toList();

        return new CreateRoomResponse(
                savedRoom.getId(),
                location.getCode(),
                savedRoom.getName(),
                savedRoom.getFloor(),
                savedRoom.getCapacity(),
                Arrays.asList(savedRoom.getAmenities()),
                savedRoom.isActive(),
                slotSummaries
        );
    }

    private TimeSlot toTimeSlot(Room room, LocalDate slotDate, SlotWindowRequest window, ZoneId zoneId, Instant now) {
        LocalTime startLocal = LocalTime.parse(window.localStartTime());
        LocalTime endLocal = LocalTime.parse(window.localEndTime());
        ZonedDateTime startZoned = ZonedDateTime.of(slotDate, startLocal, zoneId);
        ZonedDateTime endZoned = ZonedDateTime.of(slotDate, endLocal, zoneId);
        if (!endZoned.isAfter(startZoned)) {
            throw new IllegalArgumentException("Slot end time must be after start time: " + window);
        }
        return TimeSlot.builder()
                .id(UUID.randomUUID())
                .room(room)
                .slotDate(slotDate)
                .startTimeUtc(startZoned.toInstant())
                .endTimeUtc(endZoned.toInstant())
                .active(true)
                .createdAt(now)
                .build();
    }

    private SlotSummary toSlotSummary(TimeSlot slot) {
        return new SlotSummary(slot.getId(), slot.getSlotDate(), slot.getStartTimeUtc(), slot.getEndTimeUtc());
    }
}
