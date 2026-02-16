package com.skyhigh.checkin.session;

import com.skyhigh.checkin.session.api.AddBaggageRequest;
import com.skyhigh.checkin.session.api.AddBaggageResponse;
import com.skyhigh.checkin.session.api.CancelCheckInResponse;
import com.skyhigh.checkin.session.api.ConfirmSeatResponse;
import com.skyhigh.checkin.session.api.PayBaggageFeeRequest;
import com.skyhigh.checkin.session.api.PayBaggageFeeResponse;
import com.skyhigh.checkin.session.api.CheckInSessionDetailsResponse;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CheckInController {
    private final CheckInService checkInService;

    public CheckInController(CheckInService checkInService) {
        this.checkInService = checkInService;
    }

    @PostMapping("/checkin/session")
    public CreateSessionResponse createSession(@Valid @RequestBody CreateSessionRequest request) {
        long sessionId = checkInService.createOrGetSession(request.bookingId(), request.flightId(), request.passengerId());
        return CreateSessionResponse.builder().sessionId(sessionId).build();
    }

    @GetMapping("/checkin/{sessionId}")
    public CheckInSessionDetailsResponse getCheckInSessionDetails(@PathVariable long sessionId) {
        return checkInService.getCheckInSessionDetails(sessionId);
    }

    @PostMapping("/checkin/{sessionId}/confirm")
    public ConfirmSeatResponse confirmSeat(@PathVariable long sessionId) {
        return checkInService.confirmSeat(sessionId);
    }

    @PostMapping("/checkin/{sessionId}/cancel")
    public CancelCheckInResponse cancelSeat(@PathVariable long sessionId) {
        return checkInService.cancelCheckIn(sessionId);
    }

    @PostMapping("/checkin/{sessionId}/baggage")
    public AddBaggageResponse addBaggage(
            @PathVariable long sessionId,
            @Valid @RequestBody AddBaggageRequest request
    ) {
        return checkInService.addBaggage(sessionId, request.weightKg());
    }

    @PostMapping("/checkin/{sessionId}/payment")
    public PayBaggageFeeResponse payBaggageFee(
            @PathVariable long sessionId,
            @Valid @RequestBody PayBaggageFeeRequest request
    ) {
        return checkInService.payBaggageFee(sessionId);
    }
}
