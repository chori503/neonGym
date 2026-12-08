package com.neongym.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Asignación de un plan a un cliente durante un periodo [startDate, endDate] (ambos inclusive).
 * El estado temporal no se almacena: lo calcula {@code MembershipStatusCalculator}.
 */
@Entity
@Table(name = "memberships")
public class Membership extends AuditableEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "plan_id", nullable = false)
    private MembershipPlan plan;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Column(name = "applied_price", nullable = false, precision = 10, scale = 2)
    private BigDecimal appliedPrice;

    @Column(nullable = false)
    private boolean cancelled = false;

    @Column(name = "cancelled_at")
    private OffsetDateTime cancelledAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by", nullable = false)
    private UserAccount createdBy;

    protected Membership() {
        // requerido por JPA
    }

    public Membership(Client client, MembershipPlan plan, LocalDate startDate, LocalDate endDate,
                      BigDecimal appliedPrice, UserAccount createdBy) {
        this.client = client;
        this.plan = plan;
        this.startDate = startDate;
        this.endDate = endDate;
        this.appliedPrice = appliedPrice;
        this.createdBy = createdBy;
    }

    public void cancel() {
        this.cancelled = true;
        this.cancelledAt = OffsetDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public Client getClient() {
        return client;
    }

    public MembershipPlan getPlan() {
        return plan;
    }

    public LocalDate getStartDate() {
        return startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public BigDecimal getAppliedPrice() {
        return appliedPrice;
    }

    public boolean isCancelled() {
        return cancelled;
    }

    public OffsetDateTime getCancelledAt() {
        return cancelledAt;
    }

    public UserAccount getCreatedBy() {
        return createdBy;
    }
}
