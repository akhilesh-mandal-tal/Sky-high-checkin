package com.skyhigh.checkin.waitlist;

import com.skyhigh.checkin.session.CheckInService;
import com.skyhigh.checkin.waitlist.api.JoinWaitlistRequest;
import com.skyhigh.checkin.waitlist.api.JoinWaitlistResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/flights")
public class WaitlistController {
    private final CheckInService checkInService;

    public WaitlistController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @PostMapping("/{flightId}/waitlist")
    public JoinWaitlistResponse joinWaitlist(
            @PathVariable long flightId,
            @Valid @RequestBody JoinWaitlistRequest request
    ) {
        return checkInService.joinWaitlist(flightId, request.seatNumber(), request.sessionId());
    }
}
