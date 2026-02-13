package com.skyhigh.checkin.session;

import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.integration.baggage.BaggageService;
import com.skyhigh.checkin.integration.baggage.BaggageValidationResult;
import com.skyhigh.checkin.integration.payment.PaymentGateway;
import com.skyhigh.checkin.integration.payment.PaymentRequest;
import com.skyhigh.checkin.integration.payment.PaymentResult;
import com.skyhigh.checkin.integration.payment.PaymentStatus;
import com.skyhigh.checkin.seat.SeatRepository;
import com.skyhigh.checkin.seat.api.BrowseSeatMapResponse;
import com.skyhigh.checkin.seat.api.HoldSeatResponse;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.api.AddBaggageResponse;
import com.skyhigh.checkin.session.api.CancelCheckInResponse;
import com.skyhigh.checkin.session.api.ConfirmSeatResponse;
import com.skyhigh.checkin.session.api.PayBaggageFeeResponse;
import com.skyhigh.checkin.session.model.CheckInSession;
import com.skyhigh.checkin.session.model.SessionStatus;
import com.skyhigh.checkin.waitlist.WaitlistRepository;
import com.skyhigh.checkin.waitlist.api.JoinWaitlistResponse;
import com.skyhigh.checkin.waitlist.model.WaitlistEntry;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CheckInService {
    private final FlightRepository flightRepository;
    private final SeatRepository seatRepository;
    private final CheckInSessionRepository checkInSessionRepository;
    private final WaitlistRepository waitlistRepository;
    private final BaggageService baggageService;
    private final PaymentGateway paymentGateway;
    private final Clock clock;
    private final long holdTtlSeconds;

    public CheckInService(
            FlightRepository flightRepository,
            SeatRepository seatRepository,
            CheckInSessionRepository checkInSessionRepository,
            WaitlistRepository waitlistRepository,
            BaggageService baggageService,
            PaymentGateway paymentGateway,
            Clock clock,
            @Value("${skyhigh.hold.ttl-seconds:120}") long holdTtlSeconds
    ) {
        this.flightRepository = flightRepository;
        this.seatRepository = seatRepository;
        this.checkInSessionRepository = checkInSessionRepository;
        this.waitlistRepository = waitlistRepository;
        this.baggageService = baggageService;
        this.paymentGateway = paymentGateway;
        this.clock = clock;
        this.holdTtlSeconds = holdTtlSeconds;
    }

    public BrowseSeatMapResponse browseSeatMap(long flightId) {
        ensureFlightExists(flightId);
        List<BrowseSeatMapResponse.SeatMapSeatView> seats = seatRepository.findByFlight(flightId).stream()
                .map(seat -> new BrowseSeatMapResponse.SeatMapSeatView(
                        seat.seatNumber(),
                        seat.state().name(),
                        seat.holdExpiresAt()
                ))
                .toList();
        return new BrowseSeatMapResponse(flightId, seats);
    }

    @Transactional
    public HoldSeatResponse holdSeat(long flightId, String seatNumber, String passengerId) {
        ensureFlightExists(flightId);
        long sessionId = checkInSessionRepository.createOrGet(flightId, passengerId);
        CheckInSession session = getSession(sessionId);
        if (session.status() == SessionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_COMPLETED", "Completed session cannot hold another seat.");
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
        checkInSessionRepository.updateStatus(sessionId, SessionStatus.IN_PROGRESS);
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
        if (session.status() == SessionStatus.WAITING_FOR_PAYMENT) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "PAYMENT_REQUIRED", "Complete baggage payment before confirmation.");
        }
        if (session.status() == SessionStatus.FAILED) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "PAYMENT_FAILED", "Payment failed for this session.");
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

        checkInSessionRepository.updateStatus(sessionId, SessionStatus.COMPLETED);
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
        Seat confirmedSeat = seatRepository.findByConfirmedSessionId(sessionId).orElse(null);
        String releasedSeatNumber = null;
        if (confirmedSeat != null) {
            seatRepository.releaseConfirmedSeat(sessionId);
            releasedSeatNumber = confirmedSeat.seatNumber();
            assignFromWaitlist(confirmedSeat.flightId(), confirmedSeat.seatNumber());
        }
        waitlistRepository.cancelActiveBySession(sessionId);
        checkInSessionRepository.updateStatus(session.id(), SessionStatus.IN_PROGRESS);
        return CancelCheckInResponse.builder()
                .sessionId(sessionId)
                .releasedSeatNumber(releasedSeatNumber)
                .seatState(SeatState.AVAILABLE.name())
                .sessionState(SessionStatus.IN_PROGRESS.name())
                .message("Cancellation processed.")
                .build();
    }

    @Transactional
    public AddBaggageResponse addBaggage(long sessionId, int weightKg) {
        CheckInSession session = getSession(sessionId);
        if (session.status() == SessionStatus.COMPLETED) {
            throw new ApiException(HttpStatus.CONFLICT, "SESSION_COMPLETED", "Cannot add baggage after completion.");
        }

        BaggageValidationResult validationResult = baggageService.validate(weightKg);
        SessionStatus newStatus = validationResult.paymentRequired()
                ? SessionStatus.WAITING_FOR_PAYMENT
                : SessionStatus.IN_PROGRESS;
        checkInSessionRepository.markBaggageResult(
                sessionId,
                validationResult.weightKg(),
                validationResult.feeInr(),
                newStatus
        );
        return AddBaggageResponse.builder()
                .sessionId(sessionId)
                .weightKg(validationResult.weightKg())
                .excessKg(validationResult.excessKg())
                .feeInr(validationResult.feeInr())
                .sessionState(newStatus.name())
                .build();
    }

    @Transactional
    public PayBaggageFeeResponse payBaggageFee(long sessionId) {
        CheckInSession session = getSession(sessionId);
        if (session.status() != SessionStatus.WAITING_FOR_PAYMENT) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "NOT_WAITING_FOR_PAYMENT",
                    "Session is not waiting for payment.");
        }
        int amountInr = session.excessFeeInr() == null ? 0 : session.excessFeeInr();
        PaymentResult paymentResult = paymentGateway.processPayment(
                new PaymentRequest(session.id(), session.passengerId(), amountInr)
        );
        if (paymentResult.status() == PaymentStatus.SUCCESS) {
            checkInSessionRepository.markPaymentSuccess(session.id(), paymentResult.paymentId());
            return PayBaggageFeeResponse.builder()
                    .sessionId(sessionId)
                    .paymentStatus(paymentResult.status().name())
                    .paymentId(paymentResult.paymentId())
                    .sessionState(SessionStatus.IN_PROGRESS.name())
                    .message(paymentResult.message())
                    .build();
        }
        checkInSessionRepository.markPaymentFailure(session.id(), paymentResult.message());
        return PayBaggageFeeResponse.builder()
                .sessionId(sessionId)
                .paymentStatus(paymentResult.status().name())
                .paymentId(null)
                .sessionState(SessionStatus.FAILED.name())
                .message(paymentResult.message())
                .build();
    }

    @Transactional
    public JoinWaitlistResponse joinWaitlist(long flightId, String seatNumber, long sessionId) {
        ensureFlightExists(flightId);
        CheckInSession session = getSession(sessionId);
        if (session.flightId() != flightId) {
            throw new ApiException(HttpStatus.CONFLICT, "FLIGHT_SESSION_MISMATCH",
                    "Session does not belong to requested flight.");
        }
        long waitlistEntryId = waitlistRepository.addActive(flightId, seatNumber, sessionId);
        if (waitlistEntryId < 0) {
            throw new ApiException(HttpStatus.CONFLICT, "WAITLIST_DUPLICATE", "Session already has an active waitlist entry.");
        }
        assignFromWaitlist(flightId, seatNumber);
        WaitlistEntry entry = waitlistRepository.findById(waitlistEntryId)
                .orElseThrow(() -> new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "WAITLIST_NOT_FOUND",
                        "Waitlist entry missing after creation."));
        return JoinWaitlistResponse.builder()
                .waitlistEntryId(waitlistEntryId)
                .sessionId(sessionId)
                .flightId(flightId)
                .seatNumber(seatNumber)
                .waitlistStatus(entry.status().name())
                .message(entry.status().name().equals("ASSIGNED")
                        ? "Seat hold assigned from waitlist."
                        : "Joined waitlist successfully.")
                .build();
    }

    @Transactional
    public void expireHolds() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        List<Seat> expiredSeats = seatRepository.findExpiredHolds(now);
        for (Seat seat : expiredSeats) {
            int released = seatRepository.releaseExpiredHold(seat.id(), now);
            if (released == 1) {
                assignFromWaitlist(seat.flightId(), seat.seatNumber());
            }
        }
    }

    private void assignFromWaitlist(long flightId, String seatNumber) {
        waitlistRepository.nextActiveForSeatForUpdate(flightId, seatNumber).ifPresent(entry -> {
            OffsetDateTime holdExpiry = OffsetDateTime.now(clock).plusSeconds(holdTtlSeconds);
            int assigned = seatRepository.assignHoldFromWaitlist(
                    flightId,
                    seatNumber,
                    entry.sessionId(),
                    holdExpiry
            );
            if (assigned == 1) {
                waitlistRepository.markAssigned(entry.id());
            }
        });
    }

    private void ensureFlightExists(long flightId) {
        if (!flightRepository.existsById(flightId)) {
            throw new ApiException(HttpStatus.NOT_FOUND, "FLIGHT_NOT_FOUND", "Flight not found.");
        }
    }

    private CheckInSession getSession(long sessionId) {
        return checkInSessionRepository.findById(sessionId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SESSION_NOT_FOUND", "Session not found."));
    }
}
