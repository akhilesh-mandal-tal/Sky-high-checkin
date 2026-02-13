package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.seat.api.BrowseSeatMapResponse;
import com.skyhigh.checkin.seat.api.HoldSeatRequest;
import com.skyhigh.checkin.seat.api.HoldSeatResponse;
import com.skyhigh.checkin.session.CheckInService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/flights")
public class SeatController {
    private final CheckInService checkInService;

    public SeatController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @GetMapping("/{flightId}/seats")
    public BrowseSeatMapResponse browseSeatMap(@PathVariable long flightId) {
        return checkInService.browseSeatMap(flightId);
    }

    @PostMapping("/{flightId}/seats/{seatNumber}/hold")
    public HoldSeatResponse holdSeat(
            @PathVariable long flightId,
            @PathVariable String seatNumber,
            @Valid @RequestBody HoldSeatRequest request
    ) {
        return checkInService.holdSeat(flightId, seatNumber, request.passengerId());
    }
}
