package com.neongym.dto;

import com.neongym.entity.PaymentMethod;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;

/** Filtros del historial de pagos (todos opcionales). */
public class PaymentFilter {

    private String q = "";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate from;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate to;

    private PaymentMethod method;

    public boolean isInvertedRange() {
        return from != null && to != null && from.isAfter(to);
    }

    public boolean isEmpty() {
        return (q == null || q.isBlank()) && from == null && to == null && method == null;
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
}
