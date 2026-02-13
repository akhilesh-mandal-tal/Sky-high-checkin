package com.skyhigh.checkin.integration.baggage;

public record BaggageValidationResult(
        int weightKg,
        boolean paymentRequired,
        int excessKg,
        int feeInr
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private int weightKg;
        private boolean paymentRequired;
        private int excessKg;
        private int feeInr;

        public Builder weightKg(int weightKg) {
            this.weightKg = weightKg;
            return this;
        }

        public Builder paymentRequired(boolean paymentRequired) {
            this.paymentRequired = paymentRequired;
            return this;
        }

        public Builder excessKg(int excessKg) {
            this.excessKg = excessKg;
            return this;
        }

        public Builder feeInr(int feeInr) {
            this.feeInr = feeInr;
            return this;
        }

        public BaggageValidationResult build() {
            return new BaggageValidationResult(weightKg, paymentRequired, excessKg, feeInr);
        }
    }
}
