package com.ds03.trip.trip;
import jakarta.validation.constraints.NotNull; import java.util.UUID;
public record AssignDriverRequest(@NotNull UUID driverId) { }
