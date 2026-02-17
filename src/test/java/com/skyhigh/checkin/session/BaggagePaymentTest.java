package com.skyhigh.checkin.session;

import java.time.OffsetDateTime;

import com.skyhigh.checkin.BaseIntegrationTest;
import com.skyhigh.checkin.TestDataFactory;
import com.skyhigh.checkin.api.ApiException;
import com.skyhigh.checkin.session.api.AddBaggageResponse;
import com.skyhigh.checkin.session.api.CreateSessionRequest;
import com.skyhigh.checkin.session.api.CreateSessionResponse;
import com.skyhigh.checkin.session.api.PayBaggageFeeResponse;
import com.skyhigh.checkin.session.model.SessionStatus;
import com.skyhigh.checkin.flight.FlightRepository;
import com.skyhigh.checkin.session.CheckInSessionRepository;
import com.skyhigh.checkin.seat.SeatRepository;
import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Integration tests for baggage addition and payment functionality.
 * Tests the complete baggage workflow including validation, payment requirement, and processing.
 */
@DisplayName("Baggage and Payment")
class BaggagePaymentTest extends BaseIntegrationTest {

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
        flightId = 1L;
        flightRepository.truncateFlightsTable();
        sessionRepository.truncateCheckInSessionsTable();
        seatRepository.truncateSeatsTable();

