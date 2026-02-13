package com.skyhigh.checkin.session.api;

import jakarta.validation.constraints.NotBlank;

public record PayBaggageFeeRequest(
        @NotBlank(message = "paymentMethod is required")
        String paymentMethod
) {
}
