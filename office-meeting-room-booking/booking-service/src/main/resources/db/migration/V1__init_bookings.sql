-- booking-service: V1__init_bookings.sql

CREATE TABLE bookings (
  id UUID PRIMARY KEY,
  booking_reference VARCHAR(24) NOT NULL UNIQUE,
  idempotency_key VARCHAR(128) NOT NULL,
  request_hash CHAR(64) NOT NULL,
  room_id UUID NOT NULL,
  slot_id UUID NOT NULL,
  location_code VARCHAR(32) NOT NULL,
  room_name VARCHAR(100) NOT NULL,
  venue_timezone VARCHAR(64) NOT NULL,
  slot_date DATE NOT NULL,
  slot_start_utc TIMESTAMPTZ NOT NULL,
  slot_end_utc TIMESTAMPTZ NOT NULL,
  meeting_title VARCHAR(140),
  organizer_email VARCHAR(255) NOT NULL,
  status VARCHAR(16) NOT NULL
    CHECK (status IN ('CONFIRMED', 'CANCELLED')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  cancelled_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX uq_bookings_active_room_slot
  ON bookings (room_id, slot_id)
  WHERE status = 'CONFIRMED';

CREATE UNIQUE INDEX uq_bookings_idempotency_key
  ON bookings (idempotency_key);

CREATE INDEX idx_bookings_organizer_start
  ON bookings (organizer_email, slot_start_utc DESC);

CREATE INDEX idx_bookings_location_date
  ON bookings (location_code, slot_date, slot_start_utc ASC);
