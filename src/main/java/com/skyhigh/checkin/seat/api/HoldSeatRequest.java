package com.skyhigh.checkin.seat.api;

import jakarta.validation.constraints.NotBlank;

public record HoldSeatRequest(
        @NotBlank(message = "passengerId is required")
        String passengerId
) {
}
