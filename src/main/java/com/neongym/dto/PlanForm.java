package com.neongym.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.neongym.validation.ValidationPatterns;
import java.math.BigDecimal;

/** Datos de creación/edición de un plan de membresía. */
public class PlanForm {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(min = 2, max = 80, message = "Entre 2 y 80 caracteres")
    @Pattern(regexp = ValidationPatterns.PLAN_NAME,
            message = "Solo letras, números, espacios y . , ' ( ) / + - ; debe empezar con letra o número")
    private String name;

    @Size(max = 500, message = "Máximo 500 caracteres")
    @Pattern(regexp = ValidationPatterns.FREE_TEXT, message = "La descripción contiene caracteres no permitidos (< > o de control)")
    private String description;

    @NotNull(message = "La duración es obligatoria")
    @Min(value = 1, message = "La duración debe ser de al menos 1 día")
    @Max(value = 3650, message = "La duración no puede superar 3650 días (10 años)")
    private Integer durationDays;

    @NotNull(message = "El precio es obligatorio")
    @DecimalMin(value = "0.00", message = "El precio no puede ser negativo")
    @DecimalMax(value = "99999.99", message = "El precio no puede superar $99,999.99")
    @Digits(integer = 5, fraction = 2, message = "Use como máximo 2 decimales")
    private BigDecimal price;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public Integer getDurationDays() {
        return durationDays;
    }

    public void setDurationDays(Integer durationDays) {
        this.durationDays = durationDays;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }
}
