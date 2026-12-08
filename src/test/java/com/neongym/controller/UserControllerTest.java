package com.neongym.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import com.neongym.entity.Role;
import com.neongym.entity.UserAccount;
import com.neongym.repository.UserAccountRepository;
import com.neongym.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Gestión de usuarios de extremo a extremo (controlador + servicio + PostgreSQL). */
@IntegrationTest
@Transactional
@WithMockUser(username = "admin", roles = "ADMIN")
class UserControllerTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    void createsUserWithHashedPassword() throws Exception {
        mvc.perform(post("/users").with(csrf())
                        .param("username", "Carlos.Ruiz")
                        .param("fullName", "Carlos Ruiz")
                        .param("role", "EMPLOYEE")
                        .param("password", "Gimnasio2026")
                        .param("confirmPassword", "Gimnasio2026"))
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attribute("successMessage", containsString("carlos.ruiz")));

        UserAccount saved = users.findByUsername("carlos.ruiz").orElseThrow();
        assertThat(saved.getRole()).isEqualTo(Role.EMPLOYEE);
        assertThat(saved.isActive()).isTrue();
        assertThat(encoder.matches("Gimnasio2026", saved.getPasswordHash())).isTrue();
    }

    @Test
    void rejectsInvalidUserData() throws Exception {
        mvc.perform(post("/users").with(csrf())
                        .param("username", "a")
                        .param("fullName", " ")
                        .param("password", "corta")
                        .param("confirmPassword", "distinta"))
                .andExpect(status().isOk())
                .andExpect(view().name("users/new"))
                .andExpect(model().attributeHasFieldErrors("form",
                        "username", "fullName", "role", "password", "confirmPassword"));

        assertThat(users.findByUsername("a")).isEmpty();
    }

    @Test
    void rejectsPasswordConfirmationMismatch() throws Exception {
        mvc.perform(post("/users").with(csrf())
                        .param("username", "pedro")
                        .param("fullName", "Pedro")
                        .param("role", "EMPLOYEE")
                        .param("password", "Gimnasio2026")
                        .param("confirmPassword", "Gimnasio2027"))
                .andExpect(view().name("users/new"))
                .andExpect(model().attributeHasFieldErrorCode("form", "confirmPassword", "FieldsMatch"));
    }

    @Test
    void rejectsDuplicateUsername() throws Exception {
        mvc.perform(post("/users").with(csrf())
                        .param("username", "Admin")
                        .param("fullName", "Otro admin")
                        .param("role", "ADMIN")
                        .param("password", "Gimnasio2026")
                        .param("confirmPassword", "Gimnasio2026"))
                .andExpect(view().name("users/new"))
                .andExpect(model().attributeHasFieldErrorCode("form", "username", "duplicate"))
                .andExpect(content().string(containsString("Ya existe un usuario")));
    }

    @Test
    void listShowsUsersAndSearchWithoutResults() throws Exception {
        mvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Administrador del sistema")));

        mvc.perform(get("/users").param("q", "zzz-no-existe"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No se encontraron usuarios")));
    }

    @Test
    void adminCannotDeactivateThemselves() throws Exception {
        Long adminId = users.findByUsername("admin").orElseThrow().getId();

        mvc.perform(post("/users/{id}/deactivate", adminId).with(csrf()).header("Referer", "http://localhost/users"))
                .andExpect(redirectedUrl("/users"))
                .andExpect(flash().attribute("errorMessage", containsString("propio usuario")));

        assertThat(users.findById(adminId).orElseThrow().isActive()).isTrue();
    }

    @Test
    void deactivatesAndReactivatesEmployee() throws Exception {
        Long id = users.save(new UserAccount("temporal", encoder.encode("Clave1234"), "Temporal", Role.EMPLOYEE)).getId();

        mvc.perform(post("/users/{id}/deactivate", id).with(csrf())).andExpect(redirectedUrl("/users"));
        assertThat(users.findById(id).orElseThrow().isActive()).isFalse();

        mvc.perform(post("/users/{id}/activate", id).with(csrf())).andExpect(redirectedUrl("/users"));
        assertThat(users.findById(id).orElseThrow().isActive()).isTrue();
    }

    @Test
    void updatesUserAndResetsPassword() throws Exception {
        Long id = users.save(new UserAccount("editable", encoder.encode("Clave1234"), "Antes", Role.EMPLOYEE)).getId();

        mvc.perform(get("/users/{id}/edit", id)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Antes")));

        mvc.perform(post("/users/{id}", id).with(csrf()).param("fullName", "Después").param("role", "ADMIN"))
                .andExpect(redirectedUrl("/users"));
        mvc.perform(post("/users/{id}/password", id).with(csrf())
                        .param("password", "NuevaClave9").param("confirmPassword", "NuevaClave9"))
                .andExpect(redirectedUrl("/users"));

        UserAccount updated = users.findById(id).orElseThrow();
        assertThat(updated.getFullName()).isEqualTo("Después");
        assertThat(updated.getRole()).isEqualTo(Role.ADMIN);
        assertThat(encoder.matches("NuevaClave9", updated.getPasswordHash())).isTrue();
    }

    @Test
    void editingNonExistentUserShowsNotFoundPage() throws Exception {
        mvc.perform(get("/users/{id}/edit", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("El usuario solicitado no existe")));
    }
}
