package com.neongym.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.neongym.entity.MembershipPlan;
import com.neongym.repository.MembershipPlanRepository;
import com.neongym.support.IntegrationTest;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Creación, actualización y control de acceso de planes. */
@IntegrationTest
@Transactional
class PlanControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MembershipPlanRepository plans;

    /**
     * La migración V9 crea el plan "Mensual" de $25. Estas pruebas parten de una tabla vacía: se borra
     * dentro de la transacción de la prueba, que se revierte al terminar (no afecta a otras pruebas).
     */
    @BeforeEach
    void startWithoutPlans() {
        plans.deleteAllInBatch();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminCreatesPlan() throws Exception {
        mvc.perform(post("/plans").with(csrf())
                        .param("name", "Trimestral")
                        .param("description", "Acceso ilimitado por tres meses")
                        .param("durationDays", "90")
                        .param("price", "65.5"))
                .andExpect(redirectedUrl("/plans"));

        MembershipPlan saved = plans.findAll().getFirst();
        assertThat(saved.getName()).isEqualTo("Trimestral");
        assertThat(saved.getDurationDays()).isEqualTo(90);
        assertThat(saved.getPrice()).isEqualByComparingTo("65.50");

        mvc.perform(get("/plans"))
                .andExpect(content().string(containsString("Trimestral")))
                .andExpect(content().string(containsString("90 días")))
                .andExpect(content().string(containsString("$65.50")));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void rejectsInvalidDurationPriceAndName() throws Exception {
        mvc.perform(post("/plans").with(csrf())
                        .param("name", " ")
                        .param("durationDays", "0")
                        .param("price", "-1"))
                .andExpect(status().isOk())
                .andExpect(view().name("plans/form"))
                .andExpect(model().attributeHasFieldErrors("form", "name", "durationDays", "price"));

        mvc.perform(post("/plans").with(csrf())
                        .param("name", "Raro")
                        .param("durationDays", "3651")
                        .param("price", "10.999"))
                .andExpect(model().attributeHasFieldErrors("form", "durationDays", "price"));

        assertThat(plans.count()).isZero();
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void nonNumericValuesShowFriendlyMessages() throws Exception {
        mvc.perform(post("/plans").with(csrf())
                        .param("name", "Mensual")
                        .param("durationDays", "treinta")
                        .param("price", "abc"))
                .andExpect(view().name("plans/form"))
                .andExpect(model().attributeHasFieldErrorCode("form", "price", "typeMismatch"))
                .andExpect(content().string(containsString("Ingrese un monto válido")))
                .andExpect(content().string(containsString("Ingrese un número entero válido")))
                .andExpect(content().string(not(containsString("Failed to convert"))));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void rejectsDuplicateNameIgnoringCase() throws Exception {
        plans.save(new MembershipPlan("Mensual", null, 30, new BigDecimal("25.00")));

        mvc.perform(post("/plans").with(csrf())
                        .param("name", "MENSUAL")
                        .param("durationDays", "30")
                        .param("price", "20"))
                .andExpect(model().attributeHasFieldErrorCode("form", "name", "duplicate"));
        assertThat(plans.count()).isEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void adminUpdatesAndTogglesPlan() throws Exception {
        Long id = plans.save(new MembershipPlan("Mensual", null, 30, new BigDecimal("25.00"))).getId();

        mvc.perform(get("/plans/{id}/edit", id)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Editar plan")));
        mvc.perform(post("/plans/{id}", id).with(csrf())
                        .param("name", "Mensual Plus")
                        .param("durationDays", "30")
                        .param("price", "30.00"))
                .andExpect(redirectedUrl("/plans"));

        MembershipPlan updated = plans.findById(id).orElseThrow();
        assertThat(updated.getName()).isEqualTo("Mensual Plus");
        assertThat(updated.getPrice()).isEqualByComparingTo("30.00");

        mvc.perform(post("/plans/{id}/deactivate", id).with(csrf())).andExpect(redirectedUrl("/plans"));
        assertThat(plans.findById(id).orElseThrow().isActive()).isFalse();
        mvc.perform(get("/plans").param("status", "active"))
                .andExpect(content().string(containsString("No hay planes con el estado seleccionado")));

        mvc.perform(post("/plans/{id}/activate", id).with(csrf())).andExpect(redirectedUrl("/plans"));
        assertThat(plans.findById(id).orElseThrow().isActive()).isTrue();
    }

    @Test
    @WithMockUser(roles = "EMPLOYEE")
    void employeeCanOnlyViewPlans() throws Exception {
        Long id = plans.save(new MembershipPlan("Mensual", null, 30, new BigDecimal("25.00"))).getId();

        mvc.perform(get("/plans"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Mensual")))
                .andExpect(content().string(not(containsString("Nuevo plan"))))
                .andExpect(content().string(not(containsString("/plans/" + id + "/edit"))));

        mvc.perform(get("/plans/new")).andExpect(status().isForbidden());
        mvc.perform(get("/plans/{id}/edit", id)).andExpect(status().isForbidden());
        mvc.perform(post("/plans").with(csrf()).param("name", "X").param("durationDays", "1").param("price", "1"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/plans/{id}/deactivate", id).with(csrf())).andExpect(status().isForbidden());

        assertThat(plans.findById(id).orElseThrow().isActive()).isTrue();
        assertThat(plans.count()).isEqualTo(1);
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void emptyListAndMissingPlan() throws Exception {
        mvc.perform(get("/plans")).andExpect(content().string(containsString("Aún no hay planes registrados")));
        mvc.perform(get("/plans/{id}/edit", 999_999)).andExpect(status().isNotFound());
    }
}
