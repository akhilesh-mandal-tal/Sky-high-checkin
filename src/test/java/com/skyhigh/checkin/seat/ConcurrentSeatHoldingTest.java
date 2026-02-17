package com.skyhigh.checkin.seat;

import java.time.OffsetDateTime;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.seat.api.HoldSeatResponse;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.session.CheckInService;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import com.skyhigh.checkin.seat.model.SeatState;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Integration tests for concurrent seat holding scenarios.
 * Tests race condition prevention and strong consistency under concurrent access.
 */
@DisplayName("Concurrent Seat Holding")
class ConcurrentSeatHoldingTest extends BaseIntegrationTest {

    @Autowired
    private CheckInService checkInService;

    @Autowired
    private SeatRepository seatRepository;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private CheckInSessionRepository sessionRepository;

    private long flightId;
    private ExecutorService executor;

    @BeforeEach
    void setUp() {
        flightId = 1L;
        executor = Executors.newFixedThreadPool(10);
        flightRepository.truncateFlightsTable();
        sessionRepository.truncateCheckInSessionsTable();
        seatRepository.truncateSeatsTable();

        // Insert a default flight
        flightRepository.insert(TestDataFactory.createFlight(flightId, "SH101", OffsetDateTime.now().plusHours(8)));
    }

    @Test
    @DisplayName("Should ensure only one session can hold a seat under high concurrent load")
    void shouldEnsureOnlyOneSessionCanHoldSeatUnderHighConcurrentLoad() throws Exception {
        // Given - Create multiple sessions trying to hold the same seat
        String seatNumber = "1A";
        int numberOfConcurrentRequests = 20;

        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));

        // Create sessions
        CreateSessionResponse[] sessions = IntStream.range(0, numberOfConcurrentRequests)
                .mapToObj(i -> {
                    CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                    long sessionId = checkInService.createOrGetSession(
                            request.bookingId(), request.flightId(), request.passengerId());
                    return CreateSessionResponse.builder().sessionId(sessionId).build();
                })
                .toArray(CreateSessionResponse[]::new);

        // When - All sessions try to hold the same seat concurrently
        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        CompletableFuture<Void>[] futures = IntStream.range(0, numberOfConcurrentRequests)
                .mapToObj(i -> CompletableFuture.runAsync(() -> {
                    try {
                        checkInService.holdSeat(sessions[i].sessionId(), flightId, seatNumber);
                        successCount.incrementAndGet();
                    } catch (ApiException e) {
                        if (e.getMessage().contains("Seat is not available for hold")) {
                            failureCount.incrementAndGet();
                        } else {
                            fail("Unexpected exception: " + e.getMessage());
                        }
                    }
                }, executor))
                .toArray(CompletableFuture[]::new);

        // Wait for all requests to complete
        CompletableFuture.allOf(futures).get(10, TimeUnit.SECONDS);

        // Then - Exactly one should succeed, others should fail
        assertThat(successCount.get()).isEqualTo(1);
        assertThat(failureCount.get()).isEqualTo(numberOfConcurrentRequests - 1);

        // Verify the seat is held by exactly one session
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.HELD);
        assertThat(seat.heldBySessionId()).isNotNull();

        // Verify only one session has this seat held
        long sessionsWithHeldSeat = IntStream.range(0, numberOfConcurrentRequests)
                .mapToObj(i -> seatRepository.findByHeldSessionId(sessions[i].sessionId()))
                .filter(java.util.Optional::isPresent)
                .count();
        assertThat(sessionsWithHeldSeat).isEqualTo(1);
    }

    @RepeatedTest(5) // Run multiple times to catch intermittent issues
    @DisplayName("Should maintain consistency when multiple seats are contested simultaneously")
    void shouldMaintainConsistencyWhenMultipleSeatsAreContestedSimultaneously() throws Exception {
        // Given - Multiple seats and multiple sessions
        String[] seatNumbers = {"1A", "1B", "2A", "2B"};
        int sessionsPerSeat = 3;
        int totalSessions = seatNumbers.length * sessionsPerSeat;

        // Create sessions
        CreateSessionResponse[] sessions = IntStream.range(0, totalSessions)
                .mapToObj(i -> {
                    CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                    long sessionId = checkInService.createOrGetSession(
                            request.bookingId(), request.flightId(), request.passengerId());
                    return CreateSessionResponse.builder().sessionId(sessionId).build();
                })
                .toArray(CreateSessionResponse[]::new);

        // When - Each group of sessions tries to hold the same seat
        CompletableFuture<Void>[] futures = new CompletableFuture[totalSessions];

        for (int seatIndex = 0; seatIndex < seatNumbers.length; seatIndex++) {
            String seatNumber = seatNumbers[seatIndex];
            seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
            for (int sessionOffset = 0; sessionOffset < sessionsPerSeat; sessionOffset++) {
                int sessionIndex = seatIndex * sessionsPerSeat + sessionOffset;
                futures[sessionIndex] = CompletableFuture.runAsync(() -> {
                    try {
                        checkInService.holdSeat(sessions[sessionIndex].sessionId(), flightId, seatNumber);
                    } catch (ApiException e) {
                        // Expected for most requests - only one per seat should succeed
                        if (!e.getMessage().contains("Seat is not available for hold")) {
                            fail("Unexpected exception: " + e.getMessage());
                        }
                    }
                }, executor);
            }
        }

        // Wait for all requests to complete
        CompletableFuture.allOf(futures).get(15, TimeUnit.SECONDS);

        // Then - Each seat should be held by exactly one session
        for (String seatNumber : seatNumbers) {
            Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
            assertThat(seat.state()).isEqualTo(SeatState.HELD);
            assertThat(seat.heldBySessionId()).isNotNull();
        }

        // Verify no session holds more than one seat
        for (CreateSessionResponse session : sessions) {
            long heldSeats = seatRepository.findByFlight(flightId).stream()
                    .filter(seat -> seat.heldBySessionId() != null &&
                                   seat.heldBySessionId().equals(session.sessionId()) &&
                                   seat.state() == SeatState.HELD)
                    .count();
            assertThat(heldSeats).isLessThanOrEqualTo(1);
        }
    }

    @Test
    @DisplayName("Should handle rapid sequential holds on same seat correctly")
    void shouldHandleRapidSequentialHoldsOnSameSeatCorrectly() {
        // Given
        String seatNumber = "1A";
        CreateSessionResponse[] sessions = IntStream.range(0, 10)
                .mapToObj(i -> {
                    CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                    long sessionId = checkInService.createOrGetSession(
                            request.bookingId(), request.flightId(), request.passengerId());
                    return CreateSessionResponse.builder().sessionId(sessionId).build();
                })
                .toArray(CreateSessionResponse[]::new);

        // When - Rapid sequential attempts to hold the same seat
        int successCount = 0;
        for (CreateSessionResponse session : sessions) {
            try {
                checkInService.holdSeat(session.sessionId(), flightId, seatNumber);
                successCount++;
            } catch (ApiException e) {
                // Expected - only first should succeed
                assertThat(e.getMessage()).contains("Seat is not available for hold");
            }
        }

        // Then - Only one should succeed
        assertThat(successCount).isEqualTo(1);

        // Verify seat state
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isEqualTo(SeatState.HELD);
        assertThat(seat.heldBySessionId()).isNotNull();
    }

    @Test
    @DisplayName("Should maintain consistency when mixing hold and confirm operations concurrently")
    void shouldMaintainConsistencyWhenMixingHoldAndConfirmOperationsConcurrently() throws Exception {
        // Given - Multiple sessions
        String seatNumber = "1A";
        CreateSessionResponse[] sessions = IntStream.range(0, 5)
                .mapToObj(i -> {
                    CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                    long sessionId = checkInService.createOrGetSession(
                            request.bookingId(), request.flightId(), request.passengerId());
                    return CreateSessionResponse.builder().sessionId(sessionId).build();
                })
                .toArray(CreateSessionResponse[]::new);
        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));

        // When - Mix of hold and confirm operations
        CompletableFuture<Void>[] futures = new CompletableFuture[10];

        for (int i = 0; i < 5; i++) {
            final int sessionIndex = i;
            futures[i] = CompletableFuture.runAsync(() -> {
                try {
                    checkInService.holdSeat(sessions[sessionIndex].sessionId(), flightId, seatNumber);
                    // If hold succeeded, try to confirm immediately
                    checkInService.confirmSeat(sessions[sessionIndex].sessionId());
                } catch (ApiException e) {
                    // Expected for most - only one can hold and confirm
                }
            }, executor);
        }

        // Additional holds after some confirms
        for (int i = 0; i < 5; i++) {
            final int sessionIndex = i;
            futures[i + 5] = CompletableFuture.runAsync(() -> {
                try {
                    checkInService.holdSeat(sessions[sessionIndex].sessionId(), flightId, seatNumber);
                } catch (ApiException e) {
                    // Expected - seat should be confirmed by now
                }
            }, executor);
        }

        // Wait for all operations
        CompletableFuture.allOf(futures).get(10, TimeUnit.SECONDS);

        // Then - Seat should be in a consistent final state (either HELD or CONFIRMED)
        Seat seat = seatRepository.findByFlightAndSeatNumber(flightId, seatNumber).orElseThrow();
        assertThat(seat.state()).isIn(SeatState.HELD, SeatState.CONFIRMED);

        if (seat.state() == SeatState.CONFIRMED) {
            assertThat(seat.confirmedSessionId()).isNotNull();
            assertThat(seat.heldBySessionId()).isNull();
        } else {
            assertThat(seat.heldBySessionId()).isNotNull();
            assertThat(seat.confirmedSessionId()).isNull();
        }
    }
}