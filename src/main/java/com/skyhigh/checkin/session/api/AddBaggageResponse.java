package com.skyhigh.checkin.session.api;

public record AddBaggageResponse(
        long sessionId,
        int weightKg,
        int excessKg,
        int feeInr,
        String sessionState
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;
        private int weightKg;
        private int excessKg;
        private int feeInr;
        private String sessionState;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder weightKg(int weightKg) {
            this.weightKg = weightKg;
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

        public Builder sessionState(String sessionState) {
            this.sessionState = sessionState;
            return this;
        }

        public AddBaggageResponse build() {
            return new AddBaggageResponse(sessionId, weightKg, excessKg, feeInr, sessionState);
        }
    }
}
