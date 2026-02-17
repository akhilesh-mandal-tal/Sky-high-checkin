package com.skyhigh.checkin.seat;

import com.skyhigh.checkin.seat.model.Seat;
import com.skyhigh.checkin.seat.model.SeatState;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class SeatRepository {
    private final JdbcTemplate jdbcTemplate;
    private final RowMapper<Seat> mapper = this::mapRow;

    public SeatRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public List<Seat> findByFlight(long flightId) {
        return jdbcTemplate.query(
                "SELECT * FROM seats WHERE flight_id = ? ORDER BY seat_number",
                mapper,
                flightId
        );
    }

    public Optional<Seat> findByFlightAndSeatNumber(long flightId, String seatNumber) {
        return jdbcTemplate.query(
                "SELECT * FROM seats WHERE flight_id = ? AND seat_number = ?",
                mapper,
                flightId,
                seatNumber
        ).stream().findFirst();
    }

    public Optional<Seat> findByHeldSessionId(long sessionId) {
        return jdbcTemplate.query(
                "SELECT * FROM seats WHERE held_by_session_id = ? AND state = 'HELD'",
                mapper,
                sessionId
        ).stream().findFirst();
    }

    public Optional<Seat> findByConfirmedSessionId(long sessionId) {
        return jdbcTemplate.query(
                "SELECT * FROM seats WHERE confirmed_session_id = ? AND state = 'CONFIRMED'",
                mapper,
                sessionId
        ).stream().findFirst();
    }

    public Optional<Seat> findByCancelledSessionId(long sessionId) {
        return jdbcTemplate.query(
                "SELECT * FROM seats WHERE cancelled_by_session_id = ? AND state = 'AVAILABLE'",
                mapper,
                sessionId
        ).stream().findFirst();
    }

    public int holdSeatIfAvailableOrExpired(
            long flightId,
            String seatNumber,
            long sessionId,
            OffsetDateTime holdExpiresAt,
            OffsetDateTime now
    ) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET state = 'HELD',
                    held_by_session_id = ?,
                    hold_expires_at = ?,
                    confirmed_session_id = NULL,
                    version = version + 1,
                    updated_at = NOW()
                WHERE flight_id = ?
                  AND seat_number = ?
                  AND (
                    state = 'AVAILABLE'
                    OR (state = 'HELD' AND hold_expires_at <= ?)
                    OR (state = 'AVAILABLE' AND cancelled_by_session_id = ?)
                  )
                """,
                sessionId,
                holdExpiresAt,
                flightId,
                seatNumber,
                now,
                sessionId
        );
    }

    public int confirmHeldSeat(long sessionId, OffsetDateTime now) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET state = 'CONFIRMED',
                    confirmed_session_id = ?,
                    hold_expires_at = NULL,
                    held_by_session_id = NULL,
                    version = version + 1,
                    updated_at = NOW()
                WHERE state = 'HELD'
                  AND held_by_session_id = ?
                  AND hold_expires_at > ?
                """,
                sessionId,
                sessionId,
                now
        );
    }

    public int releaseConfirmedSeat(long sessionId) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET state = 'AVAILABLE',
                    confirmed_session_id = NULL,
                    held_by_session_id = NULL,
                    hold_expires_at = NULL,
                    cancelled_by_session_id = ?,
                    version = version + 1,
                    updated_at = NOW()
                WHERE state = 'CONFIRMED'
                  AND confirmed_session_id = ?
                """,
                sessionId, // For cancelled_by_session_id
                sessionId  // For confirmed_session_id matching
        );
    }

    public int releaseHeldSeat(long seatId, long sessionId) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET state = 'AVAILABLE',
                    held_by_session_id = NULL,
                    hold_expires_at = NULL,
                    version = version + 1,
                    updated_at = NOW()
                WHERE id = ?
                  AND state = 'HELD'
                  AND held_by_session_id = ?
                """,
                seatId,
                sessionId
        );
    }

    public int releaseHeldSeatAndMarkCancelled(long seatId, long sessionId) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET state = 'AVAILABLE',
                    held_by_session_id = NULL,
                    hold_expires_at = NULL,
                    cancelled_by_session_id = ?,
                    version = version + 1,
                    updated_at = NOW()
                WHERE id = ?
                  AND state = 'HELD'
                  AND held_by_session_id = ?
                """,
                sessionId, // For cancelled_by_session_id
                seatId,
                sessionId
        );
    }

    public List<Seat> findExpiredHolds(OffsetDateTime now) {
        return jdbcTemplate.query(
                """
                SELECT * FROM seats
                WHERE state = 'HELD'
                  AND hold_expires_at <= ?
                """,
                mapper,
                now
        );
    }

    public int releaseExpiredHold(long seatId, OffsetDateTime now) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET state = 'AVAILABLE',
                    held_by_session_id = NULL,
                    hold_expires_at = NULL,
                    version = version + 1,
                    updated_at = NOW()
                WHERE id = ?
                  AND state = 'HELD'
                  AND hold_expires_at <= ?
                """,
                seatId,
                now
        );
    }

    public int assignHoldFromWaitlist(long flightId, String seatNumber, long sessionId, OffsetDateTime holdExpiresAt) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET state = 'HELD',
                    held_by_session_id = ?,
                    hold_expires_at = ?,
                    confirmed_session_id = NULL,
                    version = version + 1,
                    updated_at = NOW()
                WHERE flight_id = ?
                  AND seat_number = ?
                  AND state = 'AVAILABLE'
                """,
                sessionId,
                holdExpiresAt,
                flightId,
                seatNumber
        );
    }

    public int updateHoldExpiry(long seatId, OffsetDateTime holdExpiresAt) {
        return jdbcTemplate.update(
                """
                UPDATE seats
                SET hold_expires_at = ?, updated_at = NOW()
                WHERE id = ?
                """,
                holdExpiresAt,
                seatId
        );
    }

    public void insert(Seat seat) {
        jdbcTemplate.update(
                """
                INSERT INTO seats (id, flight_id, seat_number, state, held_by_session_id, hold_expires_at, confirmed_session_id, cancelled_by_session_id, version, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, NOW(), NOW())
                """,
                seat.id(),
                seat.flightId(),
                seat.seatNumber(),
                seat.state().name(),
                seat.heldBySessionId(),
                seat.holdExpiresAt(),
                seat.confirmedSessionId(),
                seat.cancelledBySessionId(),
                seat.version()
        );
    }

    public void truncateSeatsTable() {
        jdbcTemplate.update("TRUNCATE TABLE seats RESTART IDENTITY CASCADE");
    }

    private Seat mapRow(ResultSet rs, int rowNum) throws SQLException {
        return Seat.builder()
                .id(rs.getLong("id"))
                .flightId(rs.getLong("flight_id"))
                .seatNumber(rs.getString("seat_number"))
                .state(SeatState.valueOf(rs.getString("state")))
                .heldBySessionId((Long) rs.getObject("held_by_session_id"))
                .holdExpiresAt(rs.getObject("hold_expires_at", OffsetDateTime.class))
                .confirmedSessionId((Long) rs.getObject("confirmed_session_id"))
                .version(rs.getLong("version"))
                .build();
    }
}
