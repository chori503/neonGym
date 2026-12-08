package com.neongym.service;

import java.math.BigDecimal;
import java.util.Locale;

/** Formato de montos en dólares para mensajes al usuario (p. ej. "$1,250.00"). */
public final class Money {

    private Money() {
    }

    public static String format(BigDecimal amount) {
        return String.format(Locale.US, "$%,.2f", amount);
    }
}
