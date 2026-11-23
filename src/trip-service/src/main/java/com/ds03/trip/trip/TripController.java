package com.ds03.trip.trip;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/trips")
public class TripController {
    private final TripApplicationService service;
    private final RestClient driverClient;
    private final String internalKey;

    public TripController(TripApplicationService service,
            @Value("${app.services.driver-url}") String driverUrl,
            @Value("${app.security.internal-key}") String internalKey) {
        this.service = service;
        this.driverClient = RestClient.create(driverUrl);
        this.internalKey = internalKey;
    }

    @PostMapping
    public ResponseEntity<TripResponse> create(@Valid @RequestBody CreateTripRequest request,
            @RequestHeader("Idempotency-Key") String key,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlation) {
        if (!request.passengerId().toString().equals(current().getName())) forbidden();
        String effectiveCorrelation = correlation == null || correlation.isBlank()
                ? UUID.randomUUID().toString() : correlation;
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, key, effectiveCorrelation));
    }

    @GetMapping("/{id}")
    public TripResponse get(@PathVariable UUID id) {
        TripResponse trip = service.get(id);
        if (!internal()) {
            boolean passenger = hasRole("PASSENGER") && trip.passengerId().toString().equals(current().getName());
            boolean driver = hasRole("DRIVER") && trip.driverId() != null
                    && trip.driverId().equals(currentDriverId());
            if (!passenger && !driver) forbidden();
        }
        return trip;
    }

    @GetMapping("/driver/{driverId}/active")
    public List<TripResponse> activeForDriver(@PathVariable UUID driverId) {
        requireDriver(driverId);
        return service.activeForDriver(driverId);
    }

    @PutMapping("/{id}/driver-assignment")
    public TripResponse assignDriver(@PathVariable UUID id, @Valid @RequestBody AssignDriverRequest request) {
        return service.assignDriver(id, request.driverId());
    }

    @PutMapping("/{id}/no-driver")
    public TripResponse noDriver(@PathVariable UUID id,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.noDriver(id, correlationId);
    }

    @PostMapping("/{id}/accept")
    public TripResponse accept(@PathVariable UUID id) {
        requireAssignedDriver(id);
        return service.accept(id);
    }

    @PostMapping("/{id}/reject")
    public TripResponse reject(@PathVariable UUID id,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        requireAssignedDriver(id);
        return service.reject(id, correlationId);
    }

    @PostMapping("/{id}/complete")
    public TripResponse complete(@PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean simulatePaymentFailure,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        requireAssignedDriver(id);
        return service.complete(id, simulatePaymentFailure, correlationId);
    }

    private void requireAssignedDriver(UUID tripId) {
        UUID assigned = service.get(tripId).driverId();
        if (assigned == null) forbidden();
        requireDriver(assigned);
    }

    private void requireDriver(UUID driverId) {
        if (!driverId.equals(currentDriverId())) forbidden();
    }

    private UUID currentDriverId() {
        try {
            DriverId response = driverClient.get().uri("/api/v1/drivers/user/{userId}", current().getName())
                    .header("X-Internal-Service-Key", internalKey).retrieve().body(DriverId.class);
            if (response != null) return response.id();
        } catch (RuntimeException ignored) { }
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Chưa có hồ sơ tài xế hợp lệ");
    }

    private Authentication current() { return SecurityContextHolder.getContext().getAuthentication(); }
    private boolean hasRole(String role) {
        return current().getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_" + role));
    }
    private boolean internal() { return hasRole("SERVICE"); }
    private void forbidden() { throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không được truy cập chuyến này"); }
    private record DriverId(UUID id) { }
}
