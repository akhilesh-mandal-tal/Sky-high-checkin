package com.skyhigh.checkin.session;

import com.skyhigh.checkin.seat.SeatRepository;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.session.api.CancelCheckInResponse;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import com.skyhigh.checkin.seat.SeatRepository;
import java.time.OffsetDateTime;
import com.skyhigh.checkin.session.model.SessionStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for check-in cancellation functionality.
 * Tests cancelling both held and confirmed seats with proper cleanup.
 */
@DisplayName("Check-in Cancellation")
class CheckInCancellationTest extends BaseIntegrationTest {

    @Autowired
    private CheckInService checkInService;

    @Autowired
    private CheckInSessionRepository sessionRepository;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private FlightRepository flightRepository;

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
    @DisplayName("Should successfully cancel held seat")
    void shouldSuccessfullyCancelHeldSeat() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // When
        CancelCheckInResponse response = checkInService.cancelCheckIn(sessionResponse.sessionId());

        // Then
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.cancelledSeatNumber()).isEqualTo(seatNumber);
        assertThat(response.cancellationStatus()).isEqualTo("SUCCESS");
        assertThat(response.message()).isEqualTo("Cancellation processed.");

        // Verify seat is released and marked as cancelled
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.AVAILABLE);
        assertThat(seat.heldBySessionId()).isNull();
        assertThat(seat.holdExpiresAt()).isNull();
        assertThat(seat.cancelledBySessionId()).isEqualTo(sessionResponse.sessionId());

        // Verify session status
        var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
        assertThat(session.status()).isEqualTo(SessionStatus.CANCELLED);
    }

    @Test
    @DisplayName("Should successfully cancel confirmed seat")
    void shouldSuccessfullyCancelConfirmedSeat() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(sessionResponse.sessionId());

        // When
        CancelCheckInResponse response = checkInService.cancelCheckIn(sessionResponse.sessionId());

        // Then
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.cancelledSeatNumber()).isEqualTo(seatNumber);
        assertThat(response.cancellationStatus()).isEqualTo("SUCCESS");

        // Verify seat is released and marked as cancelled
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.AVAILABLE);
        assertThat(seat.confirmedSessionId()).isNull();
        assertThat(seat.cancelledBySessionId()).isEqualTo(sessionResponse.sessionId());

        // Verify session status
        var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
        assertThat(session.status()).isEqualTo(SessionStatus.CANCELLED);
    }

    @Test
    @DisplayName("Should be idempotent when cancelling already cancelled session")
    void shouldBeIdempotentWhenCancellingAlreadyCancelledSession() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(sessionResponse.sessionId());

        // First cancellation
        CancelCheckInResponse firstCancel = checkInService.cancelCheckIn(sessionResponse.sessionId());

        // When - Cancel again
        CancelCheckInResponse secondCancel = checkInService.cancelCheckIn(sessionResponse.sessionId());

        // Then - Should return success with same information
        assertThat(secondCancel.sessionId()).isEqualTo(firstCancel.sessionId());
        assertThat(secondCancel.cancelledSeatNumber()).isEqualTo(firstCancel.cancelledSeatNumber());
        assertThat(secondCancel.cancellationStatus()).isEqualTo("SUCCESS");
        assertThat(secondCancel.message()).isEqualTo("Session already cancelled.");
    }

    @Test
    @DisplayName("Should return cancelled seat number for previously cancelled confirmed seat")
    void shouldReturnCancelledSeatNumberForPreviouslyCancelledConfirmedSeat() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(sessionResponse.sessionId());
        checkInService.cancelCheckIn(sessionResponse.sessionId());

        // When - Cancel again
        CancelCheckInResponse response = checkInService.cancelCheckIn(sessionResponse.sessionId());

        // Then - Should return the seat number that was cancelled
        assertThat(response.cancelledSeatNumber()).isEqualTo(seatNumber);
        assertThat(response.cancellationStatus()).isEqualTo("SUCCESS");
    }

    @Test
    @DisplayName("Should handle cancellation when session has no seats")
    void shouldHandleCancellationWhenSessionHasNoSeats() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // When - Cancel without holding or confirming any seat
        CancelCheckInResponse response = checkInService.cancelCheckIn(sessionResponse.sessionId());

        // Then
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.cancelledSeatNumber()).isNull(); // No seat was cancelled
        assertThat(response.cancellationStatus()).isEqualTo("FAILED");
        assertThat(response.message()).isEqualTo("Cancellation processed.");

        // Verify session status
        var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
        assertThat(session.status()).isEqualTo(SessionStatus.CANCELLED);
    }

    @Test
    @DisplayName("Should prevent holding seat after session is cancelled")
    void shouldPreventHoldingSeatAfterSessionIsCancelled() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Cancel the session first
        checkInService.cancelCheckIn(sessionResponse.sessionId());

        // When & Then - Try to hold a seat
        assertThatThrownBy(() -> checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A"))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.NOT_FOUND)
                .hasMessageContaining("Session not found");
                // Note: In real implementation, cancelled sessions might still exist but be unusable
    }

    @Test
    @DisplayName("Should throw exception when cancelling non-existent session")
    void shouldThrowExceptionWhenCancellingNonExistentSession() {
        // When & Then
        assertThatThrownBy(() -> checkInService.cancelCheckIn(99999L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.NOT_FOUND)
                .hasMessageContaining("Session not found");
    }

    @Test
    @DisplayName("Should maintain seat availability after cancellation")
    void shouldMaintainSeatAvailabilityAfterCancellation() {
        // Given - Two sessions, first one holds and cancels, second one should be able to hold
        CreateSessionRequest request1 = TestDataFactory.createSessionRequest(flightId);
        CreateSessionRequest request2 = TestDataFactory.createSessionRequest(flightId);

        long session1Id = checkInService.createOrGetSession(
                request1.bookingId(), request1.flightId(), request1.passengerId());
        CreateSessionResponse session1 = CreateSessionResponse.builder().sessionId(session1Id).build();
        long session2Id = checkInService.createOrGetSession(
                request2.bookingId(), request2.flightId(), request2.passengerId());
        CreateSessionResponse session2 = CreateSessionResponse.builder().sessionId(session2Id).build();

        String seatNumber = "1A";

        // Session 1 holds and cancels
        checkInService.holdSeat(session1.sessionId(), flightId, seatNumber);
        checkInService.cancelCheckIn(session1.sessionId());

        // When - Session 2 tries to hold the same seat
        // Then - Should succeed
        assertThat(checkInService.holdSeat(session2.sessionId(), flightId, seatNumber).seatNumber())
                .isEqualTo(seatNumber);
    }
}
