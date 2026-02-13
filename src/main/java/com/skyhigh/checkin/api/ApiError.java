package com.skyhigh.checkin.api;

import java.time.Instant;

public record ApiError(
        String errorCode,
        String message,
        Instant timestamp
) {
}
