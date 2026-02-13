package com.skyhigh.checkin.integration.payment;

public record PaymentResult(
        PaymentStatus status,
        String paymentId,
        String errorCode,
        String message
) {
    public PaymentResult {
        if (status == null) {
            throw new IllegalArgumentException("status is required");
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private PaymentStatus status;
        private String paymentId;
        private String errorCode;
        private String message;

        public Builder status(PaymentStatus status) {
            this.status = status;
            return this;
        }

        public Builder paymentId(String paymentId) {
            this.paymentId = paymentId;
            return this;
        }

        public Builder errorCode(String errorCode) {
            this.errorCode = errorCode;
            return this;
        }

        public Builder message(String message) {
            this.message = message;
            return this;
        }

        public PaymentResult build() {
            return new PaymentResult(status, paymentId, errorCode, message);
        }
    }
}
