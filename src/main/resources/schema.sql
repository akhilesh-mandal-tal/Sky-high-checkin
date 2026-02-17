DROP TABLE IF EXISTS waitlist_entries;
DROP TABLE IF EXISTS seats;
DROP TABLE IF EXISTS checkin_sessions;
DROP TABLE IF EXISTS flights;

CREATE TABLE flights (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    departure_time TIMESTAMP WITH TIME ZONE NOT NULL,
    checkin_open TIMESTAMP WITH TIME ZONE NOT NULL,
    checkin_close TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE checkin_sessions (
    id BIGSERIAL PRIMARY KEY,
    flight_id BIGINT NOT NULL REFERENCES flights(id),
    booking_id VARCHAR(128) NOT NULL UNIQUE,
    passenger_id VARCHAR(128) NOT NULL,
    status VARCHAR(32) NOT NULL,
    baggage_weight_kg INTEGER,
    excess_fee_inr INTEGER,
    payment_id VARCHAR(128),
    failure_reason VARCHAR(256),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE TABLE seats (
    id BIGSERIAL PRIMARY KEY,
    flight_id BIGINT NOT NULL REFERENCES flights(id),
    seat_number VARCHAR(8) NOT NULL,
    state VARCHAR(16) NOT NULL,
    held_by_session_id BIGINT REFERENCES checkin_sessions(id),
    hold_expires_at TIMESTAMP WITH TIME ZONE,
    confirmed_session_id BIGINT REFERENCES checkin_sessions(id),
    cancelled_by_session_id BIGINT REFERENCES checkin_sessions(id),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    UNIQUE (flight_id, seat_number)
);

CREATE TABLE waitlist_entries (
    id BIGSERIAL PRIMARY KEY,
    flight_id BIGINT NOT NULL REFERENCES flights(id),
    seat_number VARCHAR(8) NOT NULL,
    session_id BIGINT NOT NULL REFERENCES checkin_sessions(id),
    status VARCHAR(16) NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    assigned_at TIMESTAMP WITH TIME ZONE
);

CREATE UNIQUE INDEX uq_waitlist_active_per_flight_passenger
ON waitlist_entries (flight_id, session_id)
WHERE status = 'ACTIVE';

CREATE INDEX idx_waitlist_lookup
ON waitlist_entries (flight_id, seat_number, status, created_at);
