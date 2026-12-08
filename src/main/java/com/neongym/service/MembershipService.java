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
import com.neongym.repository.UserAccountRepository;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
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
    private final ClientService clientService;
    private final PlanService planService;
    private final UserAccountRepository users;
    private final MembershipStatusCalculator calculator;
    private final AppProperties properties;

    public MembershipService(MembershipRepository repository, ClientService clientService, PlanService planService,
                             UserAccountRepository users, MembershipStatusCalculator calculator,
                             AppProperties properties) {
        this.repository = repository;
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
        return toView(membership, calculator.today());
    }

    public MembershipView cancel(Long id) {
        Membership membership = getMembership(id);
        MembershipView current = toView(membership, calculator.today());
        if (membership.isCancelled()) {
            throw new BusinessException("La membresía ya está cancelada");
        }
        if (!current.cancellable()) {
            throw new BusinessException("No se puede cancelar una membresía vencida");
        }
        membership.cancel();
        return toView(membership, calculator.today());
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
        return repository.findAll(spec, pageable).map(m -> toView(m, today));
    }

    @Transactional(readOnly = true)
    public List<MembershipView> historyForClient(Long clientId) {
        LocalDate today = calculator.today();
        return repository.findByClientIdOrderByStartDateDesc(clientId).stream().map(m -> toView(m, today)).toList();
    }

    @Transactional(readOnly = true)
    public MembershipView findById(Long id) {
        return toView(getMembership(id), calculator.today());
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

    private MembershipView toView(Membership m, LocalDate today) {
        Client c = m.getClient();
        return new MembershipView(m.getId(), c.getId(), c.getFullName(), c.getDocumentNumber(), m.getPlan().getName(),
                m.getStartDate(), m.getEndDate(), m.getAppliedPrice(),
                calculator.statusOf(m.getStartDate(), m.getEndDate(), m.isCancelled(), today),
                ChronoUnit.DAYS.between(today, m.getEndDate()), ChronoUnit.DAYS.between(today, m.getStartDate()));
    }
}
