package com.skyhigh.checkin;

import com.github.javafaker.Faker;
import com.skyhigh.checkin.session.api.CreateSessionRequest;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Factory class for creating test data.
 * Provides consistent test data generation using Faker for realistic values.
 */
public class TestDataFactory {

    private static final Faker faker = new Faker();

    /**
     * Creates a new session creation request with random but valid data.
     */
    public static CreateSessionRequest createSessionRequest(long flightId) {
        return new CreateSessionRequest(
                "BOOKING-" + UUID.randomUUID().toString().substring(0, 8),
                flightId,
                "PASSENGER-" + UUID.randomUUID().toString().substring(0, 8)
        );
    }

    /**
     * Creates a session creation request with specific booking and passenger IDs.
     */
    public static CreateSessionRequest createSessionRequest(long flightId, String bookingId, String passengerId) {
        return new CreateSessionRequest(bookingId, flightId, passengerId);
    }

    /**
     * Generates a random seat number in standard airline format (e.g., "12A", "5F").
     */
    public static String randomSeatNumber() {
        int row = faker.number().numberBetween(1, 30);
        char seat = (char) ('A' + faker.number().numberBetween(0, 6));
        return row + "" + seat;
    }

    /**
     * Generates a random baggage weight within airline limits.
     */
    public static int randomBaggageWeightKg() {
        return faker.number().numberBetween(5, 35);
    }

    /**
     * Creates an OffsetDateTime that represents a time in the future.
     */
    public static OffsetDateTime futureDateTime(int secondsFromNow) {
        return OffsetDateTime.now().plusSeconds(secondsFromNow);
    }

    /**
     * Creates an OffsetDateTime that represents a time in the past.
     */
    public static OffsetDateTime pastDateTime(int secondsAgo) {
        return OffsetDateTime.now().minusSeconds(secondsAgo);
    }
}