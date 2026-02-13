package com.skyhigh.checkin.session.api;

public record PayBaggageFeeResponse(
        long sessionId,
        String paymentStatus,
        String paymentId,
        String sessionState,
        String message
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;
        private String paymentStatus;
        private String paymentId;
        private String sessionState;
        private String message;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder paymentStatus(String paymentStatus) {
            this.paymentStatus = paymentStatus;
            return this;
        }

        public Builder paymentId(String paymentId) {
            this.paymentId = paymentId;
            return this;
        }

        public Builder sessionState(String sessionState) {
            this.sessionState = sessionState;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public PayBaggageFeeResponse build() {
            return new PayBaggageFeeResponse(sessionId, paymentStatus, paymentId, sessionState, message);
        }
    }
}
