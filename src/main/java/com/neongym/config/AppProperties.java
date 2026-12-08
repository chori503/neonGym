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
 */
@Validated
@ConfigurationProperties(prefix = "app")
public record AppProperties(
        @NotBlank String timezone,
        @Min(1) @Max(60) int expiringSoonDays) {
}
