package com.neongym.dto;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Situación de la matrícula de un cliente.
 *
 * @param paid       hay un pago de matrícula válido
 * @param amount     monto pagado (si paid) o monto vigente que se cobrará con el primer pago
 * @param paidOn     fecha del pago (si paid)
 */
public record EnrollmentStatus(boolean paid, BigDecimal amount, LocalDate paidOn) {
}
