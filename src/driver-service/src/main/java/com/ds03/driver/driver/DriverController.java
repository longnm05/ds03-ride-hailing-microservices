package com.ds03.driver.driver;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/drivers")
public class DriverController {
    private final DriverApplicationService service;

    public DriverController(DriverApplicationService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<DriverResponse> create(@Valid @RequestBody CreateDriverRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        requireOwner(request.userId());
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, correlationId));
    }

    @GetMapping("/available")
    public List<DriverResponse> available() { return service.available(); }

    @GetMapping("/user/{userId}")
    public DriverResponse byUserId(@PathVariable UUID userId) {
        requireOwner(userId);
        return service.byUserId(userId);
    }

    @GetMapping("/{id}/public")
    public PublicDriverResponse publicProfile(@PathVariable UUID id) {
        DriverResponse driver = service.byId(id);
        return new PublicDriverResponse(driver.displayName(), driver.vehiclePlate());
    }

    @PutMapping("/{id}/status")
    public DriverResponse updateStatus(@PathVariable UUID id, @Valid @RequestBody StatusRequest request,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        requireOwner(service.byId(id).userId());
        return service.updateStatus(id, request.status(), correlationId);
    }

    @PutMapping("/{id}/location")
    public DriverResponse updateLocation(@PathVariable UUID id, @Valid @RequestBody LocationRequest request) {
        requireOwner(service.byId(id).userId());
        return service.updateLocation(id, request);
    }

    @PutMapping("/{id}/profile")
    public DriverResponse updateProfile(@PathVariable UUID id, @Valid @RequestBody UpdateDriverProfileRequest request) {
        requireOwner(service.byId(id).userId());
        return service.updateProfile(id, request);
    }

    @PostMapping("/{id}/reserve")
    public DriverResponse reserve(@PathVariable UUID id,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.reserve(id, correlationId);
    }

    @PostMapping("/{id}/release")
    public DriverResponse release(@PathVariable UUID id,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.release(id, correlationId);
    }

    private void requireOwner(UUID userId) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean internal = authentication.getAuthorities().stream().anyMatch(a -> a.getAuthority().equals("ROLE_SERVICE"));
        if (!internal && !userId.toString().equals(authentication.getName())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không được truy cập hồ sơ tài xế khác");
        }
    }
}
