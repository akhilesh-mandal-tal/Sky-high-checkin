package com.skyhigh.checkin.flight;

import com.skyhigh.checkin.flight.model.Flight;
import java.time.OffsetDateTime;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class FlightRepository {
    private final JdbcTemplate jdbcTemplate;

    public FlightRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean existsById(long flightId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM flights WHERE id = ?",
                Integer.class,
                flightId
        );
        return count != null && count > 0;
    }

    public void insert(Flight flight) {
        jdbcTemplate.update(
                """
                INSERT INTO flights (id, code, departure_time, checkin_open, checkin_close)
                VALUES (?, ?, ?, ?, ?)
                """,
                flight.id(),
                flight.code(),
                flight.departureTime(),
                flight.checkinOpen(),
                flight.checkinClose()
        );
    }

    public void truncateFlightsTable() {
        jdbcTemplate.update("TRUNCATE TABLE flights RESTART IDENTITY CASCADE");
    }
}
