package com.skyhigh.checkin.session.api;

public record CancelCheckInResponse(
        long sessionId,
        String releasedSeatNumber,
        String seatState,
        String sessionState,
        String message
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;
        private String releasedSeatNumber;
        private String seatState;
        private String sessionState;
        private String message;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder releasedSeatNumber(String releasedSeatNumber) {
            this.releasedSeatNumber = releasedSeatNumber;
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

        public CancelCheckInResponse build() {
            return new CancelCheckInResponse(sessionId, releasedSeatNumber, seatState, sessionState, message);
        }
    }
}
