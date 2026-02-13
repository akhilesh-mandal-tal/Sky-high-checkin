package com.skyhigh.checkin.waitlist;

import com.skyhigh.checkin.waitlist.model.WaitlistEntry;
import com.skyhigh.checkin.waitlist.model.WaitlistStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class WaitlistRepository {
    private final JdbcTemplate jdbcTemplate;
    private final RowMapper<WaitlistEntry> mapper = this::mapRow;

    public WaitlistRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public long addActive(long flightId, String seatNumber, long sessionId) {
        try {
            return jdbcTemplate.queryForObject(
                    """
                    INSERT INTO waitlist_entries (flight_id, seat_number, session_id, status)
                    VALUES (?, ?, ?, 'ACTIVE')
                    RETURNING id
                    """,
                    Long.class,
                    flightId,
                    seatNumber,
                    sessionId
            );
        } catch (DuplicateKeyException exception) {
            return -1L;
        }
    }

    public Optional<WaitlistEntry> nextActiveForSeatForUpdate(long flightId, String seatNumber) {
        List<WaitlistEntry> entries = jdbcTemplate.query(
                """
                SELECT * FROM waitlist_entries
                WHERE flight_id = ?
                  AND seat_number = ?
                  AND status = 'ACTIVE'
                ORDER BY created_at ASC
                FOR UPDATE SKIP LOCKED
                LIMIT 1
                """,
                mapper,
                flightId,
                seatNumber
        );
        return entries.stream().findFirst();
    }

    public int markAssigned(long waitlistId) {
        return jdbcTemplate.update(
                """
                UPDATE waitlist_entries
                SET status = 'ASSIGNED',
                    assigned_at = NOW()
                WHERE id = ?
                """,
                waitlistId
        );
    }

    public int cancelActiveBySession(long sessionId) {
        return jdbcTemplate.update(
                """
                UPDATE waitlist_entries
                SET status = 'CANCELLED'
                WHERE session_id = ? AND status = 'ACTIVE'
                """,
                sessionId
        );
    }

    public Optional<WaitlistEntry> findById(long waitlistId) {
        return jdbcTemplate.query(
                "SELECT * FROM waitlist_entries WHERE id = ?",
                mapper,
                waitlistId
        ).stream().findFirst();
    }

    private WaitlistEntry mapRow(ResultSet rs, int rowNum) throws SQLException {
        return WaitlistEntry.builder()
                .id(rs.getLong("id"))
                .flightId(rs.getLong("flight_id"))
                .seatNumber(rs.getString("seat_number"))
                .sessionId(rs.getLong("session_id"))
                .status(WaitlistStatus.valueOf(rs.getString("status")))
                .createdAt(rs.getObject("created_at", OffsetDateTime.class))
                .build();
    }
}
