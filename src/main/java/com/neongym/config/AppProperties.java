package com.neongym.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Parámetros de negocio configurables (prefijo {@code app} en application.yml).
 *
 * @param timezone          zona horaria usada para determinar la fecha de "hoy"
 * @param expiringSoonDays  días de anticipación para considerar una membresía próxima a vencer
 * @param maxBackdateDays   días hacia atrás permitidos para la fecha de inicio de una membresía
 *                          (p. ej. registrar hoy una membresía que empezó ayer)
 * @param maxAdvanceDays    días hacia adelante permitidos para programar una membresía
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotBlank String timezone,
        @Min(1) @Max(60) int expiringSoonDays,
        @Min(0) @Max(365) int maxBackdateDays,
        @Min(0) @Max(365) int maxAdvanceDays) {
}
