package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.seat.api.HoldSeatResponse;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.CheckInService;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import com.skyhigh.checkin.session.model.SessionStatus;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.OffsetDateTime;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for seat holding functionality.
 * Tests the core business logic for reserving seats with proper constraints and expiration.
 */
@DisplayName("Seat Holding")
class SeatHoldingTest extends BaseIntegrationTest {

    @Autowired
    private CheckInService checkInService;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private Clock clock;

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
    @DisplayName("Should successfully hold available seat")
    void shouldSuccessfullyHoldAvailableSeat() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));

        // When
        HoldSeatResponse response = checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // Then
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.flightId()).isEqualTo(flightId);
        assertThat(response.seatNumber()).isEqualTo(seatNumber);
        assertThat(response.state()).isEqualTo(SeatState.HELD.name());
        assertThat(response.holdExpiresAt()).isNotNull();
        assertThat(response.sessionState()).isEqualTo(SessionStatus.IN_PROGRESS.name());

        // Verify in database
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.HELD);
        assertThat(seat.heldBySessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(seat.holdExpiresAt()).isEqualTo(response.holdExpiresAt());
    }

    @Test
    @DisplayName("Should allow session to hold different seat after releasing previous hold")
    void shouldAllowSessionToHoldDifferentSeatAfterReleasingPreviousHold() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Hold first seat
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1A", SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A");

        // When - Hold different seat
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1B", SeatState.AVAILABLE, null, null, null, null));
        HoldSeatResponse response = checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1B");

        // Then
        assertThat(response.seatNumber()).isEqualTo("1B");
        assertThat(response.state()).isEqualTo(SeatState.HELD.name());

        // Verify first seat is released
        Seat firstSeat = seatRepository.findByFlightAndSeatNumber(flightId, "1A").orElseThrow();
        assertThat(firstSeat.state()).isEqualTo(SeatState.AVAILABLE);
        assertThat(firstSeat.heldBySessionId()).isNull();

        // Verify second seat is held
        Seat secondSeat = seatRepository.findByFlightAndSeatNumber(flightId, "1B").orElseThrow();
        assertThat(secondSeat.state()).isEqualTo(SeatState.HELD);
        assertThat(secondSeat.heldBySessionId()).isEqualTo(sessionResponse.sessionId());
    }

    @Test
    @DisplayName("Should allow session to re-hold the same seat")
    void shouldAllowSessionToReHoldTheSameSeat() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));

        // Hold seat first time
        HoldSeatResponse firstHold = checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // When - Hold the same seat again
        HoldSeatResponse secondHold = checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // Then - Should return the existing hold
        assertThat(secondHold.seatNumber()).isEqualTo(seatNumber);
        assertThat(secondHold.state()).isEqualTo(SeatState.HELD.name());
        assertThat(secondHold.holdExpiresAt()).isEqualTo(firstHold.holdExpiresAt());
    }

    @Test
    @DisplayName("Should prevent holding seat when session already holds another seat")
    void shouldPreventHoldingSeatWhenSessionAlreadyHoldsAnotherSeat() {
        // Given
        CreateSessionRequest request1 = TestDataFactory.createSessionRequest(flightId);
        CreateSessionRequest request2 = TestDataFactory.createSessionRequest(flightId);

        long session1Id = checkInService.createOrGetSession(
                request1.bookingId(), request1.flightId(), request1.passengerId());
        CreateSessionResponse session1 = CreateSessionResponse.builder().sessionId(session1Id).build();
        long session2Id = checkInService.createOrGetSession(
                request2.bookingId(), request2.flightId(), request2.passengerId());
        CreateSessionResponse session2 = CreateSessionResponse.builder().sessionId(session2Id).build();

        // Session 1 holds seat 1A
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1A", SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(session1.sessionId(), flightId, "1A");

        // When - Session 2 tries to hold the same seat
        // Then - Should fail
        assertThatThrownBy(() -> checkInService.holdSeat(session2.sessionId(), flightId, "1A"))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.CONFLICT)
                .hasMessageContaining("Seat is not available for hold");
    }

    @Test
    @DisplayName("Should prevent completed session from holding seats")
    void shouldPreventCompletedSessionFromHoldingSeats() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Complete the session
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1A", SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A");
        checkInService.confirmSeat(sessionResponse.sessionId());

        // When - Try to hold another seat
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1B", SeatState.AVAILABLE, null, null, null, null));
        // Then - Should fail
        assertThatThrownBy(() -> checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1B"))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.CONFLICT)
                .hasMessageContaining("Completed session cannot hold another seat");
    }

    @Test
    @DisplayName("Should hold expired seat successfully")
    void shouldHoldExpiredSeatSuccessfully() {
        // Given - Create a seat with expired hold
        CreateSessionRequest request1 = TestDataFactory.createSessionRequest(flightId);
        long session1Id = checkInService.createOrGetSession(
                request1.bookingId(), request1.flightId(), request1.passengerId());
        CreateSessionResponse session1 = CreateSessionResponse.builder().sessionId(session1Id).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(session1.sessionId(), flightId, seatNumber);

        // Manually expire the hold by updating the database
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        seatRepository.releaseHeldSeat(seat.id(), session1.sessionId());

        // When - Another session tries to hold the expired seat
        CreateSessionRequest request2 = TestDataFactory.createSessionRequest(flightId);
        long session2Id = checkInService.createOrGetSession(
                request2.bookingId(), request2.flightId(), request2.passengerId());
        CreateSessionResponse session2 = CreateSessionResponse.builder().sessionId(session2Id).build();

        HoldSeatResponse response = checkInService.holdSeat(session2.sessionId(), flightId, seatNumber);

        // Then - Should succeed
        assertThat(response.seatNumber()).isEqualTo(seatNumber);
        assertThat(response.state()).isEqualTo(SeatState.HELD.name());
        assertThat(response.sessionId()).isEqualTo(session2.sessionId());
    }

    @Test
    @DisplayName("Should hold seat previously cancelled by same session")
    void shouldHoldSeatPreviouslyCancelledBySameSession() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));

        // Complete full cycle: hold -> confirm -> cancel
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(sessionResponse.sessionId());
        checkInService.cancelCheckIn(sessionResponse.sessionId());

        // When - Try to hold the same seat again with the same session
        // Then - Should fail because session cancelled the seat
        assertThatThrownBy(() -> checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.CONFLICT)
                .hasMessageContaining("This session has previously cancelled a seat");
    }

    @Test
    @DisplayName("Should allow different session to hold previously cancelled seat")
    void shouldAllowDifferentSessionToHoldPreviouslyCancelledSeat() {
        // Given
        CreateSessionRequest request1 = TestDataFactory.createSessionRequest(flightId);
        long session1Id = checkInService.createOrGetSession(
                request1.bookingId(), request1.flightId(), request1.passengerId());
        CreateSessionResponse session1 = CreateSessionResponse.builder().sessionId(session1Id).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));

        // Session 1 completes full cycle: hold -> confirm -> cancel
        checkInService.holdSeat(session1.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(session1.sessionId());
        checkInService.cancelCheckIn(session1.sessionId());

        // When - Different session tries to hold the cancelled seat
        CreateSessionRequest request2 = TestDataFactory.createSessionRequest(flightId);
        long session2Id = checkInService.createOrGetSession(
                request2.bookingId(), request2.flightId(), request2.passengerId());
        CreateSessionResponse session2 = CreateSessionResponse.builder().sessionId(session2Id).build();

        HoldSeatResponse response = checkInService.holdSeat(session2.sessionId(), flightId, seatNumber);

        // Then - Should succeed
        assertThat(response.seatNumber()).isEqualTo(seatNumber);
        assertThat(response.state()).isEqualTo(SeatState.HELD.name());
        assertThat(response.sessionId()).isEqualTo(session2.sessionId());
    }

    @Test
    @DisplayName("Should throw exception when holding seat for non-existent flight")
    void shouldThrowExceptionWhenHoldingSeatForNonExistentFlight() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // When & Then
        assertThatThrownBy(() -> checkInService.holdSeat(sessionResponse.sessionId(), 99999L, "1A"))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.NOT_FOUND)
                .hasMessageContaining("Flight not found");
    }

    @Test
    @DisplayName("Should throw exception when holding seat for non-existent session")
    void shouldThrowExceptionWhenHoldingSeatForNonExistentSession() {
        // When & Then
        assertThatThrownBy(() -> checkInService.holdSeat(99999L, flightId, "1A"))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.NOT_FOUND)
                .hasMessageContaining("Session not found");
    }
}
