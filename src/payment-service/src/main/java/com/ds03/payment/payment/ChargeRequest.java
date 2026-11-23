package com.ds03.payment;import jakarta.validation.constraints.*;import java.util.*;public record ChargeRequest(@NotNull UUID tripId,@Positive long amount,@NotNull Boolean simulateFailure){}
