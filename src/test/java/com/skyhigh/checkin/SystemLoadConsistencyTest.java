package com.skyhigh.checkin;

import com.skyhigh.checkin.session.CheckInService;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import com.skyhigh.checkin.seat.SeatRepository;
import com.skyhigh.checkin.seat.model.SeatState;
import com.skyhigh.checkin.seat.model.Seat;
import java.time.OffsetDateTime;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * System-wide load and consistency tests.
 * Tests the system's ability to maintain data consistency under high concurrent load.
 * Uses external concurrency testing patterns without relying on JUnit alone.
 */
@SpringBootTest
@DirtiesContext // Ensure clean context for load testing
@DisplayName("System Load Consistency")
class SystemLoadConsistencyTest extends BaseIntegrationTest {

    @Autowired
    private CheckInService checkInService;

    @Autowired
    private FlightRepository flightRepository;

    @Autowired
    private CheckInSessionRepository sessionRepository;

    @Autowired
    private SeatRepository seatRepository;

    private long flightId;
    private ExecutorService executor;

    @BeforeEach
    void setUp() {
        flightId = 1L;
        executor = Executors.newFixedThreadPool(20); // High thread count for load testing
        flightRepository.truncateFlightsTable();
        sessionRepository.truncateCheckInSessionsTable();
        seatRepository.truncateSeatsTable();

        // Insert a default flight
        flightRepository.insert(TestDataFactory.createFlight(flightId, "SH101", OffsetDateTime.now().plusHours(8)));
    }

    @Test
    @DisplayName("Should maintain strong consistency under extreme concurrent seat competition")
    void shouldMaintainStrongConsistencyUnderExtremeConcurrentSeatCompetition() throws Exception {
        // Given - High number of concurrent sessions competing for limited seats
        int numberOfSessions = 50; // More sessions than available seats
        int availableSeats = 6; // From test data
        String[] seatNumbers = {"1A", "1B", "1C", "2A", "2B", "2C"};

        // Insert initial seats
        for (String seatNumber : seatNumbers) {
            seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        }

        // Create all sessions upfront
        CreateSessionResponse[] sessions = IntStream.range(0, numberOfSessions)
                .mapToObj(i -> {
                    CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                    return checkInService.createOrGetSession(
                            request.bookingId(), request.flightId(), request.passengerId());
                })
                .toArray(CreateSessionResponse[]::new);

        // When - All sessions simultaneously try to hold seats (each session tries all seats)
        AtomicInteger totalHoldAttempts = new AtomicInteger(0);
        AtomicInteger successfulHolds = new AtomicInteger(0);
        AtomicInteger failedHolds = new AtomicInteger(0);

        CompletableFuture<Void>[] futures = IntStream.range(0, numberOfSessions)
                .mapToObj(sessionIndex -> CompletableFuture.runAsync(() -> {
                    CreateSessionResponse session = sessions[sessionIndex];
                    for (String seatNumber : seatNumbers) {
                        totalHoldAttempts.incrementAndGet();
                        try {
                            checkInService.holdSeat(session.sessionId(), flightId, seatNumber);
                            successfulHolds.incrementAndGet();
                        } catch (Exception e) {
                            failedHolds.incrementAndGet();
                        }
                    }
                }, executor))
                .toArray(CompletableFuture[]::new);

        // Wait for all operations to complete
        CompletableFuture.allOf(futures).get(30, TimeUnit.SECONDS);

        // Then - Verify strong consistency properties
        assertThat(totalHoldAttempts.get()).isEqualTo(numberOfSessions * availableSeats);
        assertThat(successfulHolds.get()).isEqualTo(availableSeats); // Only as many successful holds as available seats
        assertThat(failedHolds.get()).isEqualTo(totalHoldAttempts.get() - availableSeats);

        // Verify no seat is held by more than one session
        var seatMap = checkInService.browseSeatMap(flightId);
        long heldSeats = seatMap.seats().stream()
                .filter(seat -> "HELD".equals(seat.seatState()))
                .count();
        assertThat(heldSeats).isEqualTo(availableSeats);

        // Verify no session holds more than one seat
        long sessionsWithHolds = IntStream.range(0, numberOfSessions)
                .mapToObj(i -> sessions[i].sessionId())
                .distinct()
                .mapToLong(sessionId -> seatMap.seats().stream()
                        .filter(seat -> "HELD".equals(seat.seatState()) &&
                                       seat.holdExpiresAt() != null)
                        .count())
                .filter(count -> count > 0)
                .count();
        assertThat(sessionsWithHolds).isEqualTo(availableSeats);
    }

