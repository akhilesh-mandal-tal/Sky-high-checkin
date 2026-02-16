package com.skyhigh.checkin.session;

import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.seat.SeatRepository;
import com.skyhigh.checkin.seat.api.BrowseSeatMapResponse;
import com.skyhigh.checkin.seat.api.HoldSeatResponse;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.api.AddBaggageResponse;
import com.skyhigh.checkin.session.api.CancelCheckInResponse;
import com.skyhigh.checkin.session.api.ConfirmSeatResponse;
import com.skyhigh.checkin.session.api.PayBaggageFeeResponse;
import com.skyhigh.checkin.session.api.CheckInSessionDetailsResponse;
import com.skyhigh.checkin.session.model.CheckInSession;
import com.skyhigh.checkin.session.model.SessionStatus;
import com.skyhigh.checkin.waitlist.WaitlistService;
import com.skyhigh.checkin.waitlist.api.JoinWaitlistResponse;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckInService {
    private FlightRepository flightRepository;
    private SeatRepository seatRepository;
    private CheckInSessionRepository sessionRepository;
    private WaitlistService waitlistService;
    private BaggagePaymentService baggagePaymentService;
    private Clock clock = Clock.systemUTC();
    private long holdTtlSeconds = 120;

    @Autowired
    public void setFlightRepository(FlightRepository flightRepository) {
        this.flightRepository = flightRepository;
    }

    @Autowired
    public void setSeatRepository(SeatRepository seatRepository) {
        this.seatRepository = seatRepository;
    }

    @Autowired
    public void setSessionRepository(CheckInSessionRepository sessionRepository) {
        this.sessionRepository = sessionRepository;
    }

    @Autowired
    public void setWaitlistService(WaitlistService waitlistService) {
        this.waitlistService = waitlistService;
    }

    @Autowired
    public void setBaggagePaymentService(BaggagePaymentService baggagePaymentService) {
        this.baggagePaymentService = baggagePaymentService;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        this.clock = clock;
    }

    @Value("${skyhigh.hold.ttl-seconds:120}")
    public void setHoldTtlSeconds(long holdTtlSeconds) {
        this.holdTtlSeconds = holdTtlSeconds;
    }

    public long createOrGetSession(String bookingId, long flightId, String passengerId) {
        return sessionRepository.findByBookingId(bookingId)
                .map(CheckInSession::id)
                .orElseGet(() -> {
                    ensureFlightExists(flightId);
                    return sessionRepository.createSession(bookingId, flightId, passengerId);
                });
    }

    public BrowseSeatMapResponse browseSeatMap(long flightId) {
        ensureFlightExists(flightId);
        List<BrowseSeatMapResponse.SeatMapSeatView> seats = seatRepository.findByFlight(flightId).stream()
                .map(seat -> {
                    String seatStateForPassenger = seat.state().name();
                    // If the seat is AVAILABLE but was cancelled by the current session, show it as CANCELLED to this passenger.
                    // This logic assumes we have a way to know the 'current session' without passing it as a parameter.
                    // For a seat map API, this might not be necessary, or could be handled by a different mechanism (e.g., a cookie or header).
                    // For now, I'll remove the sessionId check here as it's no longer part of the public API.
                    return new BrowseSeatMapResponse.SeatMapSeatView(
                        seat.seatNumber(),
                        seatStateForPassenger,
                        seat.holdExpiresAt()
                );})
                .toList();
        return new BrowseSeatMapResponse(flightId, seats);
    }

    @Transactional
    public HoldSeatResponse holdSeat(long sessionId, long flightId, String seatNumber) {
        ensureFlightExists(flightId);
        CheckInSession session = getSession(sessionId);
        if (session.status() == SessionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_COMPLETED", "Completed session cannot hold another seat.");
        }

        // Check if the seat was previously cancelled by this session
        Seat targetSeat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElse(null);
        if (targetSeat != null && targetSeat.state() == SeatState.AVAILABLE && targetSeat.cancelledBySessionId() != null && targetSeat.cancelledBySessionId().equals(sessionId)) {
            throw new ApiException(HttpStatus.CONFLICT, "SEAT_CANCELLED", "This session has previously cancelled a seat. A new booking is required to hold a seat.");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        Seat existingHeld = seatRepository.findByHeldSessionId(sessionId).orElse(null);
        if (existingHeld != null && existingHeld.holdExpiresAt() != null && existingHeld.holdExpiresAt().isAfter(now)) {
            if (!existingHeld.seatNumber().equals(seatNumber)) {
                throw new ApiException(HttpStatus.CONFLICT, "ALREADY_HOLDING_SEAT", "Session already holds another seat.");
            }
            return HoldSeatResponse.builder()
                    .sessionId(sessionId)
                    .flightId(flightId)
                    .seatNumber(existingHeld.seatNumber())
                    .state(existingHeld.state().name())
                    .holdExpiresAt(existingHeld.holdExpiresAt())
                    .sessionState(session.status().name())
                    .build();
        }
        if (existingHeld != null) {
            seatRepository.releaseHeldSeat(existingHeld.id(), sessionId);
        }

        OffsetDateTime holdExpiresAt = now.plusSeconds(holdTtlSeconds);
        int updated = seatRepository.holdSeatIfAvailableOrExpired(flightId, seatNumber, sessionId, holdExpiresAt, now);
        if (updated == 0) {
            throw new ApiException(HttpStatus.CONFLICT, "SEAT_UNAVAILABLE", "Seat is not available for hold.");
        }
        sessionRepository.updateStatus(sessionId, SessionStatus.IN_PROGRESS);
        return HoldSeatResponse.builder()
                .sessionId(sessionId)
                .flightId(flightId)
                .seatNumber(seatNumber)
                .state(SeatState.HELD.name())
                .holdExpiresAt(holdExpiresAt)
                .sessionState(SessionStatus.IN_PROGRESS.name())
                .build();
    }

    @Transactional
    public ConfirmSeatResponse confirmSeat(long sessionId) {
        CheckInSession session = getSession(sessionId);

        // Idempotency: If already completed, return success
        if (session.status() == SessionStatus.COMPLETED) {
            Seat confirmedSeat = seatRepository.findByConfirmedSessionId(sessionId).orElse(null);
            if (confirmedSeat != null) {
                return ConfirmSeatResponse.builder()
                        .sessionId(sessionId)
                        .seatState(SeatState.CONFIRMED.name())
                        .sessionState(SessionStatus.COMPLETED.name())
                        .message("Seat already confirmed.")
                        .build();
            }
        }

        if (session.status() == SessionStatus.WAITING_FOR_PAYMENT) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PAYMENT_REQUIRED", "Complete baggage payment before confirmation.");
        }
        if (session.status() == SessionStatus.FAILED) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "PAYMENT_FAILED", "Payment failed for this session.");
        }

        OffsetDateTime now = OffsetDateTime.now(clock);
        int updated = seatRepository.confirmHeldSeat(sessionId, now);
        if (updated == 0) {
            Seat heldSeat = seatRepository.findByHeldSessionId(sessionId).orElse(null);
            if (heldSeat != null && heldSeat.holdExpiresAt() != null && !heldSeat.holdExpiresAt().isAfter(now)) {
                throw new ApiException(HttpStatus.GONE, "HOLD_EXPIRED", "Seat hold is expired.");
            }
            throw new ApiException(HttpStatus.CONFLICT, "NO_ACTIVE_HOLD", "No active hold exists for this session.");
        }

        sessionRepository.updateStatus(sessionId, SessionStatus.COMPLETED);
        return ConfirmSeatResponse.builder()
                .sessionId(sessionId)
                .seatState(SeatState.CONFIRMED.name())
                .sessionState(SessionStatus.COMPLETED.name())
                .message("Seat confirmed successfully.")
                .build();
    }

    @Transactional
    public CancelCheckInResponse cancelCheckIn(long sessionId) {
        CheckInSession session = getSession(sessionId);
        String cancelledSeatNumber = null; // Initialize to null

        // Idempotency: If already cancelled, return success
        if (session.status() == SessionStatus.CANCELLED) {
            // Try to find the seat that was previously confirmed AND then cancelled by this session.
            Seat previouslyConfirmedButCancelledSeat = seatRepository.findByConfirmedSessionId(sessionId).orElse(null);
            if (previouslyConfirmedButCancelledSeat != null && previouslyConfirmedButCancelledSeat.cancelledBySessionId() != null && previouslyConfirmedButCancelledSeat.cancelledBySessionId().equals(sessionId)) {
                cancelledSeatNumber = previouslyConfirmedButCancelledSeat.seatNumber();
            } else {
                // If not found as a previously confirmed seat, try to find a previously held and then cancelled seat.
                Seat previouslyHeldAndCancelledSeat = seatRepository.findByCancelledSessionId(sessionId).orElse(null);
                if (previouslyHeldAndCancelledSeat != null) {
                    cancelledSeatNumber = previouslyHeldAndCancelledSeat.seatNumber();
                }
            }
            return CancelCheckInResponse.builder()
                    .sessionId(sessionId)
                    .cancelledSeatNumber(cancelledSeatNumber)
                    .cancellationStatus("SUCCESS")
                    .message("Session already cancelled.")
                    .build();
        }

        Seat confirmedSeat = seatRepository.findByConfirmedSessionId(sessionId).orElse(null);
        Seat heldSeat = seatRepository.findByHeldSessionId(sessionId).orElse(null);
        String cancellationStatus = "FAILED"; // Default to FAILED

        if (confirmedSeat != null) {
            seatRepository.releaseConfirmedSeat(sessionId);
            cancelledSeatNumber = confirmedSeat.seatNumber();
            waitlistService.assignFromWaitlist(confirmedSeat.flightId(), confirmedSeat.seatNumber());
            cancellationStatus = "SUCCESS"; // Set to SUCCESS if a seat was cancelled
        } else if (heldSeat != null) {
            seatRepository.releaseHeldSeatAndMarkCancelled(heldSeat.id(), sessionId); // New method
            cancelledSeatNumber = heldSeat.seatNumber();
            cancellationStatus = "SUCCESS"; // Set to SUCCESS if a seat was cancelled
        }
        waitlistService.cancelActiveBySession(sessionId);
        sessionRepository.updateStatus(session.id(), SessionStatus.CANCELLED); // Set session status to CANCELLED

        return CancelCheckInResponse.builder()
                .sessionId(sessionId)
                .cancelledSeatNumber(cancelledSeatNumber)
                .cancellationStatus(cancellationStatus)
                .message("Cancellation processed.")
                .build();
    }

    @Transactional
    public AddBaggageResponse addBaggage(long sessionId, int weightKg) {
        CheckInSession session = getSession(sessionId);
        return baggagePaymentService.addBaggage(session, weightKg);
    }

    @Transactional
    public PayBaggageFeeResponse payBaggageFee(long sessionId) {
        CheckInSession session = getSession(sessionId);
        return baggagePaymentService.payBaggageFee(session);
    }

    @Transactional
    public JoinWaitlistResponse joinWaitlist(long flightId, String seatNumber, long sessionId) {
        ensureFlightExists(flightId);
        CheckInSession session = getSession(sessionId);
        if (session.flightId() != flightId) {
            throw new ApiException(HttpStatus.CONFLICT, "FLIGHT_SESSION_MISMATCH",
                    "Session does not belong to requested flight.");
        }
        return waitlistService.joinWaitlist(flightId, seatNumber, sessionId);
    }

    public CheckInSessionDetailsResponse getCheckInSessionDetails(long sessionId) {
        CheckInSession session = getSession(sessionId);

        CheckInSessionDetailsResponse.BaggageDetails baggageDetails = null;
        if (session.baggageWeightKg() != null) {
            baggageDetails = CheckInSessionDetailsResponse.BaggageDetails.builder()
                    .weightKg(session.baggageWeightKg())
                    .excessKg(session.excessFeeInr() != null ? session.excessFeeInr() / 100 : null) // Assuming feeInr is per kg
                    .feeInr(session.excessFeeInr())
                    .build();
        }

        Integer amountDue = null;
        if (session.status() == SessionStatus.WAITING_FOR_PAYMENT && session.excessFeeInr() != null) {
            amountDue = session.excessFeeInr();
        }

        return CheckInSessionDetailsResponse.builder()
                .sessionId(session.id())
                .flightId(session.flightId())
                .passengerId(session.passengerId())
                .sessionStatus(session.status().name())
                .baggage(baggageDetails)
                .amountDueInr(amountDue)
                .build();
    }

    @Transactional
    public void expireHolds() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Seat> expiredSeats = seatRepository.findExpiredHolds(now);
        for (Seat seat : expiredSeats) {
            int released = seatRepository.releaseExpiredHold(seat.id(), now);
            if (released == 1) {
                waitlistService.assignFromWaitlist(seat.flightId(), seat.seatNumber());
            }
        }
    }

    private void ensureFlightExists(long flightId) {
        if (!flightRepository.existsById(flightId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FLIGHT_NOT_FOUND", "Flight not found.");
        }
    }

    private CheckInSession getSession(long sessionId) {
        return sessionRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found."));
    }
}
