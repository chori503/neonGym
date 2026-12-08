package com.neongym.service;

import com.neongym.config.AppProperties;
import com.neongym.dto.MembershipForm;
import com.neongym.dto.MembershipView;
import com.neongym.entity.Client;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.entity.MembershipStatus;
import com.neongym.entity.UserAccount;
import com.neongym.exception.BusinessException;
import com.neongym.exception.ResourceNotFoundException;
import com.neongym.repository.MembershipRepository;
import com.neongym.repository.MembershipSpecifications;
import com.neongym.repository.PaymentRepository;
import com.neongym.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Asignación, consulta y cancelación de membresías.
 * Reglas: cliente y plan activos, fecha de inicio dentro del rango permitido,
 * sin traslapes con otra membresía no cancelada del mismo cliente.
 */
@Service
@Transactional
public class MembershipService {

    public static final int PAGE_SIZE = 10;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final MembershipRepository repository;
    private final PaymentRepository payments;
    private final ClientService clientService;
    private final PlanService planService;
    private final UserAccountRepository users;
    private final MembershipStatusCalculator calculator;
    private final AppProperties properties;

    public MembershipService(MembershipRepository repository, PaymentRepository payments, ClientService clientService,
                             PlanService planService, UserAccountRepository users,
                             MembershipStatusCalculator calculator, AppProperties properties) {
        this.repository = repository;
        this.payments = payments;
        this.clientService = clientService;
        this.planService = planService;
        this.users = users;
        this.calculator = calculator;
        this.properties = properties;
    }

    public MembershipView assign(MembershipForm form, String actingUsername) {
        Client client = clientService.getClient(form.getClientId());
        if (!client.isActive()) {
            throw new BusinessException("No se puede asignar una membresía a un cliente inactivo");
        }
        MembershipPlan plan = planService.getPlan(form.getPlanId());
        if (!plan.isActive()) {
            throw new BusinessException("El plan seleccionado está inactivo y no puede asignarse");
        }

        LocalDate start = form.getStartDate();
        validateStartDate(start);
        LocalDate end = MembershipStatusCalculator.endDateFor(start, plan.getDurationDays());

        Optional<Membership> overlap = repository
                .findFirstByClientIdAndCancelledFalseAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                        client.getId(), end, start);
        if (overlap.isPresent()) {
            Membership m = overlap.get();
            throw new BusinessException("El cliente ya tiene una membresía del " + DATE.format(m.getStartDate())
                    + " al " + DATE.format(m.getEndDate()) + " que se traslapa con el periodo "
                    + DATE.format(start) + " – " + DATE.format(end) + ".");
        }

