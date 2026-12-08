package com.neongym.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.neongym.entity.Client;
import com.neongym.entity.Membership;
import com.neongym.entity.MembershipPlan;
import com.neongym.repository.MembershipRepository;
import com.neongym.support.IntegrationTest;
import com.neongym.support.TestFixtures;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Asignación, consulta y cancelación de membresías contra PostgreSQL. */
@IntegrationTest
@Transactional
@WithMockUser(username = "admin", roles = "ADMIN")
class MembershipControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private MembershipRepository memberships;

    @Autowired
    private TestFixtures data;

    private LocalDate today;
    private Client client;
    private MembershipPlan monthly;

    @BeforeEach
    void setUp() {
        today = data.today();
        client = data.client("Lucía", "Ficticia");
        monthly = data.plan("Mensual", 30, "25.00");
    }

    @Test
    @WithMockUser(username = "admin", roles = "EMPLOYEE")
    void employeeAssignsMembershipAndSeesItInClientHistory() throws Exception {
        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString())
                        .param("planId", monthly.getId().toString())
                        .param("startDate", today.toString()))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("successMessage", containsString("Mensual")));

        Membership saved = memberships.findByClientIdOrderByStartDateDesc(client.getId()).getFirst();
        assertThat(saved.getEndDate()).isEqualTo(today.plusDays(29));
        assertThat(saved.getAppliedPrice()).isEqualByComparingTo("25.00");
        assertThat(saved.getCreatedBy().getUsername()).isEqualTo("admin");

        mvc.perform(get("/clients/{id}", client.getId()))
                .andExpect(content().string(containsString("Historial de membresías")))
                .andExpect(content().string(containsString("Mensual")))
                .andExpect(content().string(containsString("Activa")));
    }

    @Test
    void formSuggestsDayAfterCurrentMembership() throws Exception {
        data.membership(client, monthly, today.minusDays(10), today.plusDays(19));

        mvc.perform(get("/memberships/new").param("clientId", client.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("memberships/form"))
                .andExpect(content().string(containsString("value=\"" + today.plusDays(20) + "\"")));
    }

    @Test
    void rejectsOverlappingMembership() throws Exception {
        data.membership(client, monthly, today, today.plusDays(29));

        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString())
                        .param("planId", monthly.getId().toString())
                        .param("startDate", today.plusDays(29).toString()))
                .andExpect(status().isOk())
                .andExpect(view().name("memberships/form"))
                .andExpect(content().string(containsString("se traslapa")));

        assertThat(memberships.findByClientIdOrderByStartDateDesc(client.getId())).hasSize(1);
    }

    @Test
    void allowsConsecutiveRenewal() throws Exception {
        data.membership(client, monthly, today, today.plusDays(29));

        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString())
                        .param("planId", monthly.getId().toString())
                        .param("startDate", today.plusDays(30).toString()))
                .andExpect(redirectedUrl("/clients/" + client.getId()));

        assertThat(memberships.findByClientIdOrderByStartDateDesc(client.getId())).hasSize(2);
    }

    @Test
    void rejectsMissingDataAndInvalidDates() throws Exception {
        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString()))
                .andExpect(view().name("memberships/form"))
                .andExpect(model().attributeHasFieldErrors("form", "planId", "startDate"));

        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString())
                        .param("planId", monthly.getId().toString())
                        .param("startDate", "2026-02-30"))
                .andExpect(model().attributeHasFieldErrorCode("form", "startDate", "typeMismatch"));

        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString())
                        .param("planId", monthly.getId().toString())
                        .param("startDate", today.minusDays(31).toString()))
                .andExpect(content().string(containsString("no puede ser anterior")));

        assertThat(memberships.count()).isZero();
    }

    @Test
    void inactiveClientsAndPlansCannotBeAssigned() throws Exception {
        Client inactive = data.inactiveClient("Mario", "Inactivo");
        mvc.perform(get("/memberships/new").param("clientId", inactive.getId().toString()))
                .andExpect(redirectedUrl("/clients/" + inactive.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("cliente inactivo")));

        MembershipPlan old = data.plan("Antiguo", 30, "10.00");
        old.setActive(false);
        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString())
                        .param("planId", old.getId().toString())
                        .param("startDate", today.toString()))
                .andExpect(content().string(containsString("está inactivo")));

        // El selector de clientes solo ofrece clientes activos, y el formulario solo planes activos
        mvc.perform(get("/memberships/new"))
                .andExpect(content().string(containsString("Ficticia, Lucía")))
                .andExpect(content().string(not(containsString("Inactivo, Mario"))));
        mvc.perform(get("/memberships/new").param("clientId", client.getId().toString()))
                .andExpect(content().string(not(containsString("Antiguo"))));
    }

    @Test
    void changingPlanPriceDoesNotAlterExistingMembership() throws Exception {
        Membership m = data.membership(client, monthly, today, today.plusDays(29));
        monthly.setPrice(new BigDecimal("40.00"));
        memberships.flush();

        assertThat(memberships.findById(m.getId()).orElseThrow().getAppliedPrice()).isEqualByComparingTo("25.00");
    }

    @Test
    void filtersListByComputedStatus() throws Exception {
        data.membership(data.client("Ana", "Vencida"), monthly, today.minusDays(40), today.minusDays(11));
        data.membership(data.client("Beto", "Pronta"), monthly, today.minusDays(26), today.plusDays(3));
        data.membership(data.client("Carla", "Vigente"), monthly, today.minusDays(5), today.plusDays(24));
        data.membership(data.client("Dani", "Futura"), monthly, today.plusDays(10), today.plusDays(39));
        Membership cancelled = data.membership(data.client("Eva", "Anulada"), monthly, today, today.plusDays(29));
        cancelled.cancel();
        // Casos límite: el filtro SQL debe coincidir exactamente con MembershipStatusCalculator
        data.membership(data.client("Fer", "Ayer"), monthly, today.minusDays(29), today.minusDays(1));
        data.membership(data.client("Gabi", "Hoy"), monthly, today.minusDays(29), today);
        data.membership(data.client("Hugo", "Cinco"), monthly, today.minusDays(24), today.plusDays(5));
        data.membership(data.client("Iris", "Seis"), monthly, today.minusDays(23), today.plusDays(6));
        data.membership(data.client("Juan", "Empieza"), monthly, today, today.plusDays(29));
        data.membership(data.client("Kim", "Manana"), monthly, today.plusDays(1), today.plusDays(30));

        assertOnlyListed("expired", "Vencida", "Ayer");
        assertOnlyListed("expiring_soon", "Pronta", "Hoy", "Cinco");
        assertOnlyListed("active", "Vigente", "Seis", "Empieza");
        assertOnlyListed("scheduled", "Futura", "Manana");
        assertOnlyListed("cancelled", "Anulada");

        mvc.perform(get("/memberships").param("q", "carla vigente"))
                .andExpect(content().string(containsString("Carla Vigente")))
                .andExpect(content().string(not(containsString("Ana Vencida"))));
        mvc.perform(get("/memberships").param("q", "nadie-asi"))
                .andExpect(content().string(containsString("No se encontraron membresías")));
    }

    @Test
    @WithMockUser(username = "empleado", roles = "EMPLOYEE")
    void employeeCannotCancel() throws Exception {
        Membership m = data.membership(client, monthly, today, today.plusDays(29));

        mvc.perform(post("/memberships/{id}/cancel", m.getId()).with(csrf())).andExpect(status().isForbidden());
        assertThat(memberships.findById(m.getId()).orElseThrow().isCancelled()).isFalse();
    }

    @Test
    void adminCancelsAndCanThenReassignSamePeriod() throws Exception {
        Membership m = data.membership(client, monthly, today, today.plusDays(29));

        mvc.perform(post("/memberships/{id}/cancel", m.getId()).with(csrf()))
                .andExpect(redirectedUrl("/clients/" + client.getId()));
        assertThat(memberships.findById(m.getId()).orElseThrow().isCancelled()).isTrue();

        mvc.perform(post("/memberships").with(csrf())
                        .param("clientId", client.getId().toString())
                        .param("planId", monthly.getId().toString())
                        .param("startDate", today.toString()))
                .andExpect(redirectedUrl("/clients/" + client.getId()));
    }

    @Test
    void cannotCancelExpiredMembership() throws Exception {
        Membership m = data.membership(client, monthly, today.minusDays(40), today.minusDays(11));

        mvc.perform(post("/memberships/{id}/cancel", m.getId()).with(csrf())
                        .header("Referer", "http://localhost/clients/" + client.getId()))
                .andExpect(redirectedUrl("/clients/" + client.getId()))
                .andExpect(flash().attribute("errorMessage", containsString("vencida")));
        assertThat(memberships.findById(m.getId()).orElseThrow().isCancelled()).isFalse();
    }

    @Test
    void notFoundCases() throws Exception {
        mvc.perform(get("/memberships/new").param("clientId", "999999")).andExpect(status().isNotFound());
        mvc.perform(post("/memberships/{id}/cancel", 999_999).with(csrf())).andExpect(status().isNotFound());
    }

    private void assertOnlyListed(String status, String... expectedLastNames) throws Exception {
        List<String> expected = List.of(expectedLastNames);
        List<String> all = List.of("Vencida", "Pronta", "Vigente", "Futura", "Anulada",
                "Ayer", "Hoy", "Cinco", "Seis", "Empieza", "Manana");
        var result = mvc.perform(get("/memberships").param("status", status)).andExpect(status().isOk());
        // Se busca " Apellido<" (fin del nombre del cliente en el enlace) para no confundirlo con
        // las etiquetas del menú de estados, que también contienen palabras como "Vencida".
        for (String lastName : all) {
            String clientNameInTable = " " + lastName + "<";
            if (expected.contains(lastName)) {
                result.andExpect(content().string(containsString(clientNameInTable)));
            } else {
                result.andExpect(content().string(not(containsString(clientNameInTable))));
            }
        }
    }
}
