package com.neongym.dto;

import com.neongym.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Motivo de la anulación de un pago (obligatorio, queda registrado). */
public class VoidPaymentForm {

    @NotBlank(message = "Indique el motivo de la anulación")
    @Size(min = 5, max = 255, message = "El motivo debe tener entre 5 y 255 caracteres")
    @Pattern(regexp = ValidationPatterns.FREE_TEXT, message = "El motivo contiene caracteres no permitidos (< > o de control)")
    private String reason;

    public String getReason() {
        return reason;
    }

    public void setReason(String reason) {
        this.reason = reason;
    }
}
