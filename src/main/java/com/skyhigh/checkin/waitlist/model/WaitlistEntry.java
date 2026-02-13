package com.skyhigh.checkin.waitlist.model;

import java.time.OffsetDateTime;

public record WaitlistEntry(
        long id,
        long flightId,
        String seatNumber,
        long sessionId,
        WaitlistStatus status,
        OffsetDateTime createdAt
) {
    public WaitlistEntry {
        if (seatNumber == null || seatNumber.isBlank()) {
            throw new IllegalArgumentException("seatNumber is required");
        }
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long id;
        private long flightId;
        private String seatNumber;
        private long sessionId;
        private WaitlistStatus status;
        private OffsetDateTime createdAt;

        public Builder id(long id) {
            this.id = id;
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

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder status(WaitlistStatus status) {
            this.status = status;
            return this;
        }

        public Builder createdAt(OffsetDateTime createdAt) {
            this.createdAt = createdAt;
            return this;
        }

        public WaitlistEntry build() {
            return new WaitlistEntry(id, flightId, seatNumber, sessionId, status, createdAt);
        }
    }
}
