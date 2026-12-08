-- Planes de membresía ofrecidos por el gimnasio
CREATE TABLE membership_plans (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name           VARCHAR(80)   NOT NULL,
    description    VARCHAR(500),
    duration_days  INTEGER       NOT NULL,
    price          NUMERIC(10,2) NOT NULL,
    active         BOOLEAN       NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT ck_plans_name     CHECK (btrim(name) <> ''),
    CONSTRAINT ck_plans_duration CHECK (duration_days BETWEEN 1 AND 3650),
    CONSTRAINT ck_plans_price    CHECK (price >= 0)
);

CREATE UNIQUE INDEX uq_plans_name ON membership_plans (lower(name));
