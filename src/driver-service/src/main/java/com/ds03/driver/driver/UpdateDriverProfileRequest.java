package com.ds03.driver.driver;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UpdateDriverProfileRequest(@NotBlank @Size(max = 100) String displayName) { }
