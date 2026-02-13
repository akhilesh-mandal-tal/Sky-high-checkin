package com.skyhigh.checkin.flight.model;

import java.time.OffsetDateTime;

public record Flight(
        long id,
        String code,
        OffsetDateTime departureTime,
        OffsetDateTime checkinOpen,
        OffsetDateTime checkinClose
) {
    public Flight {
        if (code == null || code.isBlank()) {
            throw new IllegalArgumentException("code is required");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long id;
        private String code;
        private OffsetDateTime departureTime;
        private OffsetDateTime checkinOpen;
        private OffsetDateTime checkinClose;

        public Builder id(long id) {
            this.id = id;
            return this;
        }

        public Builder code(String code) {
            this.code = code;
            return this;
        }

        public Builder departureTime(OffsetDateTime departureTime) {
            this.departureTime = departureTime;
            return this;
        }

        public Builder checkinOpen(OffsetDateTime checkinOpen) {
            this.checkinOpen = checkinOpen;
            return this;
        }

        public Builder checkinClose(OffsetDateTime checkinClose) {
            this.checkinClose = checkinClose;
            return this;
        }

        public Flight build() {
            return new Flight(id, code, departureTime, checkinOpen, checkinClose);
        }
    }
}
