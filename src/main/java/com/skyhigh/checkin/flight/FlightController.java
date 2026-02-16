package com.skyhigh.checkin.flight;

import com.skyhigh.checkin.seat.api.BrowseSeatMapResponse;
import com.skyhigh.checkin.seat.api.HoldSeatResponse;
import com.skyhigh.checkin.session.CheckInService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/flights")
public class FlightController {
    private final CheckInService checkInService;

    public FlightController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @GetMapping("/{flightId}/seats")
    public BrowseSeatMapResponse browseSeatMap(@PathVariable long flightId) {
        return checkInService.browseSeatMap(flightId);
    }

    @PostMapping("/{flightId}/sessions/{sessionId}/seats/{seatNumber}/hold")
    public HoldSeatResponse holdSeat(
            @PathVariable long flightId,
            @PathVariable long sessionId,
            @PathVariable String seatNumber
    ) {
        return checkInService.holdSeat(sessionId, flightId, seatNumber);
    }
}