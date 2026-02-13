package com.skyhigh.checkin.integration.payment;

import java.time.Clock;
import java.time.Instant;
import java.util.Random;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class MockPaymentGateway implements PaymentGateway {
    private static final int SUCCESS_PERCENTAGE = 80;
    private final Random random;

    public MockPaymentGateway(Clock clock) {
        long seed = Instant.now(clock).toEpochMilli();
        this.random = new Random(seed);
    }

    @Override
    public PaymentResult processPayment(PaymentRequest request) {
        int value = random.nextInt(100);
        if (value < SUCCESS_PERCENTAGE) {
            return PaymentResult.builder()
                    .status(PaymentStatus.SUCCESS)
                    .paymentId("PAY-" + UUID.randomUUID())
                    .errorCode(null)
                    .message("Payment processed successfully.")
                    .build();
        }
        return PaymentResult.builder()
                .status(PaymentStatus.FAILED)
                .paymentId(null)
                .errorCode("PAYMENT_DECLINED")
                .message("Mock payment failed.")
                .build();
    }
}
