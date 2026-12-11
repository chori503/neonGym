package com.neongym.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;

/** Valores configurables del sistema. */
public class SettingsForm {

    @NotNull(message = "El monto de la matrícula es obligatorio")
    @DecimalMin(value = "0.00", message = "La matrícula no puede ser negativa")
    @DecimalMax(value = "9999.99", message = "La matrícula no puede superar $9,999.99")
    @Digits(integer = 4, fraction = 2, message = "Use como máximo 2 decimales")
    private BigDecimal enrollmentFee;

    public BigDecimal getEnrollmentFee() {
        return enrollmentFee;
    }

    public void setEnrollmentFee(BigDecimal enrollmentFee) {
        this.enrollmentFee = enrollmentFee;
    }
}