        // Insert a default flight
        flightRepository.insert(TestDataFactory.createFlight(flightId, "SH101", OffsetDateTime.now().plusHours(8)));
    }

    @Test
    @DisplayName("Should add baggage within weight limit without requiring payment")
    void shouldAddBaggageWithinWeightLimitWithoutRequiringPayment() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        int weightKg = 20; // Within 25kg limit

        // When
        AddBaggageResponse response = checkInService.addBaggage(sessionResponse.sessionId(), weightKg);

        // Then
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.weightKg()).isEqualTo(weightKg);
        assertThat(response.excessKg()).isEqualTo(0);
        assertThat(response.feeInr()).isEqualTo(0);
        assertThat(response.sessionState()).isEqualTo(SessionStatus.IN_PROGRESS.name());

        // Verify in database
        var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
        assertThat(session.status()).isEqualTo(SessionStatus.IN_PROGRESS);
        assertThat(session.baggageWeightKg()).isEqualTo(weightKg);
        assertThat(session.excessFeeInr()).isNull();
    }

    @Test
    @DisplayName("Should add baggage exceeding weight limit and require payment")
    void shouldAddBaggageExceedingWeightLimitAndRequirePayment() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        int weightKg = 30; // Exceeds 25kg limit by 5kg

        // When
        AddBaggageResponse response = checkInService.addBaggage(sessionResponse.sessionId(), weightKg);

        // Then
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.weightKg()).isEqualTo(weightKg);
        assertThat(response.excessKg()).isEqualTo(5); // 30 - 25 = 5
        assertThat(response.feeInr()).isEqualTo(2500); // 5kg * 500 INR/kg
        assertThat(response.sessionState()).isEqualTo(SessionStatus.WAITING_FOR_PAYMENT.name());

        // Verify in database
        var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
        assertThat(session.status()).isEqualTo(SessionStatus.WAITING_FOR_PAYMENT);
        assertThat(session.baggageWeightKg()).isEqualTo(weightKg);
        assertThat(session.excessFeeInr()).isEqualTo(2500);
    }

    @Test
    @DisplayName("Should prevent adding baggage to completed session")
    void shouldPreventAddingBaggageToCompletedSession() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Complete the session
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A");
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1A", SeatState.AVAILABLE, null, null, null, null));
        checkInService.confirmSeat(sessionResponse.sessionId());

        // When & Then - Try to add baggage
        assertThatThrownBy(() -> checkInService.addBaggage(sessionResponse.sessionId(), 20))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.CONFLICT)
                .hasMessageContaining("Cannot add baggage after completion");
    }

    @Test
    @DisplayName("Should update baggage weight when adding multiple times")
    void shouldUpdateBaggageWeightWhenAddingMultipleTimes() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // When - Add baggage multiple times
        checkInService.addBaggage(sessionResponse.sessionId(), 20); // Within limit
        AddBaggageResponse secondResponse = checkInService.addBaggage(sessionResponse.sessionId(), 28); // Requires payment

        // Then - Should update to latest baggage details
        assertThat(secondResponse.weightKg()).isEqualTo(28);
        assertThat(secondResponse.excessKg()).isEqualTo(3); // 28 - 25 = 3
        assertThat(secondResponse.feeInr()).isEqualTo(1500); // 3kg * 500 INR/kg
        assertThat(secondResponse.sessionState()).isEqualTo(SessionStatus.WAITING_FOR_PAYMENT.name());

        // Verify in database
        var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
        assertThat(session.baggageWeightKg()).isEqualTo(28);
        assertThat(session.excessFeeInr()).isEqualTo(1500);
        assertThat(session.status()).isEqualTo(SessionStatus.WAITING_FOR_PAYMENT);
    }

    @RepeatedTest(10) // Test multiple times due to random payment success/failure
    @DisplayName("Should successfully process baggage payment when waiting for payment")
    void shouldSuccessfullyProcessBaggagePaymentWhenWaitingForPayment() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Add baggage requiring payment
        checkInService.addBaggage(sessionResponse.sessionId(), 30);

        // When - Pay baggage fee
        PayBaggageFeeResponse response = checkInService.payBaggageFee(sessionResponse.sessionId());

        // Then - Payment should either succeed or fail (due to mock randomness)
        assertThat(response.sessionId()).isEqualTo(sessionResponse.sessionId());
        assertThat(response.paymentStatus()).isIn("SUCCESS", "FAILED");

        if (response.paymentStatus().equals("SUCCESS")) {
            assertThat(response.paymentId()).isNotNull();
            assertThat(response.sessionState()).isEqualTo(SessionStatus.IN_PROGRESS.name());
            assertThat(response.message()).isEqualTo("Payment processed successfully.");

            // Verify in database
            var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
            assertThat(session.status()).isEqualTo(SessionStatus.IN_PROGRESS);
            assertThat(session.paymentId()).isEqualTo(response.paymentId());
        } else {
            assertThat(response.paymentId()).isNull();
            assertThat(response.sessionState()).isEqualTo(SessionStatus.FAILED.name());
            assertThat(response.message()).isEqualTo("Mock payment failed.");

            // Verify in database
            var session = sessionRepository.findById(sessionResponse.sessionId()).orElseThrow();
            assertThat(session.status()).isEqualTo(SessionStatus.FAILED);
            assertThat(session.failureReason()).isEqualTo("Mock payment failed.");
        }
    }

    @Test
    @DisplayName("Should prevent payment when not waiting for payment")
    void shouldPreventPaymentWhenNotWaitingForPayment() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // When & Then - Try to pay without baggage requiring payment
        assertThatThrownBy(() -> checkInService.payBaggageFee(sessionResponse.sessionId()))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.UNPROCESSABLE_CONTENT)
                .hasMessageContaining("Session is not waiting for payment");
    }

    @Test
    @DisplayName("Should prevent seat confirmation when waiting for payment")
    void shouldPreventSeatConfirmationWhenWaitingForPayment() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Add baggage requiring payment
        checkInService.addBaggage(sessionResponse.sessionId(), 30);
        // Hold a seat
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A");
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1A", SeatState.AVAILABLE, null, null, null, null));

        // When & Then - Try to confirm seat
        assertThatThrownBy(() -> checkInService.confirmSeat(sessionResponse.sessionId()))
                .isInstanceOf(ApiException.class)
                .hasFieldOrPropertyWithValue("httpStatus", HttpStatus.UNPROCESSABLE_CONTENT)
                .hasMessageContaining("Complete baggage payment before confirmation");
    }

    @Test
    @DisplayName("Should allow seat confirmation after successful payment")
    void shouldAllowSeatConfirmationAfterSuccessfulPayment() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Add baggage and hold seat
        checkInService.addBaggage(sessionResponse.sessionId(), 30);
        checkInService.holdSeat(sessionResponse.sessionId(), flightId, "1A");
        seatRepository.insert(TestDataFactory.createSeat(flightId, "1A", SeatState.AVAILABLE, null, null, null, null));

        // Pay baggage fee (may succeed or fail due to mock)
        PayBaggageFeeResponse paymentResponse = checkInService.payBaggageFee(sessionResponse.sessionId());

        if (paymentResponse.paymentStatus().equals("SUCCESS")) {
            // When - Confirm seat after successful payment
            var confirmResponse = checkInService.confirmSeat(sessionResponse.sessionId());

            // Then - Should succeed
            assertThat(confirmResponse.seatState()).isEqualTo("CONFIRMED");
            assertThat(confirmResponse.sessionState()).isEqualTo(SessionStatus.COMPLETED.name());
        } else {
            // If payment failed, confirmation should still fail
            assertThatThrownBy(() -> checkInService.confirmSeat(sessionResponse.sessionId()))
                    .isInstanceOf(ApiException.class)
                    .hasMessageContaining("Payment failed for this session");
        }
    }

    @Test
    @DisplayName("Should include baggage details in session details response")
    void shouldIncludeBaggageDetailsInSessionDetailsResponse() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // Add baggage
        checkInService.addBaggage(sessionResponse.sessionId(), 28); // Requires payment

        // When - Get session details
        var details = checkInService.getCheckInSessionDetails(sessionResponse.sessionId());

        // Then
        assertThat(details.baggage()).isNotNull();
        assertThat(details.baggage().weightKg()).isEqualTo(28);
        assertThat(details.baggage().excessKg()).isEqualTo(3); // 28 - 25 = 3
        assertThat(details.baggage().feeInr()).isEqualTo(1500); // 3kg * 500 INR/kg
        assertThat(details.amountDueInr()).isEqualTo(1500);
        assertThat(details.sessionStatus()).isEqualTo(SessionStatus.WAITING_FOR_PAYMENT.name());
    }

    @Test
    @DisplayName("Should calculate correct fee for exact weight limit")
    void shouldCalculateCorrectFeeForExactWeightLimit() {
        // Given
        CreateSessionRequest request = TestDataFactory.createSessionRequest(flightId);
        long sessionId = checkInService.createOrGetSession(
                request.bookingId(), request.flightId(), request.passengerId());
        CreateSessionResponse sessionResponse = CreateSessionResponse.builder().sessionId(sessionId).build();

        // When - Add baggage exactly at limit
        AddBaggageResponse response = checkInService.addBaggage(sessionResponse.sessionId(), 25);

        // Then - No excess fee
        assertThat(response.weightKg()).isEqualTo(25);
        assertThat(response.excessKg()).isEqualTo(0);
        assertThat(response.feeInr()).isEqualTo(0);
        assertThat(response.sessionState()).isEqualTo(SessionStatus.IN_PROGRESS.name());
    }
}
