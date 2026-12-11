package com.neongym.service;

import com.neongym.config.AppProperties;
import com.neongym.dto.DashboardSummary;
import com.neongym.dto.PaymentFilter;
import com.neongym.entity.MembershipStatus;
import com.neongym.repository.ClientRepository;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reúne los indicadores del dashboard reutilizando las consultas de cada módulo. */
@Service
@Transactional(readOnly = true)
public class DashboardService {

    static final int LIST_SIZE = 5;

    private final ClientRepository clients;
    private final MembershipService membershipService;
    private final PaymentService paymentService;
    private final MembershipStatusCalculator calculator;
    private final AppProperties properties;

    public DashboardService(ClientRepository clients, MembershipService membershipService,
                            PaymentService paymentService, MembershipStatusCalculator calculator,
                            AppProperties properties) {
        this.clients = clients;
        this.membershipService = membershipService;
        this.paymentService = paymentService;
        this.calculator = calculator;
        this.properties = properties;
    }

    public DashboardSummary summary() {
        LocalDate today = calculator.today();

        PaymentFilter thisMonth = new PaymentFilter();
        thisMonth.setFrom(today.withDayOfMonth(1));
        thisMonth.setTo(today);

        return new DashboardSummary(
                today,
                clients.count(),
                clients.countByActiveTrue(),
                membershipService.countByStatus(MembershipStatus.ACTIVE),
                membershipService.countByStatus(MembershipStatus.EXPIRING_SOON),
                membershipService.countByStatus(MembershipStatus.EXPIRED),
                membershipService.countByStatus(MembershipStatus.SCHEDULED),
                paymentService.total(new PaymentFilter()),
                paymentService.total(thisMonth),
                paymentService.enrollmentIncome(),
                paymentService.pendingBalance(),
                properties.expiringSoonDays(),
                membershipService.expiringSoon(LIST_SIZE),
                paymentService.recent(LIST_SIZE));
    }
}
