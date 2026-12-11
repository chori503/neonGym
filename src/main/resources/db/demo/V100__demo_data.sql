-- =====================================================================
-- DATOS DE DEMOSTRACIÓN (FICTICIOS) - solo con el perfil "demo"
-- Se aplica únicamente si spring.flyway.locations incluye classpath:db/demo
-- (ver application-demo.yml). Ningún dato corresponde a personas reales:
-- DUI con prefijo 9xxxxxxx (dígito verificador válido), correos @example.com.
-- Las fechas son relativas al día en que se aplica la migración, de modo que
-- haya membresías en todos los estados.
-- =====================================================================

-- Planes (si ya existe uno con el mismo nombre, se conserva el existente)
INSERT INTO membership_plans (name, description, duration_days, price) VALUES
    ('Pase diario', 'Acceso por un día a sala de máquinas', 1, 3.00),
    ('Mensual', 'Acceso ilimitado a sala de máquinas y clases grupales', 30, 25.00),
    ('Trimestral', 'Tres meses de acceso ilimitado', 90, 65.00),
    ('Semestral', 'Seis meses de acceso ilimitado', 180, 120.00),
    ('Anual', 'Doce meses de acceso ilimitado con evaluación física', 365, 220.00)
ON CONFLICT ((lower(name))) DO NOTHING;

-- Clientes ficticios
INSERT INTO clients (first_name, last_name, document_number, phone, email, registration_date) VALUES
    ('Andrea', 'Morales Demo', '90000001-7', '7000-0001', 'andrea.demo1@example.com', CURRENT_DATE - 115),
    ('Bruno', 'Castillo Demo', '90000002-5', '7000-0002', 'bruno.demo2@example.com', CURRENT_DATE - 110),
    ('Camila', 'Reyes Demo', '90000003-3', '7000-0003', 'camila.demo3@example.com', CURRENT_DATE - 105),
    ('Diego', 'Flores Demo', '90000004-1', '7000-0004', 'diego.demo4@example.com', CURRENT_DATE - 100),
    ('Elena', 'Guzmán Demo', '90000005-9', '7000-0005', 'elena.demo5@example.com', CURRENT_DATE - 95),
    ('Fabio', 'Herrera Demo', '90000006-7', '7000-0006', 'fabio.demo6@example.com', CURRENT_DATE - 90),
    ('Gabriela', 'Ibarra Demo', '90000007-5', '7000-0007', 'gabriela.demo7@example.com', CURRENT_DATE - 85),
    ('Héctor', 'Juárez Demo', '90000008-3', '7000-0008', 'hector.demo8@example.com', CURRENT_DATE - 80),
    ('Irene', 'López Demo', '90000009-1', '7000-0009', 'irene.demo9@example.com', CURRENT_DATE - 75),
    ('Javier', 'Martínez Demo', '90000010-6', '7000-0010', 'javier.demo10@example.com', CURRENT_DATE - 70),
    ('Karla', 'Navarro Demo', '90000011-4', '7000-0011', 'karla.demo11@example.com', CURRENT_DATE - 65),
    ('Luis', 'Ortiz Demo', '90000012-2', '7000-0012', 'luis.demo12@example.com', CURRENT_DATE - 60),
    ('Marta', 'Pineda Demo', '90000013-0', '7000-0013', 'marta.demo13@example.com', CURRENT_DATE - 55),
    ('Nicolás', 'Quintanilla Demo', '90000014-8', '7000-0014', 'nicolas.demo14@example.com', CURRENT_DATE - 50)
ON CONFLICT (document_number) DO NOTHING;

-- Usuario de demostración con rol EMPLOYEE (credenciales de prueba: empleado / Empleado123!)
INSERT INTO users (username, password_hash, full_name, role)
VALUES ('empleado', '$2a$10$9DZOb06alqJ3L8bGuPIdu.PjF7zWfIHX9twHjdPAhpD0fVLDC.eO6', 'Empleado de demostración', 'EMPLOYEE')
ON CONFLICT (username) DO NOTHING;

