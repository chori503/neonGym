package com.neongym.dto;

import com.neongym.entity.PaymentConcept;
import com.neongym.entity.PaymentMethod;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Filtros del historial de pagos (todos opcionales). */
public class PaymentFilter {

    /** Qué pagos mostrar según su anulación. Por defecto, solo los válidos. */
    public enum State {
        VALID("Válidos"),
        VOIDED("Anulados"),
        ALL("Todos");

        private final String label;

        State(String label) {
            this.label = label;
        }

        public String getLabel() {
            return label;
        }
    }

    private String q = "";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    private PaymentMethod method;

    private State state = State.VALID;

    private PaymentConcept concept;

    public boolean isInvertedRange() {
        return from != null && to != null && from.isAfter(to);
    }

    public boolean isEmpty() {
        return (q == null || q.isBlank()) && from == null && to == null && method == null && state == State.VALID
                && concept == null;
    }

    public String getQ() {
        return q;
    }

    public void setQ(String q) {
        this.q = q == null ? "" : q.trim();
    }

    public LocalDate getFrom() {
        return from;
    }

    public void setFrom(LocalDate from) {
        this.from = from;
    }

    public LocalDate getTo() {
        return to;
    }

    public void setTo(LocalDate to) {
        this.to = to;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public void setMethod(PaymentMethod method) {
        this.method = method;
    }

    public State getState() {
        return state;
    }

    public void setState(State state) {
        this.state = state == null ? State.VALID : state;
    }

    public PaymentConcept getConcept() {
        return concept;
    }

    public void setConcept(PaymentConcept concept) {
        this.concept = concept;
    }
}
