package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neongym.config.AppProperties;
import com.neongym.dto.MembershipForm;
import com.neongym.dto.MembershipView;
import com.neongym.entity.Client;
import com.neongym.entity.DocumentType;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.entity.MembershipStatus;
import com.neongym.entity.Role;
import com.neongym.entity.UserAccount;
import com.neongym.exception.BusinessException;
import com.neongym.repository.MembershipRepository;
import com.neongym.repository.PaymentRepository;
import com.neongym.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Reglas de asignación de membresías con fecha fija (hoy = 10/03/2026). */
@ExtendWith(MockitoExtension.class)
class MembershipServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    @Mock
    private MembershipRepository repository;
    @Mock
    private PaymentRepository payments;
    @Mock
    private ClientService clientService;
    @Mock
    private PlanService planService;
    @Mock
    private UserAccountRepository users;

    private MembershipService service;
    private Client client;
    private MembershipPlan plan;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties("America/El_Salvador", 5, 30, 90);
        Clock clock = Clock.fixed(TODAY.atTime(9, 0).toInstant(ZoneOffset.ofHours(-6)), ZoneId.of("America/El_Salvador"));
        service = new MembershipService(repository, payments, clientService, planService, users,
                new MembershipStatusCalculator(clock, props), props);

        client = new Client("Ana", "Ficticia", DocumentType.DUI, "12345678-4", TODAY);
        plan = new MembershipPlan("Mensual", null, 30, new BigDecimal("25.00"));
        lenient().when(clientService.getClient(1L)).thenReturn(client);
        lenient().when(planService.getPlan(2L)).thenReturn(plan);
        lenient().when(users.findByUsername("empleado"))
                .thenReturn(Optional.of(new UserAccount("empleado", "x", "Empleado", Role.EMPLOYEE)));
        lenient().when(repository.saveAndFlush(any(Membership.class))).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(payments.sumByMembership(any())).thenReturn(BigDecimal.ZERO);
    }

    @Test
    void assignComputesEndDateAndCopiesPlanPrice() {
        MembershipView view = service.assign(form(TODAY), "empleado");

        ArgumentCaptor<Membership> saved = ArgumentCaptor.forClass(Membership.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getStartDate()).isEqualTo(TODAY);
        assertThat(saved.getValue().getEndDate()).isEqualTo(LocalDate.of(2026, 4, 8));
        assertThat(saved.getValue().getAppliedPrice()).isEqualByComparingTo("25.00");
        assertThat(saved.getValue().getCreatedBy().getUsername()).isEqualTo("empleado");
        assertThat(view.status()).isEqualTo(MembershipStatus.ACTIVE);
    }

    @Test
    void futureStartProducesScheduledMembership() {
        assertThat(service.assign(form(TODAY.plusDays(3)), "empleado").status()).isEqualTo(MembershipStatus.SCHEDULED);
    }

    @Test
    void rejectsInactiveClient() {
        client.setActive(false);
        assertThatThrownBy(() -> service.assign(form(TODAY), "empleado"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("cliente inactivo");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsInactivePlan() {
        plan.setActive(false);
        assertThatThrownBy(() -> service.assign(form(TODAY), "empleado"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("plan seleccionado está inactivo");
    }

    @Test
    void rejectsStartDateOutsideAllowedRange() {
        assertThatThrownBy(() -> service.assign(form(TODAY.minusDays(31)), "empleado"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("anterior al 08/02/2026");
        assertThatThrownBy(() -> service.assign(form(TODAY.plusDays(91)), "empleado"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("posterior al 08/06/2026");
        // Los límites exactos sí se permiten
        service.assign(form(TODAY.minusDays(30)), "empleado");
        service.assign(form(TODAY.plusDays(90)), "empleado");
    }

    @Test
    void rejectsOverlapWithExistingMembership() {
        Membership existing = new Membership(client, plan, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 30),
                plan.getPrice(), null);
        when(repository.findFirstByClientIdAndCancelledFalseAndStartDateLessThanEqualAndEndDateGreaterThanEqual(
                any(), any(), any())).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.assign(form(TODAY), "empleado"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("del 01/03/2026 al 30/03/2026")
                .hasMessageContaining("10/03/2026 – 08/04/2026");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void suggestsDayAfterCurrentMembershipOrToday() {
        Membership current = new Membership(client, plan, LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 30),
                plan.getPrice(), null);
        when(repository.findFirstByClientIdAndCancelledFalseOrderByEndDateDesc(1L)).thenReturn(Optional.of(current));
        assertThat(service.suggestStartDate(1L)).isEqualTo(LocalDate.of(2026, 3, 31));

        Membership expired = new Membership(client, plan, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 30),
                plan.getPrice(), null);
        when(repository.findFirstByClientIdAndCancelledFalseOrderByEndDateDesc(1L)).thenReturn(Optional.of(expired));
        assertThat(service.suggestStartDate(1L)).isEqualTo(TODAY);

        when(repository.findFirstByClientIdAndCancelledFalseOrderByEndDateDesc(anyLong())).thenReturn(Optional.empty());
        assertThat(service.suggestStartDate(1L)).isEqualTo(TODAY);
    }

    @Test
    void cancelRulesForExpiredAndAlreadyCancelled() {
        Membership expired = new Membership(client, plan, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 1, 30),
                plan.getPrice(), null);
        when(repository.findById(5L)).thenReturn(Optional.of(expired));
        assertThatThrownBy(() -> service.cancel(5L)).hasMessageContaining("vencida");

        Membership active = new Membership(client, plan, TODAY, TODAY.plusDays(29), plan.getPrice(), null);
        when(repository.findById(6L)).thenReturn(Optional.of(active));
        assertThat(service.cancel(6L).status()).isEqualTo(MembershipStatus.CANCELLED);
        assertThat(active.getCancelledAt()).isNotNull();
        assertThatThrownBy(() -> service.cancel(6L)).hasMessageContaining("ya está cancelada");
    }

    @Test
    void cannotCancelMembershipWithPayments() {
        Membership active = new Membership(client, plan, TODAY, TODAY.plusDays(29), plan.getPrice(), null);
        when(repository.findById(7L)).thenReturn(Optional.of(active));
        when(payments.sumByMembership(7L)).thenReturn(new BigDecimal("10.00"));

        assertThatThrownBy(() -> service.cancel(7L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("con pagos registrados ($10.00)");
        assertThat(active.isCancelled()).isFalse();
    }

    private static MembershipForm form(LocalDate start) {
        MembershipForm f = new MembershipForm();
        f.setClientId(1L);
        f.setPlanId(2L);
        f.setStartDate(start);
        return f;
    }
}
