package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neongym.config.AppProperties;
import com.neongym.dto.PaymentForm;
import com.neongym.dto.PaymentReceipt;
import com.neongym.entity.Client;
import com.neongym.entity.DocumentType;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.entity.Payment;
import com.neongym.entity.PaymentConcept;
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
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Reglas de cobro con fecha fija (hoy = 10/03/2026): un solo pago por membresía por su precio completo
 * ($25.00) y la matrícula ($3.00) una vez por cliente, junto con su primer pago.
 */
@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 3, 10);

    @Mock
    private PaymentRepository repository;
    @Mock
    private MembershipRepository memberships;
    @Mock
    private UserAccountRepository users;
    @Mock
    private SettingsService settings;

    private PaymentService service;
    private Membership membership;

    @BeforeEach
    void setUp() {
        AppProperties props = new AppProperties("America/El_Salvador", 5, 30, 90);
        Clock clock = Clock.fixed(TODAY.atTime(10, 0).toInstant(ZoneOffset.ofHours(-6)), ZoneId.of("America/El_Salvador"));
        service = new PaymentService(repository, memberships, users, new MembershipStatusCalculator(clock, props), props,
                settings);

        Client client = new Client("Ana", "Ficticia", DocumentType.DUI, "12345678-4", TODAY);
        MembershipPlan plan = new MembershipPlan("Mensual", null, 30, new BigDecimal("25.00"));
        UserAccount admin = new UserAccount("admin", "x", "Admin", Role.ADMIN);
        membership = new Membership(client, plan, TODAY, TODAY.plusDays(29), new BigDecimal("25.00"), admin);

        lenient().when(memberships.findByIdForUpdate(1L)).thenReturn(Optional.of(membership));
        lenient().when(settings.enrollmentFee()).thenReturn(new BigDecimal("3.00"));
        lenient().when(users.findByUsername("empleado"))
                .thenReturn(Optional.of(new UserAccount("empleado", "x", "Empleado", Role.EMPLOYEE)));
        lenient().when(users.findByUsername("admin")).thenReturn(Optional.of(admin));
        lenient().when(repository.save(any(Payment.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void firstPaymentChargesFullPriceAndEnrollment() {
        when(repository.existsByClientIdAndConceptAndVoidedFalse(any(), eq(PaymentConcept.ENROLLMENT))).thenReturn(false);

        PaymentReceipt receipt = service.register(form(TODAY, PaymentMethod.CASH, null), "empleado");

        ArgumentCaptor<Payment> saved = ArgumentCaptor.forClass(Payment.class);
        verify(repository, times(2)).save(saved.capture());
        assertThat(saved.getAllValues()).extracting(Payment::getConcept)
                .containsExactly(PaymentConcept.MEMBERSHIP, PaymentConcept.ENROLLMENT);
        assertThat(saved.getAllValues().get(0).getAmount()).isEqualByComparingTo("25.00");
        assertThat(saved.getAllValues().get(1).getAmount()).isEqualByComparingTo("3.00");
        assertThat(saved.getAllValues()).allMatch(p -> p.getClient() == membership.getClient());
        assertThat(receipt.total()).isEqualByComparingTo("28.00");
        assertThat(receipt.includesEnrollment()).isTrue();
    }

    @Test
    void laterPaymentsDoNotChargeEnrollmentAgain() {
        when(repository.existsByClientIdAndConceptAndVoidedFalse(any(), eq(PaymentConcept.ENROLLMENT))).thenReturn(true);

        PaymentReceipt receipt = service.register(form(TODAY, PaymentMethod.CASH, null), "empleado");

        verify(repository, times(1)).save(any(Payment.class));
        assertThat(receipt.total()).isEqualByComparingTo("25.00");
        assertThat(receipt.includesEnrollment()).isFalse();
    }

    @Test
    void zeroEnrollmentFeeIsNotCharged() {
        when(settings.enrollmentFee()).thenReturn(BigDecimal.ZERO);

        PaymentReceipt receipt = service.register(form(TODAY, PaymentMethod.CASH, null), "empleado");

        verify(repository, times(1)).save(any(Payment.class));
        assertThat(receipt.total()).isEqualByComparingTo("25.00");
    }

    @Test
    void membershipCanOnlyBePaidOnce() {
        when(repository.existsByMembershipIdAndConceptAndVoidedFalse(any(), eq(PaymentConcept.MEMBERSHIP)))
                .thenReturn(true);

        assertThatThrownBy(() -> service.register(form(TODAY, PaymentMethod.CASH, null), "empleado"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("ya tiene su pago registrado");
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsCancelledOrFreeMembership() {
        membership.cancel();
        assertThatThrownBy(() -> service.register(form(TODAY, PaymentMethod.CASH, null), "empleado"))
                .hasMessageContaining("membresía cancelada");

        Membership free = new Membership(membership.getClient(), membership.getPlan(), TODAY, TODAY.plusDays(29),
                BigDecimal.ZERO, null);
        when(memberships.findByIdForUpdate(2L)).thenReturn(Optional.of(free));
        PaymentForm f = form(TODAY, PaymentMethod.CASH, null);
        f.setMembershipId(2L);
        assertThatThrownBy(() -> service.register(f, "empleado")).hasMessageContaining("no tiene costo");
    }

    @Test
    void rejectsFutureOrTooOldPaymentDate() {
        assertThatThrownBy(() -> service.register(form(TODAY.plusDays(1), PaymentMethod.CASH, null), "empleado"))
                .hasMessageContaining("no puede ser futura");
        assertThatThrownBy(() -> service.register(form(TODAY.minusDays(31), PaymentMethod.CASH, null), "empleado"))
                .hasMessageContaining("anterior al 08/02/2026");
    }

    @Test
    void cardAndTransferRequireReference() {
        assertThatThrownBy(() -> service.register(form(TODAY, PaymentMethod.TRANSFER, null), "empleado"))
                .isInstanceOf(InvalidFieldException.class)
                .isNotInstanceOf(DuplicateResourceException.class)
                .hasMessageContaining("transferencia");
        assertThatThrownBy(() -> service.register(form(TODAY, PaymentMethod.CARD, " "), "empleado"))
                .isInstanceOf(InvalidFieldException.class)
                .hasMessageContaining("tarjeta");
    }

    @Test
    void rejectsDuplicateReferenceAfterNormalizing() {
        when(repository.existsByReferenceIgnoreCaseAndConceptAndVoidedFalse("TRX 001", PaymentConcept.MEMBERSHIP))
                .thenReturn(true);

        assertThatThrownBy(() -> service.register(form(TODAY, PaymentMethod.TRANSFER, " trx   001 "), "empleado"))
                .isInstanceOf(DuplicateResourceException.class)
                .extracting("field").isEqualTo("reference");
    }

    @Test
    void voidingMembershipPaymentAlsoVoidsTheEnrollmentChargedWithIt() {
        UserAccount cashier = new UserAccount("empleado", "x", "Empleado", Role.EMPLOYEE);
        Payment payment = new Payment(membership, new BigDecimal("25.00"), TODAY, PaymentMethod.CASH, null, null, cashier);
        Payment enrollment = new Payment(PaymentConcept.ENROLLMENT, membership, new BigDecimal("3.00"), TODAY,
                PaymentMethod.CASH, null, null, cashier);
        when(repository.findById(9L)).thenReturn(Optional.of(payment));
        when(repository.findByMembershipIdAndConceptAndVoidedFalse(any(), eq(PaymentConcept.ENROLLMENT)))
                .thenReturn(List.of(enrollment));

        PaymentService.VoidResult result = service.voidPayment(9L, "  Monto digitado mal  ", "admin");

        assertThat(payment.isVoided()).isTrue();
        assertThat(payment.getVoidReason()).isEqualTo("Monto digitado mal");
        assertThat(enrollment.isVoided()).isTrue();
        assertThat(enrollment.getVoidReason()).contains("junto con el pago de la membresía");
        assertThat(result.enrollmentAlsoVoided()).isTrue();
        assertThat(result.payment().voidedBy()).isEqualTo("admin");
    }

    @Test
    void enrollmentCannotBeVoidedDirectlyNorTwiceNorWithoutReason() {
        Payment enrollment = new Payment(PaymentConcept.ENROLLMENT, membership, new BigDecimal("3.00"), TODAY,
                PaymentMethod.CASH, null, null, null);
        when(repository.findById(8L)).thenReturn(Optional.of(enrollment));
        assertThatThrownBy(() -> service.voidPayment(8L, "Error de cobro", "admin"))
                .hasMessageContaining("junto con el pago de la membresía");

        Payment payment = new Payment(membership, new BigDecimal("25.00"), TODAY, PaymentMethod.CASH, null, null, null);
        when(repository.findById(9L)).thenReturn(Optional.of(payment));
        assertThatThrownBy(() -> service.voidPayment(9L, "   ", "admin")).hasMessageContaining("motivo");
        assertThatThrownBy(() -> service.voidPayment(9L, "abc", "admin")).hasMessageContaining("mínimo 5");
        assertThat(payment.isVoided()).isFalse();

        payment.voidPayment(new UserAccount("admin", "x", "Admin", Role.ADMIN), "Primera anulación");
        assertThatThrownBy(() -> service.voidPayment(9L, "Segunda anulación", "admin"))
                .hasMessageContaining("ya está anulado");
    }

    @Test
    void normalizesReference() {
        assertThat(PaymentService.normalizeReference(" ab-12 /x ")).isEqualTo("AB-12 /X");
        assertThat(PaymentService.normalizeReference("   ")).isNull();
        assertThat(PaymentService.normalizeReference(null)).isNull();
    }

    private static PaymentForm form(LocalDate date, PaymentMethod method, String reference) {
        PaymentForm f = new PaymentForm();
        f.setMembershipId(1L);
        f.setPaymentDate(date);
        f.setMethod(method);
        f.setReference(reference);
        return f;
    }
}
