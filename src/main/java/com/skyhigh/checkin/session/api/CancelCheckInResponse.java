package com.skyhigh.checkin.session.api;

public record CancelCheckInResponse(
        long sessionId,
        String cancelledSeatNumber,
        String cancellationStatus,
        String message
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;
        private String cancelledSeatNumber;
        private String cancellationStatus;
        private String message;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public Builder cancelledSeatNumber(String cancelledSeatNumber) {
            this.cancelledSeatNumber = cancelledSeatNumber;
            return this;
        }

        public Builder cancellationStatus(String cancellationStatus) {
            this.cancellationStatus = cancellationStatus;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public CancelCheckInResponse build() {
            return new CancelCheckInResponse(sessionId, cancelledSeatNumber, cancellationStatus, message);
        }
    }
}
