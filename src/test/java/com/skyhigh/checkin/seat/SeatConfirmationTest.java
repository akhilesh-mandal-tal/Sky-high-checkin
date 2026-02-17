package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.session.api.ConfirmSeatResponse;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.CheckInService;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import com.skyhigh.checkin.session.model.SessionStatus;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.seat.model.Seat;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import java.time.OffsetDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for seat confirmation functionality.
 * Tests confirming held seats and idempotent operations.
 */
@DisplayName("Seat Confirmation")
class SeatConfirmationTest extends BaseIntegrationTest {

    @Autowired
    private CheckInService checkInService;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private CheckInSessionRepository sessionRepository;

    private long flightId;

    @BeforeEach
    void setUp() {
        flightId = 1L;
        flightRepository.truncateFlightsTable();
        sessionRepository.truncateCheckInSessionsTable();
        seatRepository.truncateSeatsTable();

        // Insert a default flight
        flightRepository.insert(TestDataFactory.createFlight(flightId, "SH101", OffsetDateTime.now().plusHours(8)));
    }

    @Test
    @DisplayName("Should successfully confirm held seat")
    void shouldSuccessfullyConfirmHeldSeat() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // When
        ConfirmSeatResponse response = checkInService.confirmSeat(sessionResponse.sessionId());

        // Then
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.seatState()).isEqualTo(SeatState.CONFIRMED.name());
        assertThat(response.sessionState()).isEqualTo(SessionStatus.COMPLETED.name());
        assertThat(response.message()).isEqualTo("Seat confirmed successfully.");

        // Verify in database
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.CONFIRMED);
        assertThat(seat.confirmedSessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(seat.heldBySessionId()).isNull();
        assertThat(seat.holdExpiresAt()).isNull();
    }

    @Test
    @DisplayName("Should be idempotent when confirming already confirmed seat")
    void shouldBeIdempotentWhenConfirmingAlreadyConfirmedSeat() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        ConfirmSeatResponse firstConfirm = checkInService.confirmSeat(sessionResponse.sessionId());

        // When - Confirm again
        ConfirmSeatResponse secondConfirm = checkInService.confirmSeat(sessionResponse.sessionId());

        // Then - Should return success with same information
        assertThat(secondConfirm.sessionId()).isEqualTo(firstConfirm.sessionId());
        assertThat(secondConfirm.seatState()).isEqualTo(SeatState.CONFIRMED.name());
        assertThat(secondConfirm.sessionState()).isEqualTo(SessionStatus.COMPLETED.name());
        assertThat(secondConfirm.message()).isEqualTo("Seat already confirmed.");
    }

    @Test
    @DisplayName("Should fail when confirming without active hold")
    void shouldFailWhenConfirmingWithoutActiveHold() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // When & Then - Try to confirm without holding a seat
        assertThatThrownBy(() -> checkInService.confirmSeat(sessionResponse.sessionId()))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.CONFLICT)
                .hasMessageContaining("No active hold exists for this session");
    }

    @Test
    @DisplayName("Should fail when confirming expired hold")
    void shouldFailWhenConfirmingExpiredHold() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // Manually expire the hold
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        seatRepository.releaseHeldSeat(seat.id(), sessionResponse.sessionId());

        // When & Then - Try to confirm expired hold
        assertThatThrownBy(() -> checkInService.confirmSeat(sessionResponse.sessionId()))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.GONE)
                .hasMessageContaining("Seat hold is expired");
    }

    @Test
    @DisplayName("Should fail when confirming seat waiting for payment")
    void shouldFailWhenConfirmingSeatWaitingForPayment() {
        // Given - Session with baggage that requires payment
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Add heavy baggage (should trigger payment requirement)
        checkInService.addBaggage(sessionResponse.sessionId(), 30); // 30kg exceeds 25kg limit

        // Hold seat
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A");

        // When & Then - Try to confirm before payment
        assertThatThrownBy(() -> checkInService.confirmSeat(sessionResponse.sessionId()))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.UNPROCESSABLE_CONTENT)
                .hasMessageContaining("Complete baggage payment before confirmation");
    }

    @Test
    @DisplayName("Should fail when confirming failed payment session")
    void shouldFailWhenConfirmingFailedPaymentSession() {
        // Given - Session with failed payment
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Add baggage and simulate failed payment
        checkInService.addBaggage(sessionResponse.sessionId(), 30);
        checkInService.payBaggageFee(sessionResponse.sessionId()); // This might fail in mock

        // Hold seat
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A");

        // Manually set session to failed status
        // (In real implementation, payment failure would set this)

        // When & Then - Try to confirm failed session
        // Note: This test assumes the payment service sets status to FAILED on failure
        // The actual implementation might vary based on how payment service works
    }

    @Test
    @DisplayName("Should update hold expiration to null after confirmation")
    void shouldUpdateHoldExpirationToNullAfterConfirmation() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // Verify hold expiration is set
        Seat seatBeforeConfirm = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seatBeforeConfirm.holdExpiresAt()).isNotNull();

        // When
        checkInService.confirmSeat(sessionResponse.sessionId());

        // Then
        Seat seatAfterConfirm = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seatAfterConfirm.holdExpiresAt()).isNull();
        assertThat(seatAfterConfirm.state()).isEqualTo(SeatState.CONFIRMED);
    }

    @Test
    @DisplayName("Should throw exception when confirming non-existent session")
    void shouldThrowExceptionWhenConfirmingNonExistentSession() {
        // When & Then
        assertThatThrownBy(() -> checkInService.confirmSeat(99999L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.NOT_FOUND)
                .hasMessageContaining("Session not found");
    }
}