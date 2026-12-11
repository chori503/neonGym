package com.neongym.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.neongym.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** Verifica que el contexto arranca y que Flyway aplicó todas las migraciones con éxito. */
@IntegrationTest
class FlywayMigrationTest {

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void allMigrationsAreAppliedSuccessfully() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success ORDER BY installed_rank", String.class);
        Integer failed = jdbc.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE NOT success", Integer.class);

        assertThat(versions).startsWith("1", "2", "3", "4", "5", "6", "7", "8", "9");
        assertThat(failed).isZero();
    }

    @Test
    void expectedTablesExist() {
        List<String> tables = jdbc.queryForList("""
                SELECT table_name FROM information_schema.tables
                WHERE table_schema = 'public' AND table_type = 'BASE TABLE'
                """, String.class);

        assertThat(tables).contains("users", "clients", "membership_plans", "memberships", "payments");
    }
}
