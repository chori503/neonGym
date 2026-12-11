package com.neongym.service;

import com.neongym.config.AppProperties;
import com.neongym.dto.EnrollmentStatus;
import com.neongym.dto.PaymentCharge;
import com.neongym.dto.PaymentFilter;
import com.neongym.dto.PaymentForm;
import com.neongym.dto.PaymentReceipt;
import com.neongym.dto.PaymentView;
import com.neongym.entity.Client;
import com.neongym.entity.Membership;
import com.neongym.entity.Payment;
import com.neongym.entity.PaymentConcept;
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
 * Registro, consulta y anulación de pagos. Reglas: un solo pago por membresía, por su precio completo;
 * la matrícula se cobra una vez por cliente, junto con su primer pago; la membresía no puede estar
 * cancelada; la fecha no puede ser futura ni demasiado antigua; y la referencia (obligatoria para tarjeta
 * y transferencia) no puede repetirse entre pagos válidos del mismo concepto.
 * Un pago anulado se conserva (con usuario, fecha y motivo) pero no cuenta para saldos ni ingresos.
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
    private final SettingsService settings;

    public PaymentService(PaymentRepository repository, MembershipRepository memberships,
                          UserAccountRepository users, MembershipStatusCalculator calculator,
                          AppProperties properties, SettingsService settings) {
        this.repository = repository;
        this.memberships = memberships;
        this.users = users;
        this.calculator = calculator;
        this.properties = properties;
        this.settings = settings;
    }

    /** Lo que se cobrará al pagar la membresía: su precio y, si es el primer pago del cliente, la matrícula. */
    @Transactional(readOnly = true)
    public PaymentCharge chargeFor(Long membershipId) {
        Membership membership = memberships.findById(membershipId)
                .orElseThrow(() -> new ResourceNotFoundException("La membresía solicitada no existe"));
        return chargeFor(membership);
    }

    private PaymentCharge chargeFor(Membership membership) {
        BigDecimal fee = settings.enrollmentFee();
        boolean enrollmentPending = fee.signum() > 0 && !repository.existsByClientIdAndConceptAndVoidedFalse(
                membership.getClient().getId(), PaymentConcept.ENROLLMENT);
        return new PaymentCharge(membership.getAppliedPrice(), enrollmentPending ? fee : BigDecimal.ZERO);
    }

    /**
     * Registra el pago COMPLETO de una membresía (un solo pago por membresía). Si el cliente aún no ha
     * pagado la matrícula, se cobra en la misma operación como un segundo concepto.
     */
    public PaymentReceipt register(PaymentForm form, String actingUsername) {
        // Bloqueo de la membresía: dos registros simultáneos no pueden generar dos pagos
        Membership membership = memberships.findByIdForUpdate(form.getMembershipId())
                .orElseThrow(() -> new ResourceNotFoundException("La membresía solicitada no existe"));
        if (membership.isCancelled()) {
            throw new BusinessException("No se pueden registrar pagos en una membresía cancelada");
        }
        if (membership.getAppliedPrice().signum() <= 0) {
            throw new BusinessException("La membresía no tiene costo; no requiere pago");
        }
        if (repository.existsByMembershipIdAndConceptAndVoidedFalse(membership.getId(), PaymentConcept.MEMBERSHIP)) {
            throw new BusinessException("La membresía ya tiene su pago registrado");
        }

        validatePaymentDate(form.getPaymentDate());

        String reference = normalizeReference(form.getReference());
        if (form.getMethod().isReferenceRequired() && reference == null) {
            throw new InvalidFieldException("reference",
                    "La referencia es obligatoria para pagos con " + form.getMethod().getLabel().toLowerCase(Locale.ROOT));
        }
        if (reference != null && repository.existsByReferenceIgnoreCaseAndConceptAndVoidedFalse(
                reference, PaymentConcept.MEMBERSHIP)) {
            throw duplicateReference();
        }

        UserAccount registeredBy = users.findByUsername(actingUsername)
                .orElseThrow(() -> new BusinessException("No se pudo identificar al usuario que registra el pago"));
        PaymentCharge charge = chargeFor(membership);
        String notes = blankToNull(form.getNotes());
        try {
            repository.save(new Payment(PaymentConcept.MEMBERSHIP, membership, charge.membershipAmount(),
                    form.getPaymentDate(), form.getMethod(), reference, notes, registeredBy));
            if (charge.includesEnrollment()) {
                repository.save(new Payment(PaymentConcept.ENROLLMENT, membership, charge.enrollmentAmount(),
                        form.getPaymentDate(), form.getMethod(), reference, notes, registeredBy));
            }
            repository.flush();
        } catch (DataIntegrityViolationException ex) {
            // Índices únicos de PostgreSQL: otro usuario registró al mismo tiempo el pago, la matrícula
            // o la misma referencia
            throw new BusinessException("No se pudo registrar: otro usuario registró este pago o esta referencia "
                    + "al mismo tiempo. Revise el historial del cliente e intente de nuevo.");
        }
        Client client = membership.getClient();
        return new PaymentReceipt(client.getId(), client.getFullName(), membership.getPlan().getName(),
                charge.membershipAmount(), charge.enrollmentAmount());
    }

    /**
     * Anula un pago. Solo ADMIN (ver SecurityConfig). El pago se conserva para la trazabilidad y deja
     * de contar; su referencia puede volver a usarse. La matrícula se cobró junto con el pago de una
     * membresía, por lo que se anula con él (y se volverá a cobrar con el siguiente pago).
     *
     * @return el pago anulado; si arrastró la matrícula, {@code enrollmentAlsoVoided} lo indica
     */
    public VoidResult voidPayment(Long id, String reason, String actingUsername) {
        Payment payment = getPayment(id);
        if (payment.isVoided()) {
            throw new BusinessException("El pago ya está anulado");
        }
        if (payment.getConcept() == PaymentConcept.ENROLLMENT) {
            throw new BusinessException("La matrícula se anula junto con el pago de la membresía con el que se cobró");
        }
        String cleanReason = blankToNull(reason);
        if (cleanReason == null || cleanReason.length() < 5) {
            throw new BusinessException("Indique el motivo de la anulación (mínimo 5 caracteres)");
        }
        UserAccount by = users.findByUsername(actingUsername)
                .orElseThrow(() -> new BusinessException("No se pudo identificar al usuario que anula el pago"));
        payment.voidPayment(by, cleanReason);
        List<Payment> enrollments = repository.findByMembershipIdAndConceptAndVoidedFalse(
                payment.getMembership().getId(), PaymentConcept.ENROLLMENT);
        enrollments.forEach(e -> e.voidPayment(by, "Anulada junto con el pago de la membresía: " + cleanReason));
        return new VoidResult(PaymentView.from(payment), !enrollments.isEmpty());
    }

    /** Resultado de una anulación. */
    public record VoidResult(PaymentView payment, boolean enrollmentAlsoVoided) {
    }

    /** Matrícula del cliente: pagada (con monto y fecha) o pendiente (con el monto vigente). */
    @Transactional(readOnly = true)
    public EnrollmentStatus enrollmentOf(Long clientId) {
        return repository.findFirstByClientIdAndConceptAndVoidedFalse(clientId, PaymentConcept.ENROLLMENT)
                .map(p -> new EnrollmentStatus(true, p.getAmount(), p.getPaymentDate()))
                .orElseGet(() -> new EnrollmentStatus(false, settings.enrollmentFee(), null));
    }

    @Transactional(readOnly = true)
    public PaymentView findById(Long id) {
        return PaymentView.from(getPayment(id));
    }

    @Transactional(readOnly = true)
    public Page<PaymentView> search(PaymentFilter filter, int page) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
                Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("id")));
        return repository.findAll(toSpecification(filter), pageable).map(PaymentView::from);
    }

    /**
     * Total de los pagos que cumplen el filtro (todas las páginas). Con el estado "Anulados" suma los
     * anulados; en cualquier otro caso, solo los válidos (un pago anulado nunca cuenta como ingreso).
     */
    @Transactional(readOnly = true)
    public BigDecimal total(PaymentFilter filter) {
        boolean voided = filter.getState() == PaymentFilter.State.VOIDED;
        return repository.sumAmount(toSpecification(filter).and(PaymentSpecifications.isVoided(voided)));
    }

    /** Los últimos pagos registrados (por fecha de pago y orden de registro). */
    @Transactional(readOnly = true)
    public List<PaymentView> recent(int limit) {
        PageRequest pageable = PageRequest.of(0, limit, Sort.by(Sort.Order.desc("paymentDate"), Sort.Order.desc("id")));
        // El filtro por defecto muestra solo pagos válidos
        return repository.findAll(toSpecification(new PaymentFilter()), pageable).map(PaymentView::from).getContent();
    }

    /** Ingresos por matrículas (pagos válidos), para el desglose del dashboard. */
    @Transactional(readOnly = true)
    public BigDecimal enrollmentIncome() {
        return repository.sumAmount(PaymentSpecifications.hasConcept(PaymentConcept.ENROLLMENT)
                .and(PaymentSpecifications.isVoided(false)));
    }

    /** Saldo pendiente de cobro (precio de membresías no canceladas aún no pagadas; sin matrículas). */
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
        if (filter.getConcept() != null) {
            spec = spec.and(PaymentSpecifications.hasConcept(filter.getConcept()));
        }
        if (filter.getState() == PaymentFilter.State.VALID) {
            spec = spec.and(PaymentSpecifications.isVoided(false));
        } else if (filter.getState() == PaymentFilter.State.VOIDED) {
            spec = spec.and(PaymentSpecifications.isVoided(true));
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

    private Payment getPayment(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El pago solicitado no existe"));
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
