package com.skyhigh.checkin.session;

import com.skyhigh.checkin.session.model.CheckInSession;
import com.skyhigh.checkin.session.model.SessionStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

@Repository
public class CheckInSessionRepository {
    private final JdbcTemplate jdbcTemplate;
    private final RowMapper<CheckInSession> mapper = this::mapRow;

    public CheckInSessionRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Optional<CheckInSession> findByBookingId(String bookingId) {
        return jdbcTemplate.query(
                "SELECT * FROM checkin_sessions WHERE booking_id = ?",
                mapper,
                bookingId
        ).stream().findFirst();
    }

    public long createSession(String bookingId, long flightId, String passengerId) {
        return jdbcTemplate.queryForObject(
                """
                INSERT INTO checkin_sessions (booking_id, flight_id, passenger_id, status)
                VALUES (?, ?, ?, 'IN_PROGRESS')
                RETURNING id
                """,
                Long.class,
                bookingId,
                flightId,
                passengerId
        );
    }

    public Optional<CheckInSession> findById(long sessionId) {
        return jdbcTemplate.query(
                "SELECT * FROM checkin_sessions WHERE id = ?",
                mapper,
                sessionId
        ).stream().findFirst();
    }

    public int updateStatus(long sessionId, SessionStatus status) {
        return jdbcTemplate.update(
                "UPDATE checkin_sessions SET status = ?, updated_at = NOW() WHERE id = ?",
                status.name(),
                sessionId
        );
    }

    public int markBaggageResult(long sessionId, int weightKg, int feeInr, SessionStatus status) {
        return jdbcTemplate.update(
                """
                UPDATE checkin_sessions
                SET baggage_weight_kg = ?, excess_fee_inr = ?, status = ?, updated_at = NOW()
                WHERE id = ?
                """,
                weightKg,
                feeInr,
                status.name(),
                sessionId
        );
    }

    public int markPaymentSuccess(long sessionId, String paymentId) {
        return jdbcTemplate.update(
                """
                UPDATE checkin_sessions
                SET status = 'IN_PROGRESS', payment_id = ?, failure_reason = NULL, updated_at = NOW()
                WHERE id = ? AND status = 'WAITING_FOR_PAYMENT'
                """,
                paymentId,
                sessionId
        );
    }

    public int markPaymentFailure(long sessionId, String reason) {
        return jdbcTemplate.update(
                """
                UPDATE checkin_sessions
                SET status = 'FAILED', failure_reason = ?, updated_at = NOW()
                WHERE id = ? AND status = 'WAITING_FOR_PAYMENT'
                """,
                reason,
                sessionId
        );
    }

    public void truncateCheckInSessionsTable() {
        jdbcTemplate.update("TRUNCATE TABLE checkin_sessions RESTART IDENTITY CASCADE");
    }

    private CheckInSession mapRow(ResultSet rs, int rowNum) throws SQLException {
        return CheckInSession.builder()
                .id(rs.getLong("id"))
                .bookingId(rs.getString("booking_id"))
                .flightId(rs.getLong("flight_id"))
                .passengerId(rs.getString("passenger_id"))
                .status(SessionStatus.valueOf(rs.getString("status")))
                .baggageWeightKg((Integer) rs.getObject("baggage_weight_kg"))
                .excessFeeInr((Integer) rs.getObject("excess_fee_inr"))
                .paymentId(rs.getString("payment_id"))
                .failureReason(rs.getString("failure_reason"))
                .build();
    }
}