-- Membresías: fin = inicio + duración - 1 (inclusivo); precio aplicado = precio del plan
INSERT INTO memberships (client_id, plan_id, start_date, end_date, applied_price, created_by)
SELECT c.id, p.id, CURRENT_DATE + v.start_offset, CURRENT_DATE + v.start_offset + p.duration_days - 1, p.price, u.id
FROM (VALUES
    ('90000001-7', 'Mensual', -10),
    ('90000001-7', 'Mensual', -40),
    ('90000002-5', 'Trimestral', -30),
    ('90000003-3', 'Anual', -100),
    ('90000004-1', 'Mensual', -29),
    ('90000005-9', 'Mensual', -27),
    ('90000006-7', 'Mensual', -24),
    ('90000007-5', 'Mensual', -45),
    ('90000008-3', 'Trimestral', -120),
    ('90000009-1', 'Pase diario', -3),
    ('90000010-6', 'Mensual', 7),
    ('90000011-4', 'Semestral', -20),
    ('90000012-2', 'Mensual', -5)
) AS v(document_number, plan_name, start_offset)
JOIN clients c ON c.document_number = v.document_number
JOIN membership_plans p ON lower(p.name) = lower(v.plan_name)
JOIN users u ON u.username = 'admin';

-- Una membresía cancelada (corrección administrativa, sin pagos)
INSERT INTO memberships (client_id, plan_id, start_date, end_date, applied_price, cancelled, cancelled_at, created_by)
SELECT c.id, p.id, CURRENT_DATE - 2, CURRENT_DATE - 2 + p.duration_days - 1, p.price, TRUE, now(), u.id
FROM clients c, membership_plans p, users u
WHERE c.document_number = '90000013-0' AND lower(p.name) = 'mensual' AND u.username = 'admin';

-- Pagos: UN SOLO pago por membresía, por su precio completo (las membresías de los clientes
-- 5, 6, 10, 11 y 12 quedan pendientes de pago)
INSERT INTO payments (membership_id, client_id, concept, amount, payment_date, method, reference, registered_by)
SELECT m.id, c.id, 'MEMBERSHIP', m.applied_price, m.start_date + v.days_after_start, v.method, v.reference, u.id
FROM (VALUES
    ('90000001-7', -40, 0, 'CARD', 'DEMO-V-0001'::varchar),
    ('90000001-7', -10, 0, 'CASH', NULL::varchar),
    ('90000002-5', -30, 0, 'TRANSFER', 'DEMO-T-0002'::varchar),
    ('90000003-3', -100, 0, 'TRANSFER', 'DEMO-T-0003'::varchar),
    ('90000004-1', -29, 0, 'CASH', NULL::varchar),
    ('90000007-5', -45, 1, 'CARD', 'DEMO-V-0004'::varchar),
    ('90000008-3', -120, 0, 'CASH', NULL::varchar),
    ('90000009-1', -3, 0, 'CASH', NULL::varchar)
) AS v(document_number, start_offset, days_after_start, method, reference)
JOIN clients c ON c.document_number = v.document_number
JOIN memberships m ON m.client_id = c.id AND m.start_date = CURRENT_DATE + v.start_offset AND NOT m.cancelled
JOIN users u ON u.username = 'admin';

-- Matrícula: una vez por cliente ficticio, cobrada con su primer pago (mismo día, método y referencia)
INSERT INTO payments (membership_id, client_id, concept, amount, payment_date, method, reference, registered_by)
SELECT DISTINCT ON (p.client_id)
       p.membership_id, p.client_id, 'ENROLLMENT', s.enrollment_fee, p.payment_date, p.method, p.reference,
       p.registered_by
FROM payments p
JOIN clients c ON c.id = p.client_id AND c.document_number LIKE '9000%'
CROSS JOIN app_settings s
WHERE p.concept = 'MEMBERSHIP' AND NOT p.voided AND s.enrollment_fee > 0
ORDER BY p.client_id, p.payment_date, p.id;
