package com.neongym.db;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.neongym.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Comprueba directamente en PostgreSQL las restricciones de integridad definidas por Flyway.
 * Son la última línea de defensa si una validación de la aplicación fallara.
 */
@IntegrationTest
class DatabaseConstraintsTest {

    @Autowired
    private JdbcTemplate jdbc;

    private long userId;
    private long clientId;
    private long planId;

    @BeforeEach
    void setUp() {
        // No se vacían "users" (administrador inicial, V6) ni "membership_plans" (plan Mensual, V9),
        // que usan otras pruebas
        cleanTables();
        userId = insert("INSERT INTO users (username, password_hash, full_name, role) "
                + "VALUES ('db-tester', 'x', 'Usuario Prueba', 'EMPLOYEE') "
                + "ON CONFLICT (username) DO UPDATE SET full_name = EXCLUDED.full_name RETURNING id");
        clientId = insert("INSERT INTO clients (first_name, last_name, document_number) "
                + "VALUES ('Ana', 'Prueba', '00000001-1') RETURNING id");
        planId = insert("INSERT INTO membership_plans (name, duration_days, price) "
                + "VALUES ('Plan BD Prueba', 30, 25.00) RETURNING id");
    }

    /**
     * Esta es la única prueba que confirma (commit) datos; el resto usa @Transactional y revierte.
     * Se limpia al terminar para que las demás pruebas partan de tablas vacías.
     */
    @AfterEach
    void cleanUp() {
        cleanTables();
        jdbc.update("DELETE FROM users WHERE username = 'db-tester'");
    }

    private void cleanTables() {
        jdbc.execute("TRUNCATE payments, memberships, clients RESTART IDENTITY CASCADE");
        jdbc.update("DELETE FROM membership_plans WHERE name IN ('Plan BD Prueba', 'Malo', 'Malo2')");
    }

