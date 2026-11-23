package com.ds03.notification.notification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/notifications")
public class NotificationController {
    private final NotificationRepository repository;
    private final RestClient tripClient;

    public NotificationController(NotificationRepository repository,
            @Value("${app.services.trip-url}") String tripUrl) {
        this.repository = repository;
        this.tripClient = RestClient.create(tripUrl);
    }

    // Operational view contains event metadata only, never passenger or driver data.
    @GetMapping
    public List<NotificationView> recent() {
        return repository.findAllByOrderByCreatedAtDesc().stream().limit(20)
                .map(NotificationView::from).toList();
    }

    @GetMapping("/trip/{tripId}")
    public List<NotificationView> forTrip(@PathVariable UUID tripId,
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Cần đăng nhập");
        }
        try {
            // Trip Service checks whether this passenger or driver owns the trip.
            tripClient.get().uri("/api/v1/trips/{id}", tripId)
                    .header("Authorization", authorization).retrieve().toBodilessEntity();
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(HttpStatus.valueOf(ex.getStatusCode().value()),
                    "Không được xem thông báo của chuyến này");
        }
        return repository.findByTripId(tripId.toString()).stream()
                .map(NotificationView::from).toList();
    }

    public record NotificationView(String eventType, String correlationId, Instant createdAt) {
        static NotificationView from(Notification notification) {
            return new NotificationView(notification.getEventType(), notification.getCorrelationId(),
                    notification.getCreatedAt());
        }
    }
}
