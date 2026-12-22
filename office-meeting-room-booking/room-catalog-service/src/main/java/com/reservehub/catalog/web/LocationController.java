package com.reservehub.catalog.web;

import com.reservehub.catalog.error.UnauthorizedException;
import com.reservehub.catalog.security.CurrentUserContext;
import com.reservehub.catalog.service.RoomCatalogService;
import com.reservehub.catalog.web.dto.LocationResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/locations")
public class LocationController {

    private final RoomCatalogService roomCatalogService;

    public LocationController(RoomCatalogService roomCatalogService) {
        this.roomCatalogService = roomCatalogService;
    }

    @GetMapping
    public ResponseEntity<List<LocationResponse>> listLocations() {
        if (CurrentUserContext.get() == null) {
            throw new UnauthorizedException("Missing trusted identity headers");
        }
        return ResponseEntity.ok(roomCatalogService.listLocations());
    }
}
