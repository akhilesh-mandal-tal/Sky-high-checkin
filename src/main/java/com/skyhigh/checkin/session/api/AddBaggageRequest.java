package com.skyhigh.checkin.session.api;

import jakarta.validation.constraints.Min;

public record AddBaggageRequest(
        @Min(value = 0, message = "weightKg must be >= 0")
        int weightKg
) {
}
