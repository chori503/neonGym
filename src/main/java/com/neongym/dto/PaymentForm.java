package com.neongym.dto;

import com.neongym.entity.PaymentMethod;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import com.neongym.validation.ValidationPatterns;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/**
 * Registro del pago de una membresía. El monto no se escribe: es el precio completo de la membresía
 * (más la matrícula si es el primer pago del cliente), calculado por el sistema.
 */
public class PaymentForm {

    @NotNull(message = "Seleccione la membresía")
    private Long membershipId;

    @NotNull(message = "La fecha de pago es obligatoria")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate paymentDate;

    @NotNull(message = "Seleccione el método de pago")
    private PaymentMethod method;

    @Size(max = 60, message = "Máximo 60 caracteres")
    @Pattern(regexp = ValidationPatterns.REFERENCE,
            message = "Solo letras, números, espacios, punto, guion o barra; debe empezar y terminar con letra o número")
    private String reference;

    @Size(max = 255, message = "Máximo 255 caracteres")
    @Pattern(regexp = ValidationPatterns.FREE_TEXT, message = "Las notas contienen caracteres no permitidos (< > o de control)")
    private String notes;

    public Long getMembershipId() {
        return membershipId;
    }

    public void setMembershipId(Long membershipId) {
        this.membershipId = membershipId;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public void setPaymentDate(LocalDate paymentDate) {
        this.paymentDate = paymentDate;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public void setMethod(PaymentMethod method) {
        this.method = method;
    }

    public String getReference() {
        return reference;
    }

    public void setReference(String reference) {
        this.reference = reference;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }
}
