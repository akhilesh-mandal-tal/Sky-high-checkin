package com.skyhigh.checkin.waitlist.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record JoinWaitlistRequest(
        @NotBlank(message = "seatNumber is required")
        String seatNumber,
        @NotNull(message = "sessionId is required")
        Long sessionId
) {
}
