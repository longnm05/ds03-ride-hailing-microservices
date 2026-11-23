package com.ds03.trip.trip;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="trips", uniqueConstraints=@UniqueConstraint(name="uk_trip_idempotency",columnNames="idempotencyKey"))
public class Trip {
 @Id @GeneratedValue private UUID id; @Column(nullable=false) private UUID passengerId; @Column(nullable=false,length=100) private String idempotencyKey;
 @Enumerated(EnumType.STRING) @Column(nullable=false) private TripStatus status;
 @Enumerated(EnumType.STRING) private PaymentMethod paymentMethod;
 @Column(nullable=false) private double pickupLatitude; @Column(nullable=false) private double pickupLongitude; @Column(nullable=false) private double destinationLatitude; @Column(nullable=false) private double destinationLongitude; @Column(nullable=false) private long fare;
 private UUID driverId; private String cancellationReason; @Column(nullable=false) private Instant createdAt; @Version private long version;
 protected Trip(){}
 public Trip(UUID passengerId,String key,double pLat,double pLng,double dLat,double dLng,long fare,PaymentMethod paymentMethod){this.passengerId=passengerId;this.idempotencyKey=key;this.pickupLatitude=pLat;this.pickupLongitude=pLng;this.destinationLatitude=dLat;this.destinationLongitude=dLng;this.fare=fare;this.paymentMethod=paymentMethod;this.status=TripStatus.REQUESTED;this.createdAt=Instant.now();}
 public UUID getId(){return id;} public UUID getPassengerId(){return passengerId;} public TripStatus getStatus(){return status;} public PaymentMethod getPaymentMethod(){return paymentMethod==null?PaymentMethod.PAY_LATER:paymentMethod;} public UUID getDriverId(){return driverId;} public String getCancellationReason(){return cancellationReason;} public double getPickupLatitude(){return pickupLatitude;} public double getPickupLongitude(){return pickupLongitude;} public double getDestinationLatitude(){return destinationLatitude;} public double getDestinationLongitude(){return destinationLongitude;} public long getFare(){return fare;} public long getVersion(){return version;}
 public void assignDriver(UUID driverId){this.driverId=driverId;this.status=TripStatus.DRIVER_ASSIGNED;} public void accept(){this.status=TripStatus.DRIVER_ACCEPTED;} public void complete(){this.status=TripStatus.COMPLETED;} public void cancel(String reason){this.status=TripStatus.CANCELLED;this.cancellationReason=reason;}
}
