-- Necesaria para combinar igualdad (client_id) y rangos de fechas en una restricción EXCLUDE
CREATE EXTENSION IF NOT EXISTS btree_gist;

-- Asignación de un plan a un cliente durante un periodo.
-- El estado temporal (ACTIVA / PRÓXIMA A VENCER / VENCIDA / PROGRAMADA) se calcula
-- a partir de las fechas; solo la cancelación se almacena.
CREATE TABLE memberships (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    client_id      BIGINT        NOT NULL,
    plan_id        BIGINT        NOT NULL,
    start_date     DATE          NOT NULL,
    end_date       DATE          NOT NULL,
    applied_price  NUMERIC(10,2) NOT NULL,
    cancelled      BOOLEAN       NOT NULL DEFAULT FALSE,
    cancelled_at   TIMESTAMPTZ,
    created_by     BIGINT        NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT fk_memberships_client  FOREIGN KEY (client_id)  REFERENCES clients (id),
    CONSTRAINT fk_memberships_plan    FOREIGN KEY (plan_id)    REFERENCES membership_plans (id),
    CONSTRAINT fk_memberships_user    FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_memberships_dates   CHECK (end_date >= start_date),
    CONSTRAINT ck_memberships_price   CHECK (applied_price >= 0),
    CONSTRAINT ck_memberships_cancel  CHECK (cancelled = (cancelled_at IS NOT NULL)),

    -- Un cliente no puede tener dos membresías vigentes que se traslapen en fechas
    CONSTRAINT ex_memberships_no_overlap EXCLUDE USING gist (
        client_id WITH =,
        daterange(start_date, end_date, '[]') WITH &&
    ) WHERE (NOT cancelled)
);

CREATE INDEX ix_memberships_client   ON memberships (client_id);
CREATE INDEX ix_memberships_plan     ON memberships (plan_id);
CREATE INDEX ix_memberships_end_date ON memberships (end_date) WHERE NOT cancelled;
