package com.skyhigh.checkin.seat.api;

import java.time.OffsetDateTime;

public record HoldSeatResponse(
        long sessionId,
        long flightId,
        String seatNumber,
        String state,
        OffsetDateTime holdExpiresAt,
        String sessionState
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;
        private long flightId;
        private String seatNumber;
        private String state;
        private OffsetDateTime holdExpiresAt;
        private String sessionState;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder flightId(long flightId) {
            this.flightId = flightId;
            return this;
        }

        public Builder seatNumber(String seatNumber) {
            this.seatNumber = seatNumber;
            return this;
        }

        public Builder state(String state) {
            this.state = state;
            return this;
        }

        public Builder holdExpiresAt(OffsetDateTime holdExpiresAt) {
            this.holdExpiresAt = holdExpiresAt;
            return this;
        }

        public Builder sessionState(String sessionState) {
            this.sessionState = sessionState;
            return this;
        }

        public HoldSeatResponse build() {
            return new HoldSeatResponse(sessionId, flightId, seatNumber, state, holdExpiresAt, sessionState);
        }
    }
}
