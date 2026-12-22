package com.reservehub.catalog.web;

import com.reservehub.catalog.error.ForbiddenException;
import com.reservehub.catalog.error.UnauthorizedException;
import com.reservehub.catalog.security.CurrentUserContext;
import com.reservehub.catalog.security.RequestPrincipal;
import com.reservehub.catalog.service.RoomCatalogService;
import com.reservehub.catalog.web.dto.CreateRoomRequest;
import com.reservehub.catalog.web.dto.CreateRoomResponse;
import com.reservehub.catalog.web.dto.RoomsResponse;
import com.reservehub.catalog.web.dto.SlotValidationResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.UUID;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomCatalogService roomCatalogService;

    public RoomController(RoomCatalogService roomCatalogService) {
        this.roomCatalogService = roomCatalogService;
    }

    @GetMapping
    public ResponseEntity<RoomsResponse> listRooms(
            @RequestParam("location") String location,
            @RequestParam("date") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        requireAuthenticated();
        return ResponseEntity.ok(roomCatalogService.listRooms(location, date));
    }

    /**
     * Called synchronously by booking-service (service-to-service, not via the browser),
     * so it is intentionally not gated behind the employee/admin identity headers.
     */
    @GetMapping("/{roomId}/slots/{slotId}")
    public ResponseEntity<SlotValidationResponse> validateSlot(
            @PathVariable UUID roomId,
            @PathVariable UUID slotId) {
        return ResponseEntity.ok(roomCatalogService.validateSlot(roomId, slotId));
    }

    @PostMapping
    public ResponseEntity<CreateRoomResponse> createRoom(@Valid @RequestBody CreateRoomRequest request) {
        requireAdmin();
        CreateRoomResponse response = roomCatalogService.createRoom(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    private void requireAuthenticated() {
        if (CurrentUserContext.get() == null) {
            throw new UnauthorizedException("Missing trusted identity headers");
        }
    }

    private void requireAdmin() {
        RequestPrincipal principal = CurrentUserContext.get();
        if (principal == null) {
            throw new UnauthorizedException("Missing trusted identity headers");
        }
        if (!principal.isAdmin()) {
            throw new ForbiddenException("Only OFFICE_ADMIN may create rooms");
        }
    }
}
