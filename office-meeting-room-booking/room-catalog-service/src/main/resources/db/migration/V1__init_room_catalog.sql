-- room-catalog-service: V1__init_room_catalog.sql

CREATE TABLE locations (
  id UUID PRIMARY KEY,
  code VARCHAR(32) NOT NULL UNIQUE,
  name VARCHAR(120) NOT NULL,
  timezone VARCHAR(64) NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE rooms (
  id UUID PRIMARY KEY,
  location_id UUID NOT NULL REFERENCES locations(id),
  name VARCHAR(100) NOT NULL,
  floor VARCHAR(32),
  capacity INTEGER NOT NULL CHECK (capacity > 0),
  amenities TEXT[] NOT NULL DEFAULT '{}',
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT uq_rooms_location_name UNIQUE (location_id, name)
);

CREATE TABLE time_slots (
  id UUID PRIMARY KEY,
  room_id UUID NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
  slot_date DATE NOT NULL,
  start_time_utc TIMESTAMPTZ NOT NULL,
  end_time_utc TIMESTAMPTZ NOT NULL,
  active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  CONSTRAINT ck_slot_time_order CHECK (end_time_utc > start_time_utc),
  CONSTRAINT uq_room_slot_window UNIQUE (room_id, start_time_utc, end_time_utc)
);

CREATE INDEX idx_rooms_location_active
  ON rooms (location_id) WHERE active = TRUE;

CREATE INDEX idx_slots_room_date_active
  ON time_slots (room_id, slot_date, start_time_utc)
  WHERE active = TRUE;
