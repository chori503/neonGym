package com.neongym.dto;

import com.neongym.entity.MembershipPlan;
import java.math.BigDecimal;

/** Datos de un plan para mostrar en pantalla. */
public record PlanSummary(Long id, String name, String description, int durationDays, BigDecimal price,
                          boolean active) {

    public static PlanSummary from(MembershipPlan p) {
        return new PlanSummary(p.getId(), p.getName(), p.getDescription(), p.getDurationDays(), p.getPrice(),
                p.isActive());
    }
}
