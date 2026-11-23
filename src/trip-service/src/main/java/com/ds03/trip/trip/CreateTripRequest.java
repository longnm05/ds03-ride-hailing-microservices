package com.ds03.trip.trip;
import jakarta.validation.constraints.*; import java.util.UUID;
public record CreateTripRequest(@NotNull UUID passengerId,@DecimalMin("-90.0") @DecimalMax("90.0") double pickupLatitude,@DecimalMin("-180.0") @DecimalMax("180.0") double pickupLongitude,@DecimalMin("-90.0") @DecimalMax("90.0") double destinationLatitude,@DecimalMin("-180.0") @DecimalMax("180.0") double destinationLongitude,PaymentMethod paymentMethod){}
