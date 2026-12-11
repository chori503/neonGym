package com.neongym.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Indicadores del panel principal, todos obtenidos de la base de datos. */
public record DashboardSummary(
        LocalDate today,
        long totalClients,
        long activeClients,
        long activeMemberships,
        long expiringSoonMemberships,
        long expiredMemberships,
        long scheduledMemberships,
        BigDecimal totalIncome,
        BigDecimal monthIncome,
        BigDecimal enrollmentIncome,
        BigDecimal pendingBalance,
        int expiringSoonDays,
        List<MembershipView> expiringSoon,
        List<PaymentView> recentPayments) {
}
