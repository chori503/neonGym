package com.neongym.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/**
 * Pago registrado: el de una membresía (uno por membresía, por el precio completo) o el de la
 * matrícula del cliente (una vez, cobrada junto con su primer pago).
 * Los pagos no se editan ni se eliminan: un pago erróneo se anula (queda registrado quién,
 * cuándo y por qué) y deja de contar para el saldo y los ingresos.
 */
@Entity
@Table(name = "payments")
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "membership_id", nullable = false)
    private Membership membership;

    /** Mismo cliente de la membresía (lo garantiza una clave foránea compuesta en PostgreSQL). */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "client_id", nullable = false)
    private Client client;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentConcept concept = PaymentConcept.MEMBERSHIP;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal amount;

    @Column(name = "payment_date", nullable = false)
    private LocalDate paymentDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PaymentMethod method;

    @Column(length = 60)
    private String reference;

    @Column(length = 255)
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "registered_by", nullable = false)
    private UserAccount registeredBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private boolean voided = false;

    @Column(name = "voided_at")
    private OffsetDateTime voidedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "voided_by")
    private UserAccount voidedBy;

    @Column(name = "void_reason", length = 255)
    private String voidReason;

    protected Payment() {
        // requerido por JPA
    }

    /** Pago de la membresía. */
    public Payment(Membership membership, BigDecimal amount, LocalDate paymentDate, PaymentMethod method,
                   String reference, String notes, UserAccount registeredBy) {
        this(PaymentConcept.MEMBERSHIP, membership, amount, paymentDate, method, reference, notes, registeredBy);
    }

    /**
     * @param concept    membresía o matrícula; la matrícula se asocia a la membresía con cuyo pago se cobró
     */
    public Payment(PaymentConcept concept, Membership membership, BigDecimal amount, LocalDate paymentDate,
                   PaymentMethod method, String reference, String notes, UserAccount registeredBy) {
        this.concept = concept;
        this.membership = membership;
        this.client = membership.getClient();
        this.amount = amount;
        this.paymentDate = paymentDate;
        this.method = method;
        this.reference = reference;
        this.notes = notes;
        this.registeredBy = registeredBy;
    }

    @PrePersist
    void onCreate() {
        createdAt = OffsetDateTime.now();
    }

    /** Marca el pago como anulado. El motivo es obligatorio. */
    public void voidPayment(UserAccount by, String reason) {
        this.voided = true;
        this.voidedAt = OffsetDateTime.now();
        this.voidedBy = by;
        this.voidReason = reason;
    }

    public Long getId() {
        return id;
    }

    public Client getClient() {
        return client;
    }

    public PaymentConcept getConcept() {
        return concept;
    }

    public Membership getMembership() {
        return membership;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public LocalDate getPaymentDate() {
        return paymentDate;
    }

    public PaymentMethod getMethod() {
        return method;
    }

    public String getReference() {
        return reference;
    }

    public String getNotes() {
        return notes;
    }

    public UserAccount getRegisteredBy() {
        return registeredBy;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public boolean isVoided() {
        return voided;
    }

    public OffsetDateTime getVoidedAt() {
        return voidedAt;
    }

    public UserAccount getVoidedBy() {
        return voidedBy;
    }

    public String getVoidReason() {
        return voidReason;
    }
}
