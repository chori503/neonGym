package com.neongym.service;

import com.neongym.config.AppProperties;
import com.neongym.dto.PaymentFilter;
import com.neongym.dto.PaymentForm;
import com.neongym.dto.PaymentView;
import com.neongym.entity.Membership;
import com.neongym.entity.Payment;
import com.neongym.entity.UserAccount;
import com.neongym.exception.BusinessException;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.exception.InvalidFieldException;
import com.neongym.exception.ResourceNotFoundException;
import com.neongym.repository.MembershipRepository;
import com.neongym.repository.PaymentRepository;
import com.neongym.repository.PaymentSpecifications;
import com.neongym.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registro y consulta de pagos. Reglas: la membresía no puede estar cancelada, el monto no puede
 * superar el saldo pendiente, la fecha no puede ser futura ni demasiado antigua, y la referencia
 * (obligatoria para tarjeta y transferencia) no puede repetirse.
 */
@Service
@Transactional
public class PaymentService {

    public static final int PAGE_SIZE = 15;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final PaymentRepository repository;
    private final MembershipRepository memberships;
    private final UserAccountRepository users;
    private final MembershipStatusCalculator calculator;
    private final AppProperties properties;

    public PaymentService(PaymentRepository repository, MembershipRepository memberships,
                          UserAccountRepository users, MembershipStatusCalculator calculator,
                          AppProperties properties) {
        this.repository = repository;
        this.memberships = memberships;
        this.users = users;
        this.calculator = calculator;
        this.properties = properties;
    }

    public PaymentView register(PaymentForm form, String actingUsername) {
        // Bloqueo de la membresía: dos pagos simultáneos no pueden superar juntos el precio
        Membership membership = memberships.findByIdForUpdate(form.getMembershipId())
                .orElseThrow(() -> new ResourceNotFoundException("La membresía solicitada no existe"));
        if (membership.isCancelled()) {
            throw new BusinessException("No se pueden registrar pagos en una membresía cancelada");
        }

        BigDecimal paid = repository.sumByMembership(membership.getId());
        BigDecimal balance = membership.getAppliedPrice().subtract(paid);
        if (balance.signum() <= 0) {
            throw new BusinessException("La membresía ya está pagada en su totalidad");
        }
        BigDecimal amount = form.getAmount().setScale(2, RoundingMode.UNNECESSARY);
        if (amount.compareTo(balance) > 0) {
            throw new BusinessException("El monto (" + Money.format(amount) + ") supera el saldo pendiente ("
                    + Money.format(balance) + ")");
        }

        validatePaymentDate(form.getPaymentDate());

        String reference = normalizeReference(form.getReference());
        if (form.getMethod().isReferenceRequired() && reference == null) {
            throw new InvalidFieldException("reference",
                    "La referencia es obligatoria para pagos con " + form.getMethod().getLabel().toLowerCase(Locale.ROOT));
        }
        if (reference != null && repository.existsByReferenceIgnoreCase(reference)) {
            throw duplicateReference();
        }

        UserAccount registeredBy = users.findByUsername(actingUsername)
                .orElseThrow(() -> new BusinessException("No se pudo identificar al usuario que registra el pago"));
        Payment payment = new Payment(membership, amount, form.getPaymentDate(), form.getMethod(), reference,
                blankToNull(form.getNotes()), registeredBy);
        try {
            repository.saveAndFlush(payment);
        } catch (DataIntegrityViolationException ex) {
            // Otro usuario registró la misma referencia al mismo tiempo (índice único en PostgreSQL)
            throw duplicateReference();
        }
        return PaymentView.from(payment);
    }

    @Transactional(readOnly = true)
    public Page<PaymentView> search(PaymentFilter filter, int page) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
                Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("id")));
        return repository.findAll(toSpecification(filter), pageable).map(PaymentView::from);
    }

    /** Total de los pagos que cumplen el filtro (todas las páginas). */
    @Transactional(readOnly = true)
    public BigDecimal total(PaymentFilter filter) {
        return repository.sumAmount(toSpecification(filter));
    }

    /** Los últimos pagos registrados (por fecha de pago y orden de registro). */
    @Transactional(readOnly = true)
    public List<PaymentView> recent(int limit) {
        PageRequest pageable = PageRequest.of(0, limit, Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("id")));
        return repository.findAll(toSpecification(new PaymentFilter()), pageable).map(PaymentView::from).getContent();
    }

    /** Saldo pendiente de cobro de todas las membresías no canceladas. */
    @Transactional(readOnly = true)
    public BigDecimal pendingBalance() {
        return memberships.sumAppliedPriceOfNonCancelled().subtract(repository.sumOfNonCancelledMemberships());
    }

    @Transactional(readOnly = true)
    public List<PaymentView> historyForClient(Long clientId) {
        return repository.findByMembershipClientIdOrderByPaymentDateDescIdDesc(clientId).stream()
                .map(PaymentView::from).toList();
    }

    public LocalDate minPaymentDate() {
        return calculator.today().minusDays(properties.maxBackdateDays());
    }

    public LocalDate today() {
        return calculator.today();
    }

    private Specification<Payment> toSpecification(PaymentFilter filter) {
        Specification<Payment> spec = PaymentSpecifications.clientMatches(SearchPatterns.contains(filter.getQ()));
        if (filter.getFrom() != null) {
            spec = spec.and(PaymentSpecifications.paidOnOrAfter(filter.getFrom()));
        }
        if (filter.getTo() != null) {
            spec = spec.and(PaymentSpecifications.paidOnOrBefore(filter.getTo()));
        }
        if (filter.getMethod() != null) {
            spec = spec.and(PaymentSpecifications.hasMethod(filter.getMethod()));
        }
        return spec;
    }

    private void validatePaymentDate(LocalDate date) {
        if (date.isAfter(calculator.today())) {
            throw new BusinessException("La fecha de pago no puede ser futura");
        }
        if (date.isBefore(minPaymentDate())) {
            throw new BusinessException("La fecha de pago no puede ser anterior al " + DATE.format(minPaymentDate()));
        }
    }

    private static DuplicateResourceException duplicateReference() {
        return new DuplicateResourceException("reference", "Ya existe un pago registrado con esa referencia");
    }

    /** Mayúsculas y espacios simples: "trx 001" y "TRX  001" son la misma referencia. */
    static String normalizeReference(String reference) {
        String r = blankToNull(reference);
        return r == null ? null : r.replaceAll("\\s+", " ").toUpperCase(Locale.ROOT);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
