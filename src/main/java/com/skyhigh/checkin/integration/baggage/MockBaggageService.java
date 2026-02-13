package com.skyhigh.checkin.integration.baggage;

import org.springframework.stereotype.Component;

@Component
public class MockBaggageService implements BaggageService {
    private static final int MAX_ALLOWED_KG = 25;
    private static final int EXTRA_FEE_PER_KG_INR = 500;

    @Override
    public BaggageValidationResult validate(int weightKg) {
        if (weightKg <= MAX_ALLOWED_KG) {
            return BaggageValidationResult.builder()
                    .weightKg(weightKg)
                    .paymentRequired(false)
                    .excessKg(0)
                    .feeInr(0)
                    .build();
        }
        int excessKg = weightKg - MAX_ALLOWED_KG;
        return BaggageValidationResult.builder()
                .weightKg(weightKg)
                .paymentRequired(true)
                .excessKg(excessKg)
                .feeInr(excessKg * EXTRA_FEE_PER_KG_INR)
                .build();
    }
}