        UserAccount creator = users.findByUsername(actingUsername)
                .orElseThrow(() -> new BusinessException("No se pudo identificar al usuario que registra la membresía"));
        Membership membership = new Membership(client, plan, start, end, plan.getPrice(), creator);
        try {
            // flush: si otro usuario registró una membresía traslapada al mismo tiempo, la restricción
            // EXCLUDE de PostgreSQL lo detecta aquí y se informa como error de negocio.
            repository.saveAndFlush(membership);
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessException("El cliente ya tiene una membresía que se traslapa con el periodo seleccionado.");
        }
        return toView(membership, calculator.today(), BigDecimal.ZERO);
    }

    public MembershipView cancel(Long id) {
        Membership membership = getMembership(id);
        BigDecimal paid = payments.sumByMembership(id);
        MembershipView current = toView(membership, calculator.today(), paid);
        if (membership.isCancelled()) {
            throw new BusinessException("La membresía ya está cancelada");
        }
        if (current.status() == MembershipStatus.EXPIRED) {
            throw new BusinessException("No se puede cancelar una membresía vencida");
        }
        if (paid.signum() > 0) {
            throw new BusinessException("No se puede cancelar una membresía con pagos registrados ("
                    + Money.format(paid) + ")");
        }
        membership.cancel();
        return toView(membership, calculator.today(), paid);
    }

    @Transactional(readOnly = true)
    public Page<MembershipView> search(String query, MembershipStatus status, int page) {
        LocalDate today = calculator.today();
        Specification<Membership> spec = MembershipSpecifications.clientMatches(SearchPatterns.contains(query));
        if (status != null) {
            spec = spec.and(MembershipSpecifications.hasStatus(status, today, calculator.expiringSoonLimit(today)));
        }
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
                Sort.by(Sort.Order.desc("endDate"), Sort.Order.desc("id")));
        Page<Membership> result = repository.findAll(spec, pageable);
        Map<Long, BigDecimal> paid = paidAmounts(result.getContent());
        return result.map(m -> toView(m, today, paid.getOrDefault(m.getId(), BigDecimal.ZERO)));
    }

    /** Membresías con saldo pendiente (no canceladas), para elegir a cuál registrar un pago. */
    @Transactional(readOnly = true)
    public Page<MembershipView> searchWithPendingBalance(String query, int page) {
        LocalDate today = calculator.today();
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
                Sort.by(Sort.Order.asc("endDate"), Sort.Order.asc("id")));
        Page<Membership> result = repository.findWithPendingBalance(SearchPatterns.contains(query), pageable);
        Map<Long, BigDecimal> paid = paidAmounts(result.getContent());
        return result.map(m -> toView(m, today, paid.getOrDefault(m.getId(), BigDecimal.ZERO)));
    }

    /** Cantidad de membresías en un estado, calculada en la base de datos con la fecha de hoy. */
    @Transactional(readOnly = true)
    public long countByStatus(MembershipStatus status) {
        LocalDate today = calculator.today();
        return repository.count(MembershipSpecifications.hasStatus(status, today, calculator.expiringSoonLimit(today)));
    }

    /** Las próximas a vencer, de la que vence antes a la que vence después. */
    @Transactional(readOnly = true)
    public List<MembershipView> expiringSoon(int limit) {
        LocalDate today = calculator.today();
        PageRequest pageable = PageRequest.of(0, limit, Sort.by(Sort.Order.asc("endDate"), Sort.Order.asc("id")));
        Page<Membership> result = repository.findAll(MembershipSpecifications.hasStatus(
                MembershipStatus.EXPIRING_SOON, today, calculator.expiringSoonLimit(today)), pageable);
        Map<Long, BigDecimal> paid = paidAmounts(result.getContent());
        return result.map(m -> toView(m, today, paid.getOrDefault(m.getId(), BigDecimal.ZERO))).getContent();
    }

    @Transactional(readOnly = true)
    public List<MembershipView> historyForClient(Long clientId) {
        LocalDate today = calculator.today();
        List<Membership> list = repository.findByClientIdOrderByStartDateDesc(clientId);
        Map<Long, BigDecimal> paid = paidAmounts(list);
        return list.stream().map(m -> toView(m, today, paid.getOrDefault(m.getId(), BigDecimal.ZERO))).toList();
    }

    @Transactional(readOnly = true)
    public MembershipView findById(Long id) {
        return toView(getMembership(id), calculator.today(), payments.sumByMembership(id));
    }

    /**
     * Fecha de inicio sugerida: el día siguiente al fin de la última membresía del cliente
     * si aún no ha vencido (renovación sin cortes); en otro caso, hoy.
     */
    @Transactional(readOnly = true)
    public LocalDate suggestStartDate(Long clientId) {
        LocalDate today = calculator.today();
        return repository.findFirstByClientIdAndCancelledFalseOrderByEndDateDesc(clientId)
                .map(m -> m.getEndDate().plusDays(1))
                .filter(next -> next.isAfter(today))
                .orElse(today);
    }

    public LocalDate minStartDate() {
        return calculator.today().minusDays(properties.maxBackdateDays());
    }

    public LocalDate maxStartDate() {
        return calculator.today().plusDays(properties.maxAdvanceDays());
    }

    private void validateStartDate(LocalDate start) {
        if (start.isBefore(minStartDate())) {
            throw new BusinessException("La fecha de inicio no puede ser anterior al " + DATE.format(minStartDate())
                    + " (máximo " + properties.maxBackdateDays() + " días atrás)");
        }
        if (start.isAfter(maxStartDate())) {
            throw new BusinessException("La fecha de inicio no puede ser posterior al " + DATE.format(maxStartDate())
                    + " (máximo " + properties.maxAdvanceDays() + " días de anticipación)");
        }
    }

    private Membership getMembership(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("La membresía solicitada no existe"));
    }

    /** Total pagado de varias membresías con una sola consulta (evita una consulta por fila). */
    private Map<Long, BigDecimal> paidAmounts(List<Membership> list) {
        Map<Long, BigDecimal> result = new HashMap<>();
        if (!list.isEmpty()) {
            for (Object[] row : payments.sumByMemberships(list.stream().map(Membership::getId).toList())) {
                result.put((Long) row[0], (BigDecimal) row[1]);
            }
        }
        return result;
    }

    private MembershipView toView(Membership m, LocalDate today, BigDecimal paid) {
        Client c = m.getClient();
        return new MembershipView(m.getId(), c.getId(), c.getFullName(), c.getDocumentNumber(), m.getPlan().getName(),
                m.getStartDate(), m.getEndDate(), m.getAppliedPrice(),
                calculator.statusOf(m.getStartDate(), m.getEndDate(), m.isCancelled(), today),
                ChronoUnit.DAYS.between(today, m.getEndDate()), ChronoUnit.DAYS.between(today, m.getStartDate()),
                paid);
    }
}
