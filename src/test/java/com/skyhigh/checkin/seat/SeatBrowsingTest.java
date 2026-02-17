package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.seat.api.BrowseSeatMapResponse;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.CheckInService;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import com.skyhigh.checkin.seat.model.SeatState;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for seat map browsing functionality.
 * Tests viewing seat availability and different seat states.
 */
@DisplayName("Seat Map Browsing")
class SeatBrowsingTest extends BaseIntegrationTest {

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

        // Insert initial seats
        String[] seatNumbers = {"1A", "1B", "1C", "2A", "2B", "2C"};
        for (String seatNumber : seatNumbers) {
            seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        }
    }

    @Test
    @DisplayName("Should browse seat map with all available seats")
    void shouldBrowseSeatMapWithAllAvailableSeats() {
        // When
        BrowseSeatMapResponse response = checkInService.browseSeatMap(flightId);

        // Then
        assertThat(response.flightId()).isEqualTo(flightId);
        assertThat(response.seats()).hasSize(6); // From test data: 1A, 1B, 1C, 2A, 2B, 2C

        // All seats should be available
        assertThat(response.seats())
                .allMatch(seat -> seat.seatState().equals(SeatState.AVAILABLE.name()))
                .extracting(BrowseSeatMapResponse.SeatMapSeatView::holdExpiresAt)
                .allMatch(holdExpiresAt -> holdExpiresAt == null);
    }

    @Test
    @DisplayName("Should show held seat with expiration time")
    void shouldShowHeldSeatWithExpirationTime() {
        // Given - Create a session and hold a seat
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);

        // When - Browse seat map
        BrowseSeatMapResponse response = checkInService.browseSeatMap(flightId);

        // Then
        assertThat(response.seats()).hasSize(6);

        // Find the held seat
        BrowseSeatMapResponse.SeatMapSeatView heldSeat = response.seats().stream()
                .filter(seat -> seat.seatNumber().equals(seatNumber))
                .findFirst()
                .orElseThrow();

        assertThat(heldSeat.seatState()).isEqualTo(SeatState.HELD.name());
        assertThat(heldSeat.holdExpiresAt()).isNotNull();
        assertThat(heldSeat.holdExpiresAt()).isAfter(OffsetDateTime.now());

        // Other seats should still be available
        List<BrowseSeatMapResponse.SeatMapSeatView> availableSeats = response.seats().stream()
                .filter(seat -> !seat.seatNumber().equals(seatNumber))
                .toList();

        assertThat(availableSeats)
                .allMatch(seat -> seat.seatState().equals(SeatState.AVAILABLE.name()));
    }

    @Test
    @DisplayName("Should show confirmed seat correctly")
    void shouldShowConfirmedSeatCorrectly() {
        // Given - Create session, hold seat, then confirm it
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(sessionResponse.sessionId());

        // When - Browse seat map
        BrowseSeatMapResponse response = checkInService.browseSeatMap(flightId);

        // Then
        BrowseSeatMapResponse.SeatMapSeatView confirmedSeat = response.seats().stream()
                .filter(seat -> seat.seatNumber().equals(seatNumber))
                .findFirst()
                .orElseThrow();

        assertThat(confirmedSeat.seatState()).isEqualTo(SeatState.CONFIRMED.name());
        assertThat(confirmedSeat.holdExpiresAt()).isNull();
    }

    @Test
    @DisplayName("Should show cancelled seat as available")
    void shouldShowCancelledSeatAsAvailable() {
        // Given - Create session, hold seat, confirm it, then cancel
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        String seatNumber = "1A";
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, seatNumber);
        checkInService.confirmSeat(sessionResponse.sessionId());
        checkInService.cancelCheckIn(sessionResponse.sessionId());

        // When - Browse seat map
        BrowseSeatMapResponse response = checkInService.browseSeatMap(flightId);

        // Then - Cancelled seat should show as available
        BrowseSeatMapResponse.SeatMapSeatView cancelledSeat = response.seats().stream()
                .filter(seat -> seat.seatNumber().equals(seatNumber))
                .findFirst()
                .orElseThrow();

        assertThat(cancelledSeat.seatState()).isEqualTo(SeatState.AVAILABLE.name());
        assertThat(cancelledSeat.holdExpiresAt()).isNull();
    }

    @Test
    @DisplayName("Should throw exception when browsing non-existent flight")
    void shouldThrowExceptionWhenBrowsingNonExistentFlight() {
        // When & Then
        assertThatThrownBy(() -> checkInService.browseSeatMap(99999L))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.NOT_FOUND)
                .hasMessageContaining("Flight not found");
    }

    @Test
    @DisplayName("Should return seats ordered by seat number")
    void shouldReturnSeatsOrderedBySeatNumber() {
        // When
        BrowseSeatMapResponse response = checkInService.browseSeatMap(flightId);

        // Then
        List<String> seatNumbers = response.seats().stream()
                .map(BrowseSeatMapResponse.SeatMapSeatView::seatNumber)
                .toList();

        // Should be in order: 1A, 1B, 1C, 2A, 2B, 2C
        assertThat(seatNumbers).isSorted();
        assertThat(seatNumbers).containsExactly("1A", "1B", "1C", "2A", "2B", "2C");
    }
}