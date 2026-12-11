package com.neongym.support;

import com.neongym.entity.Client;
import com.neongym.entity.DocumentType;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.entity.Payment;
import com.neongym.entity.PaymentConcept;
import com.neongym.entity.PaymentMethod;
import com.neongym.entity.UserAccount;
import com.neongym.repository.ClientRepository;
import com.neongym.repository.MembershipPlanRepository;
import com.neongym.repository.MembershipRepository;
import com.neongym.repository.PaymentRepository;
import com.neongym.repository.UserAccountRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;
import org.springframework.boot.test.context.TestComponent;

/**
 * Crea datos FICTICIOS para las pruebas de integración (documentos tipo "TST-00001", correos @example.com).
 * Se usa dentro de pruebas @Transactional, por lo que todo se revierte al terminar.
 */
@TestComponent
public class TestFixtures {

    private static final AtomicInteger SEQ = new AtomicInteger();

    private final ClientRepository clients;
    private final MembershipPlanRepository plans;
    private final MembershipRepository memberships;
    private final PaymentRepository payments;
    private final UserAccountRepository users;
    private final Clock clock;

    public TestFixtures(ClientRepository clients, MembershipPlanRepository plans, MembershipRepository memberships,
                        PaymentRepository payments, UserAccountRepository users, Clock clock) {
        this.clients = clients;
        this.plans = plans;
        this.memberships = memberships;
        this.payments = payments;
        this.users = users;
        this.clock = clock;
    }

    /** "Hoy" según el reloj de la aplicación (zona America/El_Salvador). */
    public LocalDate today() {
        return LocalDate.now(clock);
    }

    public Client client(String firstName, String lastName) {
        int n = SEQ.incrementAndGet();
        return clients.save(new Client(firstName, lastName, DocumentType.PASSPORT, String.format("TST%05d", n), today()));
    }

    public Client inactiveClient(String firstName, String lastName) {
        Client c = client(firstName, lastName);
        c.setActive(false);
        return c;
    }

    /** Si el nombre ya existe (p. ej. el plan "Mensual" que crea V9), se le agrega un sufijo numérico. */
    public MembershipPlan plan(String name, int days, String price) {
        String unique = plans.existsByNameIgnoreCase(name) ? name + " " + SEQ.incrementAndGet() : name;
        return plans.save(new MembershipPlan(unique, null, days, new BigDecimal(price)));
    }

    /** Membresía insertada directamente (sin las validaciones del servicio), para preparar escenarios. */
    public Membership membership(Client client, MembershipPlan plan, LocalDate start, LocalDate end) {
        return memberships.save(new Membership(client, plan, start, end, plan.getPrice(), admin()));
    }

    /** Pago insertado directamente (sin validaciones del servicio). */
    public Payment payment(Membership membership, String amount, LocalDate date, PaymentMethod method,
                           String reference) {
        return payments.save(new Payment(membership, new BigDecimal(amount), date, method, reference, null, admin()));
    }

    /** Matrícula del cliente cobrada con el pago de la membresía indicada. */
    public Payment enrollment(Membership membership, String amount, LocalDate date) {
        return payments.save(new Payment(PaymentConcept.ENROLLMENT, membership, new BigDecimal(amount), date,
                PaymentMethod.CASH, null, null, admin()));
    }

    /** Pago ya anulado por el administrador (se guarda anulado: no ocupa el lugar del pago válido). */
    public Payment voidedPayment(Membership membership, String amount, LocalDate date, PaymentMethod method,
                                 String reference) {
        Payment p = new Payment(membership, new BigDecimal(amount), date, method, reference, null, admin());
        p.voidPayment(admin(), "Registrado por error (prueba)");
        return payments.save(p);
    }

    public UserAccount admin() {
        return users.findByUsername("admin").orElseThrow();
    }
}
