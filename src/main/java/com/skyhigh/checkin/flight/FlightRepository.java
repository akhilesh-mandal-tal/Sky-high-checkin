package com.skyhigh.checkin.flight;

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
}
