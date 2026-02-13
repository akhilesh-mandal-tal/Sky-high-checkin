package com.skyhigh.checkin.seat.api;

import java.time.OffsetDateTime;
import java.util.List;

public record BrowseSeatMapResponse(
        long flightId,
        List<SeatMapSeatView> seats
) {
    public record SeatMapSeatView(
            String seatNumber,
            String seatState,
            OffsetDateTime holdExpiresAt
    ) {
    }
}
