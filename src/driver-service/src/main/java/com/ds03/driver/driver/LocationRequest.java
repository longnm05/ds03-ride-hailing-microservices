package com.ds03.driver.driver;
import jakarta.validation.constraints.*;
public record LocationRequest(@DecimalMin("-90.0") @DecimalMax("90.0") double latitude, @DecimalMin("-180.0") @DecimalMax("180.0") double longitude) { }
