package com.ds03.driver.driver;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "drivers")
public class Driver {
    @Id @GeneratedValue private UUID id;
    @Column(nullable = false, unique = true) private UUID userId;
    private String displayName;
    @Column(nullable = false) private String vehiclePlate;
    @Enumerated(EnumType.STRING) @Column(nullable = false) private DriverStatus status;
    @Column(nullable = false) private double latitude;
    @Column(nullable = false) private double longitude;
    @Version private long version;
    @Column(nullable = false) private Instant updatedAt;
    protected Driver() { }
    public Driver(UUID userId, String displayName, String vehiclePlate, double latitude, double longitude) {
        this.userId=userId;
        this.displayName=displayName == null || displayName.isBlank() ? "Tài xế " + vehiclePlate : displayName.trim();
        this.vehiclePlate=vehiclePlate; this.latitude=latitude; this.longitude=longitude; this.status=DriverStatus.OFFLINE;
    }
    @PrePersist @PreUpdate void updateTimestamp(){ updatedAt=Instant.now(); }
    public UUID getId(){return id;} public UUID getUserId(){return userId;} public String getDisplayName(){return displayName == null || displayName.isBlank() ? "Tài xế " + vehiclePlate : displayName;} public String getVehiclePlate(){return vehiclePlate;}
    public DriverStatus getStatus(){return status;} public double getLatitude(){return latitude;} public double getLongitude(){return longitude;} public long getVersion(){return version;}
    public void setDisplayName(String displayName){this.displayName=displayName.trim();} public void setStatus(DriverStatus status){this.status=status;} public void setLocation(double latitude,double longitude){this.latitude=latitude;this.longitude=longitude;}
}
