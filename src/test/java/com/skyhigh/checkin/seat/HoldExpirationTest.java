package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.CheckInService;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Integration tests for hold expiration functionality.
 * Tests automatic cleanup of expired seat holds.
 */
@DisplayName("Hold Expiration")
class HoldExpirationTest extends BaseIntegrationTest {

    @Autowired
    private CheckInService checkInService;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private CheckInSessionRepository sessionRepository;

    @Autowired
    private HoldExpirationScheduler holdExpirationScheduler;

    @Autowired
    private Clock clock;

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
    @DisplayName("Should expire held seats that have passed expiration time")
    void shouldExpireHeldSeatsThatHavePassedExpirationTime() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // Verify seat is held
        Seat seatBeforeExpiry = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seatBeforeExpiry.state()).isEqualTo(SeatState.HELD);
        assertThat(seatBeforeExpiry.holdExpiresAt()).isNotNull();

        // Manually set hold expiration to past time
        OffsetDateTime pastExpiry = OffsetDateTime.now(clock).minusSeconds(1);
        seatRepository.updateHoldExpiry(seatBeforeExpiry.id(), pastExpiry);

        // When - Trigger hold expiration
        checkInService.expireHolds();

        // Then - Seat should be released
        Seat seatAfterExpiry = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seatAfterExpiry.state()).isEqualTo(SeatState.AVAILABLE);
        assertThat(seatAfterExpiry.heldBySessionId()).isNull();
        assertThat(seatAfterExpiry.holdExpiresAt()).isNull();
    }

    @Test
    @DisplayName("Should not expire held seats that have not passed expiration time")
    void shouldNotExpireHeldSeatsThatHaveNotPassedExpirationTime() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // Verify seat is held
        Seat seatBeforeCheck = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seatBeforeCheck.state()).isEqualTo(SeatState.HELD);

        // When - Trigger hold expiration (hold should not be expired yet)
        checkInService.expireHolds();

        // Then - Seat should still be held
        Seat seatAfterCheck = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seatAfterCheck.state()).isEqualTo(SeatState.HELD);
        assertThat(seatAfterCheck.heldBySessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(seatAfterCheck.holdExpiresAt()).isNotNull();
    }

    @Test
    @DisplayName("Should expire multiple held seats simultaneously")
    void shouldExpireMultipleHeldSeatsSimultaneously() {
        // Given - Multiple sessions holding seats
        String[] seatNumbers = {"1A", "1B", "2A"};
        CreateSessionResponse[] sessions = new CreateSessionResponse[seatNumbers.length];

        for (int i = 0; i < seatNumbers.length; i++) {
            seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumbers[i], SeatState.AVAILABLE, null, null, null, null));
        }

        for (int i = 0; i < seatNumbers.length; i++) {
            CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
            long sessionId = checkInService.createOrGetSession(
                    request.bookingId(), request.flightId(), request.passengerId());
            sessions[i] = CreateSessionResponse.builder().sessionId(sessionId).build();
            checkInService.holdSeat(sessions[i].sessionId(), flightId, seatNumbers[i]);
        }

        // Manually expire all holds
        for (String seatNumber : seatNumbers) {
            Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
            OffsetDateTime pastExpiry = OffsetDateTime.now(clock).minusSeconds(1);
            seatRepository.updateHoldExpiry(seat.id(), pastExpiry);
        }

        // When - Trigger hold expiration
        checkInService.expireHolds();

        // Then - All seats should be released
        for (String seatNumber : seatNumbers) {
            Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
            assertThat(seat.state()).isEqualTo(SeatState.AVAILABLE);
            assertThat(seat.heldBySessionId()).isNull();
            assertThat(seat.holdExpiresAt()).isNull();
        }
    }

    @Test
    @DisplayName("Should not affect confirmed seats during expiration")
    void shouldNotAffectConfirmedSeatsDuringExpiration() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        // Ensure the seat is available
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(sessionResponse.sessionId());

        // When - Trigger hold expiration
        checkInService.expireHolds();

        // Then - Confirmed seat should remain confirmed
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.CONFIRMED);
        assertThat(seat.confirmedSessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(seat.holdExpiresAt()).isNull();
    }

    @Test
    @DisplayName("Should not affect available seats during expiration")
    void shouldNotAffectAvailableSeatsDuringExpiration() {
        // Given - Seat remains available
        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));

        // When - Trigger hold expiration
        checkInService.expireHolds();

        // Then - Available seat should remain available
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.AVAILABLE);
        assertThat(seat.heldBySessionId()).isNull();
        assertThat(seat.holdExpiresAt()).isNull();
    }

    @Test
    @DisplayName("Should find expired holds correctly")
    void shouldFindExpiredHoldsCorrectly() {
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
        OffsetDateTime pastExpiry = OffsetDateTime.now(clock).minusSeconds(1);
        seatRepository.updateHoldExpiry(seat.id(), pastExpiry);

        // When - Find expired holds
        List<Seat> expiredSeats = seatRepository.findExpiredHolds(OffsetDateTime.now(clock));

        // Then - Should find the expired seat
        assertThat(expiredSeats).hasSize(1);
        assertThat(expiredSeats.get(0).seatNumber()).isEqualTo(seatNumber);
        assertThat(expiredSeats.get(0).state()).isEqualTo(SeatState.HELD);
    }

    @Test
    @DisplayName("Should handle scheduler triggering expiration automatically")
    void shouldHandleSchedulerTriggeringExpirationAutomatically() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // Manually set hold expiration to past
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        OffsetDateTime pastExpiry = OffsetDateTime.now(clock).minusSeconds(1);
        seatRepository.updateHoldExpiry(seat.id(), pastExpiry);

        // When - Wait for scheduler to trigger (runs every 3 seconds in test config)
        await().atMost(5, java.util.concurrent.TimeUnit.SECONDS)
                .until(() -> {
                    Seat currentSeat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
                    return currentSeat.state() == SeatState.AVAILABLE;
                });

        // Then - Seat should be automatically released
        Seat finalSeat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(finalSeat.state()).isEqualTo(SeatState.AVAILABLE);
        assertThat(finalSeat.heldBySessionId()).isNull();
    }
}