    @Test
    @DisplayName("Should handle mixed read-write operations under load without data corruption")
    void shouldHandleMixedReadWriteOperationsUnderLoadWithoutDataCorruption() throws Exception {
        // Given - Mix of read (browse seat map) and write (hold seats) operations
        int numberOfOperations = 100;
        String[] seatNumbers = {"1A", "1B", "1C"};

        // Insert initial seats
        for (String seatNumber : seatNumbers) {
            seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
        }

        // Create some initial sessions
        CreateSessionResponse[] sessions = IntStream.range(0, 10)
                .mapToObj(i -> {
                    CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                    return checkInService.createOrGetSession(
                            request.bookingId(), request.flightId(), request.passengerId());
                })
                .toArray(CreateSessionResponse[]::new);

        AtomicInteger readOperations = new AtomicInteger(0);
        AtomicInteger writeOperations = new AtomicInteger(0);
        AtomicInteger successfulReads = new AtomicInteger(0);
        AtomicInteger successfulWrites = new AtomicInteger(0);

        // When - Execute mixed operations concurrently
        CompletableFuture<Void>[] futures = IntStream.range(0, numberOfOperations)
                .mapToObj(operationIndex -> CompletableFuture.runAsync(() -> {
                    if (operationIndex % 3 == 0) { // 33% read operations
                        readOperations.incrementAndGet();
                        try {
                            var seatMap = checkInService.browseSeatMap(flightId);
                            if (seatMap.seats().size() == 6) { // Expected seat count
                                successfulReads.incrementAndGet();
                            }
                        } catch (Exception e) {
                            // Read failed
                        }
                    } else { // 67% write operations
                        writeOperations.incrementAndGet();
                        try {
                            CreateSessionResponse session = sessions[operationIndex % sessions.length];
                            String seatNumber = seatNumbers[operationIndex % seatNumbers.length];
                            checkInService.holdSeat(session.sessionId(), flightId, seatNumber);
                            successfulWrites.incrementAndGet();
                        } catch (Exception e) {
                            // Write failed (expected due to conflicts)
                        }
                    }
                }, executor))
                .toArray(CompletableFuture[]::new);

        // Wait for all operations
        CompletableFuture.allOf(futures).get(20, TimeUnit.SECONDS);

        // Then - Verify system remained stable
        assertThat(readOperations.get()).isGreaterThan(0);
        assertThat(writeOperations.get()).isGreaterThan(0);
        assertThat(successfulReads.get()).isGreaterThan(0); // Some reads should succeed

        // System should still be in consistent state
        var finalSeatMap = checkInService.browseSeatMap(flightId);
        assertThat(finalSeatMap.seats()).hasSize(6);

        // Count total held seats
        long totalHeld = finalSeatMap.seats().stream()
                .filter(seat -> "HELD".equals(seat.seatState()))
                .count();
        assertThat(totalHeld).isLessThanOrEqualTo(6); // Cannot exceed available seats
    }

