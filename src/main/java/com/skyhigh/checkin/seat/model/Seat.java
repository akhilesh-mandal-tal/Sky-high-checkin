package com.skyhigh.checkin.seat.model;

import java.time.OffsetDateTime;

public record Seat(
        long id,
        long flightId,
        String seatNumber,
        SeatState state,
        Long heldBySessionId,
        OffsetDateTime holdExpiresAt,
        Long confirmedSessionId,
        long version
) {
    public Seat {
        if (seatNumber == null || seatNumber.isBlank()) {
            throw new IllegalArgumentException("seatNumber is required");
        }
        if (state == null) {
            throw new IllegalArgumentException("state is required");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long id;
        private long flightId;
        private String seatNumber;
        private SeatState state;
        private Long heldBySessionId;
        private OffsetDateTime holdExpiresAt;
        private Long confirmedSessionId;
        private long version;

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

        public Builder state(SeatState state) {
            this.state = state;
            return this;
        }

        public Builder heldBySessionId(Long heldBySessionId) {
            this.heldBySessionId = heldBySessionId;
            return this;
        }

        public Builder holdExpiresAt(OffsetDateTime holdExpiresAt) {
            this.holdExpiresAt = holdExpiresAt;
            return this;
        }

        public Builder confirmedSessionId(Long confirmedSessionId) {
            this.confirmedSessionId = confirmedSessionId;
            return this;
        }

        public Builder version(long version) {
            this.version = version;
            return this;
        }

        public Seat build() {
            return new Seat(id, flightId, seatNumber, state, heldBySessionId, holdExpiresAt, confirmedSessionId, version);
        }
    }
}
