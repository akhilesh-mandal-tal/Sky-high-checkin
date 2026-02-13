package com.skyhigh.checkin.integration.payment;

public interface PaymentGateway {
    PaymentResult processPayment(PaymentRequest request);
}
