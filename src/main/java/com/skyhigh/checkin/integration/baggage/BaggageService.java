package com.skyhigh.checkin.integration.baggage;

public interface BaggageService {
    BaggageValidationResult validate(int weightKg);
}
