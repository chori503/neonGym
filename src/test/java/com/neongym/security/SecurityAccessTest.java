package com.neongym.security;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.logout;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.authenticated;
import static org.springframework.security.test.web.servlet.response.SecurityMockMvcResultMatchers.unauthenticated;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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

/** Autenticación, cierre de sesión y restricciones de acceso por rol. */
@IntegrationTest
@Transactional
class SecurityAccessTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private UserAccountRepository users;

    @Autowired
    private PasswordEncoder encoder;

    @Test
    void anonymousUserIsRedirectedToLogin() throws Exception {
        mvc.perform(get("/")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
        mvc.perform(get("/users")).andExpect(status().is3xxRedirection()).andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void loginPageAndStaticResourcesArePublic() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk());
        mvc.perform(get("/css/app.css")).andExpect(status().isOk());
        mvc.perform(get("/webjars/bootstrap/css/bootstrap.min.css")).andExpect(status().isOk());
    }

    @Test
    void initialAdminCanLogInWithSeededCredentials() throws Exception {
        mvc.perform(formLogin("/login").user("admin").password("Admin123!"))
                .andExpect(authenticated().withUsername("admin").withRoles("ADMIN"))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void usernameIsCaseInsensitiveAtLogin() throws Exception {
        mvc.perform(formLogin("/login").user("ADMIN").password("Admin123!"))
                .andExpect(authenticated().withUsername("admin"));
    }

    @Test
    void wrongPasswordIsRejected() throws Exception {
        mvc.perform(formLogin("/login").user("admin").password("incorrecta1"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void unknownUserIsRejectedWithSameMessage() throws Exception {
        mvc.perform(formLogin("/login").user("noexiste").password("Admin123!"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void deactivatedUserCannotLogIn() throws Exception {
        UserAccount user = new UserAccount("inactivo", encoder.encode("Clave1234"), "Usuario Inactivo", Role.EMPLOYEE);
        user.setActive(false);
        users.save(user);

        mvc.perform(formLogin("/login").user("inactivo").password("Clave1234"))
                .andExpect(unauthenticated())
                .andExpect(redirectedUrl("/login?error"));
    }

    @Test
    void employeeCanLogInAndSeeDashboard() throws Exception {
        users.save(new UserAccount("empleado1", encoder.encode("Clave1234"), "Empleado Uno", Role.EMPLOYEE));

        mvc.perform(formLogin("/login").user("empleado1").password("Clave1234"))
                .andExpect(authenticated().withRoles("EMPLOYEE"));
    }

    @Test
    @WithMockUser(username = "empleado", roles = "EMPLOYEE")
    void employeeCannotAccessUserManagement() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/users")).andExpect(status().isForbidden());
        mvc.perform(get("/users/new")).andExpect(status().isForbidden());
        mvc.perform(post("/users").with(csrf()).param("username", "hacker"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void adminCanAccessUserManagement() throws Exception {
        mvc.perform(get("/users")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void postWithoutCsrfTokenIsRejected() throws Exception {
        mvc.perform(post("/users").param("username", "sin.csrf")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = "ADMIN")
    void logoutRedirectsToLoginPage() throws Exception {
        mvc.perform(logout()).andExpect(redirectedUrl("/login?logout")).andExpect(unauthenticated());
    }
}
