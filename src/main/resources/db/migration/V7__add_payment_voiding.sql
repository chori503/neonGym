-- Anulación de pagos: el pago no se elimina; se marca como anulado con fecha, usuario y motivo
-- (trazabilidad). Los pagos anulados no cuentan para el saldo ni para los ingresos.
ALTER TABLE payments
    ADD COLUMN voided      BOOLEAN      NOT NULL DEFAULT FALSE,
    ADD COLUMN voided_at   TIMESTAMPTZ,
    ADD COLUMN voided_by   BIGINT,
    ADD COLUMN void_reason VARCHAR(255);

ALTER TABLE payments
    ADD CONSTRAINT fk_payments_voided_by FOREIGN KEY (voided_by) REFERENCES users (id),
    -- O el pago es válido y no tiene datos de anulación, o está anulado y los tiene todos
    ADD CONSTRAINT ck_payments_void CHECK (
        (NOT voided AND voided_at IS NULL AND voided_by IS NULL AND void_reason IS NULL)
        OR (voided AND voided_at IS NOT NULL AND voided_by IS NOT NULL AND btrim(void_reason) <> '')
    );

-- La referencia debe ser única solo entre pagos válidos: un pago anulado (p. ej. registrado con
-- un monto equivocado) puede volver a registrarse con la misma referencia.
DROP INDEX uq_payments_reference;
CREATE UNIQUE INDEX uq_payments_reference ON payments (upper(reference))
    WHERE reference IS NOT NULL AND NOT voided;
