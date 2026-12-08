package com.neongym.repository;

import com.neongym.entity.Payment;
import java.math.BigDecimal;
import org.springframework.data.jpa.domain.Specification;

/** Consultas de pagos que Spring Data no genera automáticamente. */
public interface PaymentRepositoryCustom {

    /** Suma de montos de los pagos que cumplen el filtro (0 si no hay ninguno). */
    BigDecimal sumAmount(Specification<Payment> spec);
}
