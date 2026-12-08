package com.neongym.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.neongym.entity.Client;
import com.neongym.repository.ClientRepository;
import com.neongym.support.IntegrationTest;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Registro y consulta de clientes de extremo a extremo (datos ficticios). */
@IntegrationTest
@Transactional
@WithMockUser(username = "empleado", roles = "EMPLOYEE")
class ClientControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ClientRepository clients;

    @BeforeEach
    void cleanClients() {
        // La prueba de restricciones de BD puede dejar clientes; cada prueba parte de una tabla conocida
        clients.deleteAllInBatch();
    }

    @Test
    void employeeRegistersClientAndSeesDetail() throws Exception {
        mvc.perform(validClient(post("/clients")))
                .andExpect(redirectedUrlPattern("/clients/*"));

        Client saved = clients.findAll().getFirst();
        assertThat(saved.getDocumentNumber()).isEqualTo("12345678-4");
        assertThat(saved.getEmail()).isEqualTo("lucia.fict@example.com");
        assertThat(saved.getRegistrationDate()).isNotNull();
        assertThat(saved.isActive()).isTrue();

        mvc.perform(get("/clients/{id}", saved.getId()))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Lucía Ficticia")))
                .andExpect(content().string(containsString("12345678-4")));
    }

    @Test
    void rejectsMissingAndMalformedFields() throws Exception {
        mvc.perform(post("/clients").with(csrf())
                        .param("firstName", "  ")
                        .param("lastName", "R2-D2")
                        .param("documentNumber", "12345678-5")
                        .param("phone", "abc")
                        .param("email", "no-es-correo"))
                .andExpect(status().isOk())
                .andExpect(view().name("clients/form"))
                .andExpect(model().attributeHasFieldErrors("form",
                        "firstName", "lastName", "documentNumber", "phone", "email"));

        assertThat(clients.count()).isZero();
    }

    @Test
    void optionalFieldsMayBeBlank() throws Exception {
        mvc.perform(post("/clients").with(csrf())
                        .param("firstName", "Mario")
                        .param("lastName", "Demo")
                        .param("documentNumber", "A1234567")
                        .param("phone", "")
                        .param("email", "   ")
                        .param("address", ""))
                .andExpect(redirectedUrlPattern("/clients/*"));

        Client saved = clients.findAll().getFirst();
        assertThat(saved.getEmail()).isNull();
        assertThat(saved.getPhone()).isNull();
        assertThat(saved.getAddress()).isNull();
    }

    @Test
    void rejectsDuplicateDocumentAndEmail() throws Exception {
        clients.save(client("Otra", "Persona", "12345678-4", "LUCIA.FICT@example.com"));

        mvc.perform(validClient(post("/clients")))
                .andExpect(view().name("clients/form"))
                .andExpect(model().attributeHasFieldErrorCode("form", "documentNumber", "duplicate"));

        mvc.perform(validClient(post("/clients"), "87654321-0"))
                .andExpect(view().name("clients/form"))
                .andExpect(model().attributeHasFieldErrorCode("form", "email", "duplicate"));

        assertThat(clients.count()).isEqualTo(1);
    }

    @Test
    void searchesByFirstNameLastNameFullNameAndDocument() throws Exception {
        clients.save(client("Lucía", "Ficticia", "12345678-4", null));
        clients.save(client("Mario", "Demo", "87654321-0", null));

        mvc.perform(get("/clients").param("q", "lucía"))
                .andExpect(content().string(containsString("Ficticia, Lucía")))
                .andExpect(content().string(not(containsString("Demo, Mario"))));
        mvc.perform(get("/clients").param("q", "DEMO"))
                .andExpect(content().string(containsString("Demo, Mario")));
        mvc.perform(get("/clients").param("q", "mario demo"))
                .andExpect(content().string(containsString("Demo, Mario")));
        mvc.perform(get("/clients").param("q", "87654321"))
                .andExpect(content().string(containsString("Demo, Mario")))
                .andExpect(content().string(not(containsString("Ficticia, Lucía"))));
    }

    @Test
    void searchWithoutResultsShowsFriendlyMessage() throws Exception {
        clients.save(client("Lucía", "Ficticia", "12345678-4", null));

        mvc.perform(get("/clients").param("q", "zzz-inexistente"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No se encontraron clientes")));
        // Los comodines de SQL se buscan como texto literal
        mvc.perform(get("/clients").param("q", "%"))
                .andExpect(content().string(containsString("No se encontraron clientes")));
    }

    @Test
    void filtersByStatusAndTogglesActive() throws Exception {
        Client lucia = clients.save(client("Lucía", "Ficticia", "12345678-4", null));
        clients.save(client("Mario", "Demo", "87654321-0", null));

        mvc.perform(post("/clients/{id}/deactivate", lucia.getId()).with(csrf()))
                .andExpect(redirectedUrlPattern("/clients/*"));
        assertThat(clients.findById(lucia.getId()).orElseThrow().isActive()).isFalse();

        mvc.perform(get("/clients").param("status", "inactive"))
                .andExpect(content().string(containsString("Ficticia, Lucía")))
                .andExpect(content().string(not(containsString("Demo, Mario"))));
        mvc.perform(get("/clients").param("status", "active"))
                .andExpect(content().string(not(containsString("Ficticia, Lucía"))));

        mvc.perform(post("/clients/{id}/activate", lucia.getId()).with(csrf()));
        assertThat(clients.findById(lucia.getId()).orElseThrow().isActive()).isTrue();
    }

    @Test
    void paginatesTenClientsPerPage() throws Exception {
        for (int i = 0; i < 12; i++) {
            clients.save(client("Socio", String.format("Apellido%02d", i), "DOC-" + (10000 + i), null));
        }

        mvc.perform(get("/clients"))
                .andExpect(content().string(containsString("Mostrando 1–10")))
                .andExpect(content().string(containsString("de 12")))
                .andExpect(content().string(not(containsString("Apellido10"))));
        mvc.perform(get("/clients").param("page", "1"))
                .andExpect(content().string(containsString("Mostrando 11–12")))
                .andExpect(content().string(containsString("Apellido11")));
        // Página fuera de rango o negativa: no falla
        mvc.perform(get("/clients").param("page", "-3")).andExpect(status().isOk());
        mvc.perform(get("/clients").param("page", "99")).andExpect(status().isOk());
    }

    @Test
    void editsClientKeepingRegistrationDate() throws Exception {
        Client saved = clients.save(client("Lucía", "Ficticia", "12345678-4", null));
        LocalDate registered = saved.getRegistrationDate();

        mvc.perform(get("/clients/{id}/edit", saved.getId())).andExpect(status().isOk())
                .andExpect(content().string(containsString("Editar cliente")));

        mvc.perform(post("/clients/{id}", saved.getId()).with(csrf())
                        .param("firstName", "Lucía")
                        .param("lastName", "Ficticia Gómez")
                        .param("documentNumber", "12345678-4")
                        .param("phone", "+503 7123-4567"))
                .andExpect(redirectedUrlPattern("/clients/*"));

        Client updated = clients.findById(saved.getId()).orElseThrow();
        assertThat(updated.getLastName()).isEqualTo("Ficticia Gómez");
        assertThat(updated.getPhone()).isEqualTo("+503 7123-4567");
        assertThat(updated.getRegistrationDate()).isEqualTo(registered);
    }

    @Test
    void nonExistentClientShowsNotFound() throws Exception {
        mvc.perform(get("/clients/{id}", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("El cliente solicitado no existe")));
    }

    private static MockHttpServletRequestBuilder validClient(MockHttpServletRequestBuilder request) {
        return validClient(request, "12345678-4");
    }

    private static MockHttpServletRequestBuilder validClient(MockHttpServletRequestBuilder request, String document) {
        return request.with(csrf())
                .param("firstName", "Lucía")
                .param("lastName", "Ficticia")
                .param("documentNumber", document)
                .param("phone", "7123-4567")
                .param("email", "Lucia.Fict@example.com")
                .param("address", "Colonia Ejemplo, San Salvador");
    }

    private static Client client(String first, String last, String doc, String email) {
        Client c = new Client(first, last, doc, LocalDate.of(2026, 1, 10));
        c.setEmail(email);
        return c;
    }
}
