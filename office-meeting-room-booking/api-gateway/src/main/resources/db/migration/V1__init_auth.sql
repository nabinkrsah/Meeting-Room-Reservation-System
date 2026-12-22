-- api-gateway: V1__init_auth.sql
-- Extension beyond the original TRD two-database architecture, approved to support
-- persistent register/login/logout. Owned exclusively by api-gateway.

CREATE TABLE users (
  id UUID PRIMARY KEY,
  email VARCHAR(255) NOT NULL UNIQUE,
  password_hash VARCHAR(100) NOT NULL,
  name VARCHAR(120) NOT NULL,
  role VARCHAR(16) NOT NULL
    CHECK (role IN ('EMPLOYEE', 'OFFICE_ADMIN')),
  created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_users_email ON users (lower(email));
