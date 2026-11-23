package com.ds03.driver.driver;
import jakarta.validation.constraints.*;
import java.util.UUID;
public record CreateDriverRequest(@NotNull UUID userId, @Size(max = 100) String displayName, @NotBlank String vehiclePlate, @DecimalMin("-90.0") @DecimalMax("90.0") double latitude, @DecimalMin("-180.0") @DecimalMax("180.0") double longitude) { }
