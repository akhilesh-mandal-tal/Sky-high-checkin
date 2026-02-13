package com.skyhigh.checkin.session;

import com.skyhigh.checkin.session.api.AddBaggageRequest;
import com.skyhigh.checkin.session.api.AddBaggageResponse;
import com.skyhigh.checkin.session.api.CancelCheckInResponse;
import com.skyhigh.checkin.session.api.ConfirmSeatResponse;
import com.skyhigh.checkin.session.api.PayBaggageFeeRequest;
import com.skyhigh.checkin.session.api.PayBaggageFeeResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/checkin")
public class CheckInController {
    private final CheckInService checkInService;

    public CheckInController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @PostMapping("/{sessionId}/confirm")
    public ConfirmSeatResponse confirmSeat(@PathVariable long sessionId) {
        return checkInService.confirmSeat(sessionId);
    }

    @PostMapping("/{sessionId}/cancel")
    public CancelCheckInResponse cancelSeat(@PathVariable long sessionId) {
        return checkInService.cancelCheckIn(sessionId);
    }

    @PostMapping("/{sessionId}/baggage")
    public AddBaggageResponse addBaggage(
            @PathVariable long sessionId,
            @Valid @RequestBody AddBaggageRequest request
    ) {
        return checkInService.addBaggage(sessionId, request.weightKg());
    }

    @PostMapping("/{sessionId}/payment")
    public PayBaggageFeeResponse payBaggageFee(
            @PathVariable long sessionId,
            @Valid @RequestBody PayBaggageFeeRequest request
    ) {
        return checkInService.payBaggageFee(sessionId);
    }
}
