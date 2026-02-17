package com.skyhigh.checkin.session;

import java.time.OffsetDateTime;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.session.api.CheckInSessionDetailsResponse;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import com.skyhigh.checkin.session.model.SessionStatus;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.seat.SeatRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for check-in session management.
 * Tests session creation, retrieval, and basic session lifecycle operations.
 */
@DisplayName("Check-in Session Management")
class CheckInSessionManagementTest extends BaseIntegrationTest {

    @Autowired
    private CheckInService checkInService;

    @Autowired
    private CheckInSessionRepository sessionRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private SeatRepository seatRepository;

    private long flightId;

    @BeforeEach
    void setUp() {
        // Use flight ID 1 from the test data
        flightId = 1L;
        flightRepository.truncateFlightsTable();
        sessionRepository.truncateCheckInSessionsTable();
        seatRepository.truncateSeatsTable();

        // Insert a default flight
        flightRepository.insert(TestDataFactory.createFlight(flightId, "SH101", OffsetDateTime.now().plusHours(8)));
    }

    @Test
    @DisplayName("Should create new session for valid booking")
    void shouldCreateNewSessionForValidBooking() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);

        // When
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse response = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Then
        assertThat(response.sessionId()).isPositive();
        var session = sessionRepository.findById(response.sessionId()).orElseThrow();
        assertThat(session.bookingId()).isEqualTo(request.bookingId());
        assertThat(session.flightId()).isEqualTo(request.flightId());
        assertThat(session.passengerId()).isEqualTo(request.passengerId());
        assertThat(session.status()).isEqualTo(SessionStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("Should retrieve existing session for same booking ID")
    void shouldRetrieveExistingSessionForSameBookingId() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long firstSessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse firstResponse = CreateSessionResponse.builder().sessionId(firstSessionId).build();

        // When - Try to create session with same booking ID
        long secondSessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), "different-passenger");
        CreateSessionResponse secondResponse = CreateSessionResponse.builder().sessionId(secondSessionId).build();

        // Then - Should return the same session ID
        assertThat(secondResponse.sessionId()).isEqualTo(firstResponse.sessionId());
        var session = sessionRepository.findById(secondResponse.sessionId()).orElseThrow();
        assertThat(session.bookingId()).isEqualTo(request.bookingId());
        // Passenger ID should remain from the first call
        assertThat(session.passengerId()).isEqualTo(request.passengerId());
    }

    @Test
    @DisplayName("Should retrieve session details successfully")
    void shouldRetrieveSessionDetailsSuccessfully() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long createSessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse createResponse = CreateSessionResponse.builder().sessionId(createSessionId).build();

        // When
        CheckInSessionDetailsResponse details = checkInService.getCheckInSessionDetails(createResponse.sessionId());

        // Then
        assertThat(details.sessionId()).isEqualTo(createResponse.sessionId());
        assertThat(details.flightId()).isEqualTo(flightId);
        assertThat(details.passengerId()).isEqualTo(request.passengerId());
        assertThat(details.sessionStatus()).isEqualTo(SessionStatus.IN_PROGRESS.name());
        assertThat(details.baggage()).isNull(); // No baggage added yet
        assertThat(details.amountDueInr()).isNull(); // No payment required yet
    }

    @Test
    @DisplayName("Should throw exception when retrieving non-existent session")
    void shouldThrowExceptionWhenRetrievingNonExistentSession() {
        // When & Then
        assertThatThrownBy(() -> checkInService.getCheckInSessionDetails(99999L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.NOT_FOUND)
                .hasMessageContaining("Session not found");
    }

    @Test
    @DisplayName("Should update session status correctly")
    void shouldUpdateSessionStatusCorrectly() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // When
        int updated = sessionRepository.updateStatus(sessionId, SessionStatus.COMPLETED);

        // Then
        assertThat(updated).isEqualTo(1);
        var session = sessionRepository.findById(sessionId).orElseThrow();
        assertThat(session.status()).isEqualTo(SessionStatus.COMPLETED);
    }
}