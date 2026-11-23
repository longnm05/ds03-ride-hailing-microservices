package com.ds03.driver.driver;
import java.util.UUID;
public record DriverResponse(UUID id, UUID userId, String displayName, String vehiclePlate, DriverStatus status, double latitude, double longitude, long version) {
    static DriverResponse from(Driver driver) { return new DriverResponse(driver.getId(),driver.getUserId(),driver.getDisplayName(),driver.getVehiclePlate(),driver.getStatus(),driver.getLatitude(),driver.getLongitude(),driver.getVersion()); }
}
