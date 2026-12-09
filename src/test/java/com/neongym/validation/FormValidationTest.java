package com.neongym.validation;

import static org.assertj.core.api.Assertions.assertThat;

import com.neongym.dto.ClientForm;
import com.neongym.dto.PaymentForm;
import com.neongym.dto.PlanForm;
import com.neongym.dto.UserCreateForm;
import com.neongym.dto.UserUpdateForm;
import com.neongym.dto.VoidPaymentForm;
import com.neongym.entity.DocumentType;
import com.neongym.entity.PaymentMethod;
import com.neongym.entity.Role;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * Reglas de validación del servidor para cada campo de cada formulario, con valores válidos,
 * inválidos y casos límite. Es la última barrera: el navegador puede saltarse sus filtros.
 */
class FormValidationTest {

    private static jakarta.validation.ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        factory.close();
    }

    private static Set<String> invalidFields(Object form) {
        return validator.validate(form).stream()
                .map(ConstraintViolation::getPropertyPath).map(Object::toString).collect(Collectors.toSet());
    }

    // ------------------------------------------------------------------ cliente

    @Nested
    class Client {

        private ClientForm valid() {
            ClientForm f = new ClientForm();
            f.setFirstName("María José");
            f.setLastName("Pérez-Gómez");
            f.setDocumentType(DocumentType.DUI);
            f.setDocumentNumber("12345678-4");
            f.setPhone("7123-4567");
            f.setEmail("maria.perez@example.com");
            f.setAddress("Col. Escalón, calle #3, casa 12-B, San Salvador");
            return f;
        }

        @Test
        void validFormHasNoErrors() {
            assertThat(invalidFields(valid())).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"Ana", "María José", "O'Connor", "Pérez-Gómez", "Ñuñez", "Ma.", "Lü"})
        void acceptsRealisticNames(String name) {
            ClientForm f = valid();
            f.setFirstName(name);
            assertThat(invalidFields(f)).doesNotContain("firstName");
        }

        @ParameterizedTest
        @ValueSource(strings = {"A", "Ana2", "R2-D2", "Ana_", "Ana@", "Ana!", "-Ana", "Ana-", "'Ana", "Ana  María",
                "Ana\tMaría", "<b>Ana</b>", "123", "Ana 3"})
        void rejectsNamesWithDigitsSymbolsOrBadSpacing(String name) {
            ClientForm f = valid();
            f.setFirstName(name);
            f.setLastName(name);
            assertThat(invalidFields(f)).contains("firstName", "lastName");
        }

        @Test
        void rejectsNamesLongerThan80() {
            ClientForm f = valid();
            f.setFirstName("a".repeat(81));
            assertThat(invalidFields(f)).contains("firstName");
        }

        @ParameterizedTest
        @ValueSource(strings = {"7123-4567", "71234567", "2222-0000", "6000-1234"})
        void acceptsSalvadoranPhones(String phone) {
            ClientForm f = valid();
            f.setPhone(phone);
            assertThat(invalidFields(f)).doesNotContain("phone");
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "7123-456A", "7l23-4567", "1123-4567", "8123-4567", "9123-4567", "0123-4567",
                "7123-456", "712345678", "+503 7123-4567", "7123 4567", "7123--4567", "(503)71234567", "7.123.4567"})
        void rejectsPhonesWithLettersSymbolsOrWrongLength(String phone) {
            ClientForm f = valid();
            f.setPhone(phone);
            assertThat(invalidFields(f)).contains("phone");
        }

        @Test
        void phoneEmailAndAddressAreOptional() {
            ClientForm f = valid();
            f.setPhone(null);
            f.setEmail(null);
            f.setAddress(null);
            assertThat(invalidFields(f)).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"12345678-5", "1234567A-4", "ABCDEFGH-I", "1234-5678", "12345678", "A1234567"})
        void rejectsInvalidDui(String dui) {
            ClientForm f = valid();
            f.setDocumentNumber(dui);
            assertThat(invalidFields(f)).containsExactly("documentNumber");
        }

        @Test
        void foreignDocumentRulesDependOnSelectedType() {
            ClientForm f = valid();
            f.setDocumentType(DocumentType.PASSPORT);
            f.setDocumentNumber("A1234567");
            assertThat(invalidFields(f)).isEmpty();

            f.setDocumentNumber("PAS-1234");          // símbolo
            assertThat(invalidFields(f)).contains("documentNumber");
            f.setDocumentNumber("12345678-4");        // formato de DUI con tipo pasaporte
            assertThat(invalidFields(f)).contains("documentNumber");
            f.setDocumentType(null);
            assertThat(invalidFields(f)).contains("documentType");
        }

        @ParameterizedTest
        @ValueSource(strings = {"correo", "ana@", "@example.com", "ana@example", "ana@example.c", "ana @example.com",
                "ana@exa mple.com", "ana@@example.com", "ana@example..com", "ana@.com"})
        void rejectsMalformedEmails(String email) {
            ClientForm f = valid();
            f.setEmail(email);
            assertThat(invalidFields(f)).contains("email");
        }

        @ParameterizedTest
        @ValueSource(strings = {"<script>alert(1)</script>", "Calle > 3", "Casa\u0000 1", "Calle\t5"})
        void rejectsAddressWithAngleBracketsOrControlChars(String address) {
            ClientForm f = valid();
            f.setAddress(address);
            assertThat(invalidFields(f)).contains("address");
        }

        @Test
        void addressAllowsLineBreaksAndCommonPunctuation() {
            ClientForm f = valid();
            f.setAddress("Res. Los Álamos, pje. 4 #12\nSanta Tecla, La Libertad (frente al parque)");
            assertThat(invalidFields(f)).isEmpty();
        }
    }

    // ------------------------------------------------------------------ usuarios

    @Nested
    class Users {

        @ParameterizedTest
        @ValueSource(strings = {"Admin1", "Ana 2", "Ana_", "<b>", "A"})
        void fullNameOnlyAllowsLetters(String name) {
            UserUpdateForm f = new UserUpdateForm(name, Role.EMPLOYEE);
            assertThat(invalidFields(f)).contains("fullName");

            UserCreateForm c = new UserCreateForm();
            c.setUsername("usuario.ok");
            c.setFullName(name);
            c.setRole(Role.EMPLOYEE);
            c.setPassword("Clave1234");
            c.setConfirmPassword("Clave1234");
            assertThat(invalidFields(c)).containsExactly("fullName");
        }

        @ParameterizedTest
        @ValueSource(strings = {"ab", "con espacio", "ñandu", "user@mail", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "usuario#1"})
        void usernameRules(String username) {
            UserCreateForm c = new UserCreateForm();
            c.setUsername(username);
            c.setFullName("Ana Pérez");
            c.setRole(Role.EMPLOYEE);
            c.setPassword("Clave1234");
            c.setConfirmPassword("Clave1234");
            assertThat(invalidFields(c)).containsExactly("username");
        }

        @ParameterizedTest
        @ValueSource(strings = {"corta1", "solamenteletras", "12345678", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa1"})
        void passwordRules(String password) {
            UserCreateForm c = new UserCreateForm();
            c.setUsername("usuario.ok");
            c.setFullName("Ana Pérez");
            c.setRole(Role.EMPLOYEE);
            c.setPassword(password);
            c.setConfirmPassword(password);
            assertThat(invalidFields(c)).containsExactly("password");
        }
    }

    // ------------------------------------------------------------------ planes

    @Nested
    class Plans {

        private PlanForm valid() {
            PlanForm f = new PlanForm();
            f.setName("Plan 3x semana (estudiantes)");
            f.setDescription("Lunes, miércoles y viernes; incluye 2 clases grupales.");
            f.setDurationDays(30);
            f.setPrice(new BigDecimal("19.99"));
            return f;
        }

        @Test
        void validPlan() {
            assertThat(invalidFields(valid())).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"M", "<Mensual>", "Mensual@", "Mensual#1", "-Mensual", "Mensual;"})
        void rejectsInvalidPlanNames(String name) {
            PlanForm f = valid();
            f.setName(name);
            assertThat(invalidFields(f)).containsExactly("name");
        }

        @Test
        void numericLimits() {
            PlanForm f = valid();
            f.setDurationDays(0);
            f.setPrice(new BigDecimal("-0.01"));
            assertThat(invalidFields(f)).containsExactlyInAnyOrder("durationDays", "price");

            f.setDurationDays(3651);
            f.setPrice(new BigDecimal("100000.00"));
            assertThat(invalidFields(f)).containsExactlyInAnyOrder("durationDays", "price");

            f.setDurationDays(3650);
            f.setPrice(new BigDecimal("0.00"));      // plan gratuito permitido
            assertThat(invalidFields(f)).isEmpty();

            f.setPrice(new BigDecimal("10.001"));
            assertThat(invalidFields(f)).containsExactly("price");
        }

        @Test
        void descriptionRejectsAngleBrackets() {
            PlanForm f = valid();
            f.setDescription("<img src=x onerror=alert(1)>");
            assertThat(invalidFields(f)).containsExactly("description");
        }
    }

    // ------------------------------------------------------------------ pagos

    @Nested
    class Payments {

        private PaymentForm valid() {
            PaymentForm f = new PaymentForm();
            f.setMembershipId(1L);
            f.setAmount(new BigDecimal("25.00"));
            f.setPaymentDate(LocalDate.of(2026, 3, 10));
            f.setMethod(PaymentMethod.TRANSFER);
            f.setReference("TRX-2026/03.001");
            f.setNotes("Pago en ventanilla");
            return f;
        }

        @Test
        void validPayment() {
            assertThat(invalidFields(valid())).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"-TRX1", "TRX1-", "TRX#1", "TRX_1", "TRX 1 <", "Ñ123", "trx\t1"})
        void rejectsInvalidReferences(String reference) {
            PaymentForm f = valid();
            f.setReference(reference);
            assertThat(invalidFields(f)).containsExactly("reference");
        }

        @Test
        void amountLimits() {
            PaymentForm f = valid();
            f.setAmount(new BigDecimal("0.00"));
            assertThat(invalidFields(f)).containsExactly("amount");
            f.setAmount(new BigDecimal("0.01"));
            assertThat(invalidFields(f)).isEmpty();
            f.setAmount(new BigDecimal("1.005"));
            assertThat(invalidFields(f)).containsExactly("amount");
            f.setAmount(new BigDecimal("100000"));
            assertThat(invalidFields(f)).containsExactly("amount");
        }

        @Test
        void notesAndVoidReasonRejectMarkupAndControlChars() {
            PaymentForm f = valid();
            f.setNotes("<script>");
            assertThat(invalidFields(f)).containsExactly("notes");

            VoidPaymentForm v = new VoidPaymentForm();
            v.setReason("Error\u0007 de digitación");
            assertThat(invalidFields(v)).containsExactly("reason");
            v.setReason("abc");
            assertThat(invalidFields(v)).containsExactly("reason");
            v.setReason("Monto digitado incorrectamente");
            assertThat(invalidFields(v)).isEmpty();
        }
    }
}
