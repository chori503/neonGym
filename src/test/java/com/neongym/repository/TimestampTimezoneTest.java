package com.neongym.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.neongym.entity.UserAccount;
import com.neongym.support.IntegrationTest;
import jakarta.persistence.EntityManager;
import java.time.ZoneId;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

/**
 * Regresión: las fechas TIMESTAMPTZ deben leerse en la zona del gimnasio y no en UTC.
 * De lo contrario, un registro creado a las 22:00 en El Salvador se mostraría con la fecha del día siguiente.
 */
@IntegrationTest
@Transactional
class TimestampTimezoneTest {

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private EntityManager entityManager;

    @Test
    void timestampsAreReadInGymTimezone() {
        entityManager.clear(); // obliga a leer desde PostgreSQL y no desde la caché de primer nivel

        UserAccount admin = users.findByUsername("admin").orElseThrow();

        ZoneOffset expected = ZoneId.of("America/El_Salvador").getRules().getOffset(admin.getCreatedAt().toInstant());
        assertThat(admin.getCreatedAt().getOffset()).isEqualTo(expected);
    }
}
