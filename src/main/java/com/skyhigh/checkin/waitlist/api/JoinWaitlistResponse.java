package com.skyhigh.checkin.waitlist.api;

public record JoinWaitlistResponse(
        long waitlistEntryId,
        long sessionId,
        long flightId,
        String seatNumber,
        String waitlistStatus,
        String message
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long waitlistEntryId;
        private long sessionId;
        private long flightId;
        private String seatNumber;
        private String waitlistStatus;
        private String message;

        public Builder waitlistEntryId(long waitlistEntryId) {
            this.waitlistEntryId = waitlistEntryId;
            return this;
        }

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

        public Builder waitlistStatus(String waitlistStatus) {
            this.waitlistStatus = waitlistStatus;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public JoinWaitlistResponse build() {
            return new JoinWaitlistResponse(waitlistEntryId, sessionId, flightId, seatNumber, waitlistStatus, message);
        }
    }
}
