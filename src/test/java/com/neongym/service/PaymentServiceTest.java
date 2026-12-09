package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neongym.config.AppProperties;
import com.neongym.dto.PaymentForm;
import com.neongym.dto.PaymentView;
import com.neongym.entity.Client;
import com.neongym.entity.DocumentType;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.entity.Payment;
import com.neongym.entity.PaymentMethod;
import com.neongym.entity.Role;
import com.neongym.entity.UserAccount;
import com.neongym.exception.BusinessException;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.exception.InvalidFieldException;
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

/** Reglas de registro de pagos con fecha fija (hoy = 10/03/2026) y membresía de $25.00. */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    @Mock
    private PaymentRepository repository;
    @Mock
    private MembershipRepository memberships;
    @Mock
    private UserAccountRepository users;

    private PaymentService service;
    private Membership membership;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties("America/El_Salvador", 5, 30, 90);
        Clock clock = Clock.fixed(TODAY.atTime(10, 0).toInstant(ZoneOffset.ofHours(-6)), ZoneId.of("America/El_Salvador"));
        service = new PaymentService(repository, memberships, users, new MembershipStatusCalculator(clock, props), props);

        Client client = new Client("Ana", "Ficticia", DocumentType.DUI, "12345678-4", TODAY);
        MembershipPlan plan = new MembershipPlan("Mensual", null, 30, new BigDecimal("25.00"));
        UserAccount admin = new UserAccount("admin", "x", "Admin", Role.ADMIN);
        membership = new Membership(client, plan, TODAY, TODAY.plusDays(29), new BigDecimal("25.00"), admin);

        lenient().when(memberships.findByIdForUpdate(1L)).thenReturn(Optional.of(membership));
        lenient().when(repository.sumByMembership(any())).thenReturn(BigDecimal.ZERO);
        lenient().when(users.findByUsername("empleado"))
                .thenReturn(Optional.of(new UserAccount("empleado", "x", "Empleado", Role.EMPLOYEE)));
        lenient().when(repository.saveAndFlush(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void registersPartialCashPaymentWithoutReference() {
        PaymentView view = service.register(form("10.5", TODAY, PaymentMethod.CASH, "  "), "empleado");

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(repository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getAmount()).isEqualByComparingTo("10.50").hasScaleOf(2);
        assertThat(saved.getValue().getReference()).isNull();
        assertThat(saved.getValue().getRegisteredBy().getUsername()).isEqualTo("empleado");
        assertThat(view.clientName()).isEqualTo("Ana Ficticia");
    }

    @Test
    void acceptsExactRemainingBalance() {
        when(repository.sumByMembership(any())).thenReturn(new BigDecimal("15.00"));
        service.register(form("10.00", TODAY, PaymentMethod.CASH, null), "empleado");
        verify(repository).saveAndFlush(any());
    }

    @Test
    void rejectsAmountAboveBalance() {
        when(repository.sumByMembership(any())).thenReturn(new BigDecimal("15.00"));

        assertThatThrownBy(() -> service.register(form("10.01", TODAY, PaymentMethod.CASH, null), "empleado"))
                .isInstanceOf(BusinessException.class)
                .hasMessage("El monto ($10.01) supera el saldo pendiente ($10.00)");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void rejectsPaymentsOnFullyPaidOrCancelledMembership() {
        when(repository.sumByMembership(any())).thenReturn(new BigDecimal("25.00"));
        assertThatThrownBy(() -> service.register(form("1.00", TODAY, PaymentMethod.CASH, null), "empleado"))
                .hasMessageContaining("pagada en su totalidad");

        membership.cancel();
        assertThatThrownBy(() -> service.register(form("1.00", TODAY, PaymentMethod.CASH, null), "empleado"))
                .hasMessageContaining("membresía cancelada");
    }

    @Test
    void rejectsFutureOrTooOldPaymentDate() {
        assertThatThrownBy(() -> service.register(form("5", TODAY.plusDays(1), PaymentMethod.CASH, null), "empleado"))
                .hasMessageContaining("no puede ser futura");
        assertThatThrownBy(() -> service.register(form("5", TODAY.minusDays(31), PaymentMethod.CASH, null), "empleado"))
                .hasMessageContaining("anterior al 08/02/2026");
    }

    @Test
    void cardAndTransferRequireReference() {
        assertThatThrownBy(() -> service.register(form("5", TODAY, PaymentMethod.TRANSFER, null), "empleado"))
                .isInstanceOf(InvalidFieldException.class)
                .isNotInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("transferencia");
        assertThatThrownBy(() -> service.register(form("5", TODAY, PaymentMethod.CARD, " "), "empleado"))
                .isInstanceOf(InvalidFieldException.class)
                .hasMessageContaining("tarjeta");
    }

    @Test
    void rejectsDuplicateReferenceAfterNormalizing() {
        when(repository.existsByReferenceIgnoreCaseAndVoidedFalse("TRX 001")).thenReturn(true);

        assertThatThrownBy(() -> service.register(form("5", TODAY, PaymentMethod.TRANSFER, " trx   001 "), "empleado"))
                .isInstanceOf(DuplicateResourceException.class)
                .extracting("field").isEqualTo("reference");
    }

    @Test
    void voidingRecordsWhoWhenAndWhy() {
        Payment payment = new Payment(membership, new BigDecimal("10.00"), TODAY, PaymentMethod.CASH, null, null,
                new UserAccount("empleado", "x", "Empleado", Role.EMPLOYEE));
        when(repository.findById(9L)).thenReturn(Optional.of(payment));
        when(users.findByUsername("admin")).thenReturn(Optional.of(new UserAccount("admin", "x", "Admin", Role.ADMIN)));

        PaymentView view = service.voidPayment(9L, "  Monto digitado mal  ", "admin");

        assertThat(payment.isVoided()).isTrue();
        assertThat(payment.getVoidedAt()).isNotNull();
        assertThat(payment.getVoidReason()).isEqualTo("Monto digitado mal");
        assertThat(view.voidedBy()).isEqualTo("admin");
    }

    @Test
    void cannotVoidTwiceOrWithoutReason() {
        Payment payment = new Payment(membership, new BigDecimal("10.00"), TODAY, PaymentMethod.CASH, null, null, null);
        when(repository.findById(9L)).thenReturn(Optional.of(payment));

        assertThatThrownBy(() -> service.voidPayment(9L, "   ", "admin"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("motivo");
        assertThatThrownBy(() -> service.voidPayment(9L, "abc", "admin"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("mínimo 5");
        assertThat(payment.isVoided()).isFalse();

        payment.voidPayment(new UserAccount("admin", "x", "Admin", Role.ADMIN), "Primera anulación");
        assertThatThrownBy(() -> service.voidPayment(9L, "Segunda anulación", "admin"))
                .isInstanceOf(BusinessException.class).hasMessageContaining("ya está anulado");
    }

    @Test
    void normalizesReference() {
        assertThat(PaymentService.normalizeReference(" ab-12 /x ")).isEqualTo("AB-12 /X");
        assertThat(PaymentService.normalizeReference("   ")).isNull();
        assertThat(PaymentService.normalizeReference(null)).isNull();
    }

    private static PaymentForm form(String amount, LocalDate date, PaymentMethod method, String reference) {
        PaymentForm f = new PaymentForm();
        f.setMembershipId(1L);
        f.setAmount(new BigDecimal(amount));
        f.setPaymentDate(date);
        f.setMethod(method);
        f.setReference(reference);
        return f;
    }
}
