package com.skyhigh.checkin.session.api;

public record CreateSessionResponse(
        long sessionId
) {
    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long sessionId;

        public Builder sessionId(long sessionId) {
            this.sessionId = sessionId;
            return this;
        }

        public CreateSessionResponse build() {
            return new CreateSessionResponse(sessionId);
        }
    }
}