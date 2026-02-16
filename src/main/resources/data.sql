INSERT INTO flights (id, code, departure_time, checkin_open, checkin_close)
VALUES
    (1, 'SH101', NOW() + INTERVAL '8 hours', NOW() - INTERVAL '1 hour', NOW() + INTERVAL '6 hours');

INSERT INTO checkin_sessions (id, flight_id, booking_id, passenger_id, status)
VALUES
    (1, 1, 'BOOKING-SH101-P1', 'seed-passenger-1', 'IN_PROGRESS'),
    (2, 1, 'BOOKING-SH101-P2', 'seed-passenger-2', 'IN_PROGRESS');

INSERT INTO seats (flight_id, seat_number, state)
VALUES
    (1, '1A', 'AVAILABLE'),
    (1, '1B', 'AVAILABLE'),
    (1, '1C', 'AVAILABLE'),
    (1, '2A', 'AVAILABLE'),
    (1, '2B', 'AVAILABLE'),
    (1, '2C', 'AVAILABLE');

SELECT setval('flights_id_seq', COALESCE((SELECT MAX(id) FROM flights), 1));
SELECT setval('checkin_sessions_id_seq', COALESCE((SELECT MAX(id) FROM checkin_sessions), 1));