    @Test
    void rejectsDuplicateClientDocument() {
        assertThatThrownBy(() -> jdbc.update("INSERT INTO clients (first_name, last_name, document_number) "
                + "VALUES ('Otro', 'Cliente', '00000001-1')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsDuplicateEmailIgnoringCase() {
        jdbc.update("UPDATE clients SET email = 'ana@example.com' WHERE id = ?", clientId);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO clients (first_name, last_name, document_number, email) "
                + "VALUES ('Otra', 'Persona', '00000002-2', 'ANA@example.com')"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsPlanWithNonPositiveDurationOrNegativePrice() {
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO membership_plans (name, duration_days, price) VALUES ('Malo', 0, 10)"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update(
                "INSERT INTO membership_plans (name, duration_days, price) VALUES ('Malo2', 30, -1)"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsMembershipEndingBeforeItStarts() {
        assertThatThrownBy(() -> insertMembership("2026-03-10", "2026-03-01", false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsOverlappingMembershipsForSameClient() {
        insertMembership("2026-01-01", "2026-01-30", false);

        assertThatThrownBy(() -> insertMembership("2026-01-30", "2026-02-28", false))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void allowsConsecutiveOrCancelledOverlappingMemberships() {
        insertMembership("2026-01-01", "2026-01-30", false);

        assertThatCode(() -> insertMembership("2026-01-31", "2026-03-01", false)).doesNotThrowAnyException();
        assertThatCode(() -> insertMembership("2026-01-15", "2026-02-13", true)).doesNotThrowAnyException();
    }

    @Test
    void rejectsNonPositivePaymentAndDuplicateReference() {
        long first = insertMembership("2026-01-01", "2026-01-30", false);
        long second = insertMembership("2026-01-31", "2026-03-01", false);

        assertThatThrownBy(() -> insertPayment(first, "0.00", null))
                .isInstanceOf(DataIntegrityViolationException.class);

        insertPayment(first, "25.00", "TRX-100");
        assertThatThrownBy(() -> insertPayment(second, "25.00", "trx-100"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void onlyOneValidPaymentPerMembership() {
        long membershipId = insertMembership("2026-01-01", "2026-01-30", false);
        insertPayment(membershipId, "25.00", null);

        assertThatThrownBy(() -> insertPayment(membershipId, "25.00", null))
                .isInstanceOf(DataIntegrityViolationException.class);

        // Anulado el primero, se permite registrar el pago de nuevo
        jdbc.update("UPDATE payments SET voided = TRUE, voided_at = now(), voided_by = ?, void_reason = 'Error'", userId);
        assertThatCode(() -> insertPayment(membershipId, "25.00", null)).doesNotThrowAnyException();
    }

    @Test
    void onlyOneValidEnrollmentPerClientAndItMayShareTheReference() {
        long first = insertMembership("2026-01-01", "2026-01-30", false);
        long second = insertMembership("2026-01-31", "2026-03-01", false);
        insertPayment(first, "MEMBERSHIP", clientId, "25.00", "TRX-500");

        // La misma transacción cubre membresía + matrícula
        assertThatCode(() -> insertPayment(first, "ENROLLMENT", clientId, "3.00", "TRX-500")).doesNotThrowAnyException();
        // Segunda matrícula válida del mismo cliente: rechazada
        assertThatThrownBy(() -> insertPayment(second, "ENROLLMENT", clientId, "3.00", null))
                .isInstanceOf(DataIntegrityViolationException.class);
        // Concepto desconocido: rechazado
        assertThatThrownBy(() -> insertPayment(second, "DONATION", clientId, "3.00", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void paymentClientMustBeTheMembershipClient() {
        long membershipId = insertMembership("2026-01-01", "2026-01-30", false);
        long otherClient = insert("INSERT INTO clients (first_name, last_name, document_number) "
                + "VALUES ('Otro', 'Cliente', '00000002-6') RETURNING id");

        assertThatThrownBy(() -> insertPayment(membershipId, "MEMBERSHIP", otherClient, "25.00", null))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void rejectsMalformedPhoneAndDocumentFormats() {
        // Teléfono: solo ####-#### iniciando con 2, 6 o 7
        assertThatThrownBy(() -> jdbc.update("UPDATE clients SET phone = '7123-45AB' WHERE id = ?", clientId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("UPDATE clients SET phone = '+503 71234567' WHERE id = ?", clientId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> jdbc.update("UPDATE clients SET phone = '7123-4567' WHERE id = ?", clientId))
                .doesNotThrowAnyException();
        // Documento: el formato depende del tipo
        assertThatThrownBy(() -> jdbc.update("INSERT INTO clients (first_name, last_name, document_type, document_number) "
                + "VALUES ('X', 'Y', 'DUI', '1234567A-1')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbc.update("INSERT INTO clients (first_name, last_name, document_type, document_number) "
                + "VALUES ('X', 'Y', 'PASSPORT', 'pas-123456')"))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatCode(() -> jdbc.update("INSERT INTO clients (first_name, last_name, document_type, document_number) "
                + "VALUES ('X', 'Y', 'PASSPORT', 'PAS123456')")).doesNotThrowAnyException();
    }

    @Test
    void voidedPaymentRequiresDateUserAndReason() {
        long membershipId = insertMembership("2026-01-01", "2026-01-30", false);
        insertPayment(membershipId, "10.00", "TRX-200");

        // Marcado como anulado sin motivo ni usuario: inconsistente
        assertThatThrownBy(() -> jdbc.update("UPDATE payments SET voided = TRUE, voided_at = now()"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // Datos de anulación en un pago válido: inconsistente
        assertThatThrownBy(() -> jdbc.update("UPDATE payments SET void_reason = 'error'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        // Anulación completa: válida
        assertThatCode(() -> jdbc.update("UPDATE payments SET voided = TRUE, voided_at = now(), voided_by = ?, "
                + "void_reason = 'Monto equivocado'", userId)).doesNotThrowAnyException();
    }

    @Test
    void referenceOfVoidedPaymentCanBeReused() {
        long membershipId = insertMembership("2026-01-01", "2026-01-30", false);
        long other = insertMembership("2026-01-31", "2026-03-01", false);
        insertPayment(membershipId, "25.00", "TRX-300");
        jdbc.update("UPDATE payments SET voided = TRUE, voided_at = now(), voided_by = ?, void_reason = 'Monto equivocado'",
                userId);

        assertThatCode(() -> insertPayment(membershipId, "25.00", "trx-300")).doesNotThrowAnyException();
        // Pero no puede haber dos pagos VÁLIDOS de membresía con la misma referencia
        assertThatThrownBy(() -> insertPayment(other, "25.00", "TRX-300"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private long insertMembership(String start, String end, boolean cancelled) {
        return jdbc.queryForObject("""
                INSERT INTO memberships (client_id, plan_id, start_date, end_date, applied_price,
                                         cancelled, cancelled_at, created_by)
                VALUES (?, ?, ?::date, ?::date, 25.00, ?, CASE WHEN ? THEN now() END, ?)
                RETURNING id
                """, Long.class, clientId, planId, start, end, cancelled, cancelled, userId);
    }

    private void insertPayment(long membershipId, String amount, String reference) {
        insertPayment(membershipId, "MEMBERSHIP", clientId, amount, reference);
    }

    private void insertPayment(long membershipId, String concept, long client, String amount, String reference) {
        jdbc.update("INSERT INTO payments (membership_id, client_id, concept, amount, payment_date, method, reference, "
                + "registered_by) VALUES (?, ?, ?, ?::numeric, CURRENT_DATE, 'CASH', ?, ?)",
                membershipId, client, concept, amount, reference, userId);
    }

    private long insert(String sql) {
        return jdbc.queryForObject(sql, Long.class);
    }
}
