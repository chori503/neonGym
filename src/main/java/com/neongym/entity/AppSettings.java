package com.neongym.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;

/** Configuración del sistema editable por ADMIN. Tabla de una sola fila (id = 1). */
@Entity
@Table(name = "app_settings")
public class AppSettings {

    public static final short SINGLETON_ID = 1;

    @Id
    private Short id;

    /** Monto de la matrícula, cobrada una sola vez por cliente junto con su primer pago. */
    @Column(name = "enrollment_fee", nullable = false, precision = 10, scale = 2)
    private BigDecimal enrollmentFee;

    @Column(name = "updated_at", nullable = false)
    private OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private UserAccount updatedBy;

    protected AppSettings() {
        // requerido por JPA
    }

    public void updateEnrollmentFee(BigDecimal fee, UserAccount by) {
        this.enrollmentFee = fee;
        this.updatedBy = by;
        this.updatedAt = OffsetDateTime.now();
    }

    public BigDecimal getEnrollmentFee() {
        return enrollmentFee;
    }

    public OffsetDateTime getUpdatedAt() {
        return updatedAt;
    }

    public UserAccount getUpdatedBy() {
        return updatedBy;
    }
}
