package com.neongym.demo;

import static org.assertj.core.api.Assertions.assertThat;

import com.neongym.dto.DashboardSummary;
import com.neongym.entity.DocumentType;
import com.neongym.service.DashboardService;
import com.neongym.support.TestcontainersConfiguration;
import com.neongym.validation.DocumentNumbers;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

/**
 * Aplica la migración de demostración en un PostgreSQL propio (perfil "demo") y verifica que los
 * datos ficticios sean coherentes con las reglas del sistema.
 */
@SpringBootTest
@ActiveProfiles({"test", "demo"})
@Import(TestcontainersConfiguration.class)
class DemoDataMigrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private DashboardService dashboard;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    void demoMigrationProducesEveryMembershipStatus() {
        DashboardSummary s = dashboard.summary();

        assertThat(s.totalClients()).isEqualTo(14);
        assertThat(s.activeMemberships()).isEqualTo(5);
        assertThat(s.expiringSoonMemberships()).isEqualTo(3);
        assertThat(s.expiredMemberships()).isEqualTo(4);
        assertThat(s.scheduledMemberships()).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM memberships WHERE cancelled", Integer.class)).isEqualTo(1);
        // 8 membresías pagadas completas ($453) + 7 matrículas de $3 ($21)
        assertThat(s.totalIncome()).isEqualByComparingTo("474.00");
        assertThat(s.enrollmentIncome()).isEqualByComparingTo("21.00");
        // Membresías no canceladas sin pago: 25 + 25 + 25 + 120 + 25
        assertThat(s.pendingBalance()).isEqualByComparingTo("220.00");
    }

    @Test
    void demoDataRespectsBusinessRules() {
        List<String> documents = jdbc.queryForList(
                "SELECT document_number FROM clients WHERE document_type = 'DUI'", String.class);
        assertThat(documents).hasSize(14)
                .allMatch(d -> DocumentNumbers.isValid(DocumentType.DUI, d), "DUI ficticio con dígito verificador válido");

        // Cada pago de membresía es por el precio completo, y cada cliente pagó una sola matrícula
        Integer wrongAmount = jdbc.queryForObject("""
                SELECT count(*) FROM payments p JOIN memberships m ON m.id = p.membership_id
                WHERE p.concept = 'MEMBERSHIP' AND p.amount <> m.applied_price
                """, Integer.class);
        assertThat(wrongAmount).isZero();
        Integer paidClientsWithoutEnrollment = jdbc.queryForObject("""
                SELECT count(DISTINCT client_id) FROM payments p WHERE concept = 'MEMBERSHIP'
                  AND NOT EXISTS (SELECT 1 FROM payments e WHERE e.client_id = p.client_id AND e.concept = 'ENROLLMENT')
                """, Integer.class);
        assertThat(paidClientsWithoutEnrollment).isZero();

        Integer nonExampleEmails = jdbc.queryForObject(
                "SELECT count(*) FROM clients WHERE email NOT LIKE '%@example.com'", Integer.class);
        assertThat(nonExampleEmails).isZero();

        String employeeHash = jdbc.queryForObject("SELECT password_hash FROM users WHERE username = 'empleado'",
                String.class);
        assertThat(encoder.matches("Empleado123!", employeeHash)).isTrue();
    }
}
