package com.skyhigh.checkin.integration.payment;

public record PaymentRequest(
        long sessionId,
        String passengerId,
        int amountInr
) {
}
