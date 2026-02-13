package com.skyhigh.checkin.session.api;

public record ConfirmSeatResponse(
        long sessionId,
        String seatState,
        String sessionState,
        String message
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;
        private String seatState;
        private String sessionState;
        private String message;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder seatState(String seatState) {
            this.seatState = seatState;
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

        public ConfirmSeatResponse build() {
            return new ConfirmSeatResponse(sessionId, seatState, sessionState, message);
        }
    }
}
