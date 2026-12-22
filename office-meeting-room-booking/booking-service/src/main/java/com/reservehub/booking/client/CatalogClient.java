package com.reservehub.booking.client;

import com.reservehub.booking.error.CatalogUnavailableException;
import com.reservehub.booking.error.RoomSlotNotFoundException;
import com.reservehub.booking.error.SlotNotBookableException;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.util.UUID;

/**
 * Synchronous slot validation against room-catalog-service, executed outside any database
 * transaction so HikariCP connections are never held open during inter-service network I/O.
 */
@Component
public class CatalogClient {

    private final RestClient restClient;

    public CatalogClient(RestClient catalogRestClient) {
        this.restClient = catalogRestClient;
    }

    public CatalogSlotValidation validateSlot(UUID roomId, UUID slotId) {
        CatalogSlotValidation validation;
        try {
            validation = restClient.get()
                    .uri("/api/rooms/{roomId}/slots/{slotId}", roomId, slotId)
                    .retrieve()
                    .body(CatalogSlotValidation.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode() == HttpStatusCode.valueOf(404)) {
                throw new RoomSlotNotFoundException("Unknown room or slot: " + roomId + "/" + slotId);
            }
            throw new CatalogUnavailableException("room-catalog-service returned " + ex.getStatusCode(), ex);
        } catch (ResourceAccessException ex) {
            throw new CatalogUnavailableException("room-catalog-service timed out or is unreachable", ex);
        }

        if (validation == null) {
            throw new RoomSlotNotFoundException("Unknown room or slot: " + roomId + "/" + slotId);
        }
        if (!validation.roomActive() || !validation.slotActive()) {
            throw new SlotNotBookableException("Room or slot is inactive");
        }
        if (!validation.endTimeUtc().isAfter(Instant.now())) {
            throw new SlotNotBookableException("Slot end time is in the past");
        }
        return validation;
    }
}