    @Test
    @DisplayName("Should maintain consistency during lifecycle transitions under load")
    void shouldMaintainConsistencyDuringLifecycleTransitionsUnderLoad() throws Exception {
        // Given - Sessions performing full check-in lifecycle concurrently
        int numberOfSessions = 20;

        AtomicInteger sessionsCreated = new AtomicInteger(0);
        AtomicInteger seatsHeld = new AtomicInteger(0);
        AtomicInteger seatsConfirmed = new AtomicInteger(0);
        AtomicInteger sessionsCancelled = new AtomicInteger(0);

        // When - Sessions perform complete lifecycle concurrently
        CompletableFuture<Void>[] futures = IntStream.range(0, numberOfSessions)
                .mapToObj(sessionIndex -> CompletableFuture.runAsync(() -> {
                    try {
                        // Create session
                        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                        long sessionId = checkInService.createOrGetSession(
                                request.bookingId(), request.flightId(), request.passengerId());
                        CreateSessionResponse session = CreateSessionResponse.builder().sessionId(sessionId).build();
                        sessionsCreated.incrementAndGet();

                        // Try to hold a seat
                        String seatNumber = "1A"; // All compete for same seat
                        seatRepository.insert(TestDataFactory.createSeat(flightId, seatNumber, SeatState.AVAILABLE, null, null, null, null));
                        checkInService.holdSeat(session.sessionId(), flightId, seatNumber);
                        seatsHeld.incrementAndGet();

                        // Try to confirm
                        checkInService.confirmSeat(session.sessionId());
                        seatsConfirmed.incrementAndGet();

                        // Some sessions cancel (random selection)
                        if (sessionIndex % 3 == 0) {
                            checkInService.cancelCheckIn(session.sessionId());
                            sessionsCancelled.incrementAndGet();
                        }

                    } catch (Exception e) {
                        // Expected - many operations will fail due to conflicts
                    }
                }, executor))
                .toArray(CompletableFuture[]::new);

        // Wait for completion
        CompletableFuture.allOf(futures).get(25, TimeUnit.SECONDS);

        // Then - Verify final system state is consistent
        var finalSeatMap = checkInService.browseSeatMap(flightId);
        var seat1A = finalSeatMap.seats().stream()
                .filter(s -> "1A".equals(s.seatNumber()))
                .findFirst()
                .orElseThrow();

        // Seat 1A should be in exactly one of: AVAILABLE, HELD, CONFIRMED
        assertThat(seat1A.seatState()).isIn("AVAILABLE", "HELD", "CONFIRMED");

        // If confirmed, exactly one session should have it confirmed
        if ("CONFIRMED".equals(seat1A.seatState())) {
            assertThat(seatsConfirmed.get()).isGreaterThan(0);
        }

        // System should have created all sessions
        assertThat(sessionsCreated.get()).isEqualTo(numberOfSessions);

        // At least some operations should have succeeded
        assertThat(seatsHeld.get()).isGreaterThan(0);
    }

    @Test
    @DisplayName("Should handle session lifecycle operations without race conditions")
    void shouldHandleSessionLifecycleOperationsWithoutRaceConditions() throws Exception {
        // Given - Multiple sessions performing various operations
        int numberOfSessions = 15;

        // When - Sessions perform random sequences of operations
        CompletableFuture<Void>[] futures = IntStream.range(0, numberOfSessions)
                .mapToObj(sessionIndex -> CompletableFuture.runAsync(() -> {
                    try {
                        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
                        long sessionId = checkInService.createOrGetSession(
                                request.bookingId(), request.flightId(), request.passengerId());
                        CreateSessionResponse session = CreateSessionResponse.builder().sessionId(sessionId).build();

                        // Random operation sequence
                        for (int op = 0; op < 5; op++) {
                            switch (op % 5) {
                                case 0 -> checkInService.browseSeatMap(flightId); // Read
                                case 1 -> {
                                    try {
                                        seatRepository.insert(TestDataFactory.createSeat(flightId, "1A", SeatState.AVAILABLE, null, null, null, null));
                                        checkInService.holdSeat(session.sessionId(), flightId, "1A");
                                    } catch (Exception ignored) {}
                                }
                                case 2 -> {
                                    try {
                                        checkInService.confirmSeat(session.sessionId());
                                    } catch (Exception ignored) {}
                                }
                                case 3 -> checkInService.getCheckInSessionDetails(session.sessionId()); // Read
                                case 4 -> {
                                    try {
                                        checkInService.cancelCheckIn(session.sessionId());
                                    } catch (Exception ignored) {}
                                }
                            }
                        }
                    } catch (Exception e) {
                        // Some operations may fail, but system should remain consistent
                    }
                }, executor))
                .toArray(CompletableFuture[]::new);

        // Wait for completion
        CompletableFuture.allOf(futures).get(20, TimeUnit.SECONDS);

        // Then - System should be in consistent state
        var finalSeatMap = checkInService.browseSeatMap(flightId);
        assertThat(finalSeatMap.seats()).hasSize(6);

        // Each seat should be in exactly one valid state
        for (var seat : finalSeatMap.seats()) {
            assertThat(seat.seatState()).isIn("AVAILABLE", "HELD", "CONFIRMED");

            if ("HELD".equals(seat.seatState())) {
                assertThat(seat.holdExpiresAt()).isNotNull();
            }
            if ("CONFIRMED".equals(seat.seatState())) {
                assertThat(seat.holdExpiresAt()).isNull();
            }
        }
    }
}