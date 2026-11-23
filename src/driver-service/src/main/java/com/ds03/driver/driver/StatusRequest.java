package com.ds03.driver.driver;
import jakarta.validation.constraints.NotNull;
public record StatusRequest(@NotNull DriverStatus status) { }
