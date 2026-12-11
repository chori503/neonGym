-- =====================================================================
-- Modelo de cobro definitivo:
--   * Un solo pago por membresía, por el precio completo (sin abonos).
--   * Matrícula única por cliente, cobrada junto con su primer pago.
--   * Monto de la matrícula configurable (pantalla Configuración, solo ADMIN).
-- =====================================================================

-- 1. Configuración del sistema: una única fila (id = 1)
CREATE TABLE app_settings (
    id              SMALLINT      PRIMARY KEY DEFAULT 1,
    enrollment_fee  NUMERIC(10,2) NOT NULL,
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_by      BIGINT,

    CONSTRAINT ck_app_settings_single_row CHECK (id = 1),
    CONSTRAINT ck_app_settings_fee        CHECK (enrollment_fee >= 0 AND enrollment_fee <= 9999.99),
    CONSTRAINT fk_app_settings_user       FOREIGN KEY (updated_by) REFERENCES users (id)
);
INSERT INTO app_settings (id, enrollment_fee) VALUES (1, 3.00);

-- 2. Plan Mensual de $25 (si ya existe un plan con ese nombre se respeta el existente)
INSERT INTO membership_plans (name, description, duration_days, price)
VALUES ('Mensual', 'Acceso ilimitado a sala de máquinas y clases grupales', 30, 25.00)
ON CONFLICT ((lower(name))) DO NOTHING;

-- 3. Concepto del pago y cliente
ALTER TABLE payments
    ADD COLUMN concept   VARCHAR(20) NOT NULL DEFAULT 'MEMBERSHIP',
    ADD COLUMN client_id BIGINT;

UPDATE payments p SET client_id = m.client_id FROM memberships m WHERE m.id = p.membership_id;

ALTER TABLE payments
    ALTER COLUMN client_id SET NOT NULL,
    ADD CONSTRAINT ck_payments_concept CHECK (concept IN ('MEMBERSHIP', 'ENROLLMENT'));

-- El cliente del pago debe ser el mismo de la membresía (clave foránea compuesta)
ALTER TABLE memberships ADD CONSTRAINT uq_memberships_id_client UNIQUE (id, client_id);
ALTER TABLE payments
    ADD CONSTRAINT fk_payments_membership_client
        FOREIGN KEY (membership_id, client_id) REFERENCES memberships (id, client_id);

-- Si una membresía tiene varios pagos válidos (abonos del modelo anterior), no se decide aquí cuál
-- conservar: la migración se detiene con instrucciones para que un ADMIN anule los sobrantes.
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM payments WHERE NOT voided
               GROUP BY membership_id HAVING count(*) > 1) THEN
        RAISE EXCEPTION 'Hay membresías con más de un pago válido (abonos del modelo anterior). '
            'Anule desde la aplicación (versión anterior) los pagos sobrantes y vuelva a iniciar. '
            'Consulta: SELECT membership_id, count(*) FROM payments WHERE NOT voided GROUP BY 1 HAVING count(*) > 1';
    END IF;
END $$;

-- 4. Reglas de unicidad entre pagos válidos (los anulados no cuentan)
--    a) Un solo pago de membresía por membresía
CREATE UNIQUE INDEX uq_payments_one_per_membership ON payments (membership_id)
    WHERE concept = 'MEMBERSHIP' AND NOT voided;
--    b) Una sola matrícula por cliente
CREATE UNIQUE INDEX uq_payments_one_enrollment_per_client ON payments (client_id)
    WHERE concept = 'ENROLLMENT' AND NOT voided;
--    c) La referencia identifica una transacción, que puede cubrir membresía + matrícula:
--       única por concepto entre pagos válidos
DROP INDEX uq_payments_reference;
CREATE UNIQUE INDEX uq_payments_reference ON payments (upper(reference), concept)
    WHERE reference IS NOT NULL AND NOT voided;

CREATE INDEX ix_payments_client ON payments (client_id);

-- Nota: los pagos parciales registrados con el modelo anterior (abonos) se conservan tal cual;
-- la membresía se muestra como "Pago parcial". Para regularizarla, un ADMIN anula ese pago y
-- registra el pago completo.
