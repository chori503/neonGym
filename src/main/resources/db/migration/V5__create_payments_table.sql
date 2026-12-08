-- Pagos registrados de las membresías (no hay pasarela en línea; solo se registran).
-- El cliente se obtiene a través de la membresía, evitando datos redundantes.
CREATE TABLE payments (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    membership_id  BIGINT        NOT NULL,
    amount         NUMERIC(10,2) NOT NULL,
    payment_date   DATE          NOT NULL,
    method         VARCHAR(20)   NOT NULL,
    reference      VARCHAR(60),
    notes          VARCHAR(255),
    registered_by  BIGINT        NOT NULL,
    created_at     TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT fk_payments_membership FOREIGN KEY (membership_id) REFERENCES memberships (id),
    CONSTRAINT fk_payments_user       FOREIGN KEY (registered_by) REFERENCES users (id),
    CONSTRAINT ck_payments_amount     CHECK (amount > 0),
    CONSTRAINT ck_payments_method     CHECK (method IN ('CASH', 'CARD', 'TRANSFER')),
    CONSTRAINT ck_payments_reference  CHECK (reference IS NULL OR btrim(reference) <> '')
);

-- Una misma referencia (n.º de voucher / transferencia) no puede registrarse dos veces
CREATE UNIQUE INDEX uq_payments_reference ON payments (upper(reference)) WHERE reference IS NOT NULL;

CREATE INDEX ix_payments_membership ON payments (membership_id);
CREATE INDEX ix_payments_date       ON payments (payment_date DESC);
