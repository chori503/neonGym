package com.neongym.service;

import com.neongym.entity.AppSettings;
import com.neongym.entity.UserAccount;
import com.neongym.exception.BusinessException;
import com.neongym.repository.AppSettingsRepository;
import com.neongym.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Configuración del sistema guardada en la base de datos (editable por ADMIN sin reiniciar). */
@Service
@Transactional
public class SettingsService {

    private final AppSettingsRepository repository;
    private final UserAccountRepository users;

    public SettingsService(AppSettingsRepository repository, UserAccountRepository users) {
        this.repository = repository;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public AppSettings current() {
        return repository.findById(AppSettings.SINGLETON_ID)
                .orElseThrow(() -> new IllegalStateException("Falta la configuración inicial (migración V9)"));
    }

    /** Datos para mostrar (resueltos dentro de la transacción). */
    @Transactional(readOnly = true)
    public SettingsView view() {
        AppSettings s = current();
        return new SettingsView(s.getEnrollmentFee(), s.getUpdatedAt(),
                s.getUpdatedBy() == null ? null : s.getUpdatedBy().getUsername());
    }

    public record SettingsView(BigDecimal enrollmentFee, OffsetDateTime updatedAt, String updatedBy) {
    }

    @Transactional(readOnly = true)
    public BigDecimal enrollmentFee() {
        return current().getEnrollmentFee();
    }

    public void updateEnrollmentFee(BigDecimal fee, String actingUsername) {
        UserAccount by = users.findByUsername(actingUsername)
                .orElseThrow(() -> new BusinessException("No se pudo identificar al usuario"));
        current().updateEnrollmentFee(fee.setScale(2, RoundingMode.UNNECESSARY), by);
    }
}
