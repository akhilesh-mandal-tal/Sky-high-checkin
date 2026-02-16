package com.skyhigh.checkin.session.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record CreateSessionRequest(
        @NotBlank String bookingId,
        @NotNull long flightId,
        @NotBlank String passengerId
) {}