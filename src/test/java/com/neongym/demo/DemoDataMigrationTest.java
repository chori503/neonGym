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
        assertThat(s.totalIncome()).isEqualByComparingTo("523.00");
        assertThat(s.pendingBalance()).isEqualByComparingTo("150.00");
    }

    @Test
    void demoDataRespectsBusinessRules() {
        List<String> documents = jdbc.queryForList(
                "SELECT document_number FROM clients WHERE document_type = 'DUI'", String.class);
        assertThat(documents).hasSize(14)
                .allMatch(d -> DocumentNumbers.isValid(DocumentType.DUI, d), "DUI ficticio con dígito verificador válido");

        Integer overpaid = jdbc.queryForObject("""
                SELECT count(*) FROM memberships m
                WHERE m.applied_price < (SELECT COALESCE(SUM(p.amount), 0) FROM payments p WHERE p.membership_id = m.id)
                """, Integer.class);
        assertThat(overpaid).isZero();

        Integer nonExampleEmails = jdbc.queryForObject(
                "SELECT count(*) FROM clients WHERE email NOT LIKE '%@example.com'", Integer.class);
        assertThat(nonExampleEmails).isZero();

        String employeeHash = jdbc.queryForObject("SELECT password_hash FROM users WHERE username = 'empleado'",
                String.class);
        assertThat(encoder.matches("Empleado123!", employeeHash)).isTrue();
    }
}
