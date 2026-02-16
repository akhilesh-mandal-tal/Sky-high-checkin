package com.skyhigh.checkin.session.api;

import com.skyhigh.checkin.session.model.SessionStatus;

public record CheckInSessionDetailsResponse(
        long sessionId,
        long flightId,
        String passengerId,
        String sessionStatus,
        BaggageDetails baggage,
        Integer amountDueInr // Only present if sessionStatus is WAITING_FOR_PAYMENT
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;
        private long flightId;
        private String passengerId;
        private String sessionStatus;
        private BaggageDetails baggage;
        private Integer amountDueInr;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder flightId(long flightId) {
            this.flightId = flightId;
            return this;
        }

        public Builder passengerId(String passengerId) {
            this.passengerId = passengerId;
            return this;
        }

        public Builder sessionStatus(String sessionStatus) {
            this.sessionStatus = sessionStatus;
            return this;
        }

        public Builder baggage(BaggageDetails baggage) {
            this.baggage = baggage;
            return this;
        }

        public Builder amountDueInr(Integer amountDueInr) {
            this.amountDueInr = amountDueInr;
            return this;
        }

        public CheckInSessionDetailsResponse build() {
            return new CheckInSessionDetailsResponse(sessionId, flightId, passengerId, sessionStatus, baggage, amountDueInr);
        }
    }

    public record BaggageDetails(
            Integer weightKg,
            Integer excessKg,
            Integer feeInr
    ) {
        public static Builder builder() {
            return new Builder();
        }

        public static final class Builder {
            private Integer weightKg;
            private Integer excessKg;
            private Integer feeInr;

            public Builder weightKg(Integer weightKg) {
                this.weightKg = weightKg;
                return this;
            }

            public Builder excessKg(Integer excessKg) {
                this.excessKg = excessKg;
                return this;
            }

            public Builder feeInr(Integer feeInr) {
                this.feeInr = feeInr;
                return this;
            }

            public BaggageDetails build() {
                return new BaggageDetails(weightKg, excessKg, feeInr);
            }
        }
    }
}
