package com.skyhigh.checkin.seat;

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
public class SeatController {
    private final CheckInService checkInService;

    public SeatController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @GetMapping("/{flightId}/passengers/{passengerId}/seats")
    public BrowseSeatMapResponse browseSeatMap(@PathVariable long flightId, @PathVariable String passengerId) {
        return checkInService.browseSeatMap(flightId, passengerId);
    }

    @PostMapping("/{flightId}/passengers/{passengerId}/seats/{seatNumber}/hold")
    public HoldSeatResponse holdSeat(
            @PathVariable long flightId,
            @PathVariable String passengerId,
            @PathVariable String seatNumber
    ) {
        return checkInService.holdSeat(flightId, seatNumber, passengerId);
    }
}
