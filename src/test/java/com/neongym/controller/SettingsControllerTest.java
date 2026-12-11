package com.neongym.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.neongym.entity.Membership;
import com.neongym.service.PaymentService;
import com.neongym.service.SettingsService;
import com.neongym.support.IntegrationTest;
import com.neongym.support.TestFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Pantalla de Configuración: monto de la matrícula (solo ADMIN, sin reiniciar la aplicación). */
@IntegrationTest
@Transactional
@WithMockUser(username = "admin", roles = "ADMIN")
class SettingsControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private SettingsService settings;

    @Autowired
    private PaymentService payments;

    @Autowired
    private TestFixtures data;

    @Test
    void initialEnrollmentFeeIsThreeDollarsAndPlanPricesAreListed() throws Exception {
        assertThat(settings.enrollmentFee()).isEqualByComparingTo("3.00");

        mvc.perform(get("/settings"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("value=\"3.00\"")))
                .andExpect(content().string(containsString("Mensual (30 días)")))   // plan de $25 creado por V9
                .andExpect(content().string(containsString("$25.00")));
    }

    @Test
    void changedFeeAppliesToNextFirstPaymentWithoutRestart() throws Exception {
        mvc.perform(post("/settings").with(csrf()).param("enrollmentFee", "5.50"))
                .andExpect(redirectedUrl("/settings"));
        assertThat(settings.enrollmentFee()).isEqualByComparingTo("5.50");
        assertThat(settings.view().updatedBy()).isEqualTo("admin");

        Membership m = data.membership(data.client("Nuevo", "Cliente"), data.plan("Plan Prueba", 30, "25.00"),
                data.today(), data.today().plusDays(29));
        assertThat(payments.chargeFor(m.getId()).total()).isEqualByComparingTo("30.50");

        mvc.perform(post("/settings").with(csrf()).param("enrollmentFee", "0"))
                .andExpect(redirectedUrl("/settings"));
        assertThat(payments.chargeFor(m.getId()).includesEnrollment()).isFalse();
    }

    @Test
    void rejectsInvalidFees() throws Exception {
        for (String fee : new String[] {"-1", "3.001", "10000", "abc", ""}) {
            mvc.perform(post("/settings").with(csrf()).param("enrollmentFee", fee))
                    .andExpect(view().name("settings/index"))
                    .andExpect(model().attributeHasFieldErrors("form", "enrollmentFee"));
        }
        assertThat(settings.enrollmentFee()).isEqualByComparingTo("3.00");
    }

    @Test
    @WithMockUser(username = "empleado", roles = "EMPLOYEE")
    void employeeCannotAccessSettings() throws Exception {
        mvc.perform(get("/settings")).andExpect(status().isForbidden());
        mvc.perform(post("/settings").with(csrf()).param("enrollmentFee", "1.00")).andExpect(status().isForbidden());
        mvc.perform(get("/")).andExpect(content().string(org.hamcrest.Matchers.not(containsString("/settings"))));
        assertThat(settings.enrollmentFee()).isEqualByComparingTo("3.00");
    }
}
