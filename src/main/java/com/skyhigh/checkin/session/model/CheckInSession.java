package com.skyhigh.checkin.session.model;

public record CheckInSession(
        long id,
        String bookingId,
        long flightId,
        String passengerId,
        SessionStatus status,
        Integer baggageWeightKg,
        Integer excessFeeInr,
        String paymentId,
        String failureReason
) {
    public CheckInSession {
        if (bookingId == null || bookingId.isBlank()) {
            throw new IllegalArgumentException("bookingId is required");
        }
        if (passengerId == null || passengerId.isBlank()) {
            throw new IllegalArgumentException("passengerId is required");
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
        private String bookingId;
        private long flightId;
        private String passengerId;
        private SessionStatus status;
        private Integer baggageWeightKg;
        private Integer excessFeeInr;
        private String paymentId;
        private String failureReason;

        public Builder id(long id) {
            this.id = id;
            return this;
        }

        public Builder bookingId(String bookingId) {
            this.bookingId = bookingId;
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

        public Builder status(SessionStatus status) {
            this.status = status;
            return this;
        }

        public Builder baggageWeightKg(Integer baggageWeightKg) {
            this.baggageWeightKg = baggageWeightKg;
            return this;
        }

        public Builder excessFeeInr(Integer excessFeeInr) {
            this.excessFeeInr = excessFeeInr;
            return this;
        }

        public Builder paymentId(String paymentId) {
            this.paymentId = paymentId;
            return this;
        }

        public Builder failureReason(String failureReason) {
            this.failureReason = failureReason;
            return this;
        }

        public CheckInSession build() {
            return new CheckInSession(id, bookingId, flightId, passengerId, status, baggageWeightKg, excessFeeInr, paymentId, failureReason);
        }
    }
}
