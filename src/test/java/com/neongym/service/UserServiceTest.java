package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neongym.dto.UserCreateForm;
import com.neongym.dto.UserUpdateForm;
import com.neongym.entity.Role;
import com.neongym.entity.UserAccount;
import com.neongym.exception.BusinessException;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.exception.ResourceNotFoundException;
import com.neongym.repository.UserAccountRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Pruebas unitarias de las reglas de negocio de usuarios (sin base de datos). */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserAccountRepository repository;

    private final PasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(repository, encoder);
    }

    @Test
    void createNormalizesUsernameAndHashesPassword() {
        when(repository.existsByUsername("maria.lopez")).thenReturn(false);
        when(repository.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

        service.create(createForm("  Maria.Lopez ", "Secreta123"));

        ArgumentCaptor<UserAccount> saved = ArgumentCaptor.forClass(UserAccount.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("maria.lopez");
        assertThat(saved.getValue().getPasswordHash()).isNotEqualTo("Secreta123").startsWith("$2a$");
        assertThat(encoder.matches("Secreta123", saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void createRejectsDuplicateUsername() {
        when(repository.existsByUsername("admin")).thenReturn(true);

        assertThatThrownBy(() -> service.create(createForm("ADMIN", "Secreta123")))
                .isInstanceOf(DuplicateResourceException.class)
                .satisfies(ex -> assertThat(((DuplicateResourceException) ex).getField()).isEqualTo("username"));
        verify(repository, never()).save(any());
    }

    @Test
    void userCannotDeactivateThemselves() {
        when(repository.findById(1L)).thenReturn(Optional.of(user("ana", Role.EMPLOYEE)));

        assertThatThrownBy(() -> service.setActive(1L, false, "ana"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("propio usuario");
    }

    @Test
    void lastActiveAdminCannotBeDeactivated() {
        when(repository.findById(1L)).thenReturn(Optional.of(user("jefe", Role.ADMIN)));
        when(repository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> service.setActive(1L, false, "otro"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("al menos un administrador");
    }

    @Test
    void adminCanBeDeactivatedWhenAnotherActiveAdminExists() {
        UserAccount admin = user("jefe", Role.ADMIN);
        when(repository.findById(1L)).thenReturn(Optional.of(admin));
        when(repository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(2L);

        service.setActive(1L, false, "otro");

        assertThat(admin.isActive()).isFalse();
    }

    @Test
    void adminCannotRemoveOwnAdminRole() {
        when(repository.findById(1L)).thenReturn(Optional.of(user("jefe", Role.ADMIN)));

        assertThatThrownBy(() -> service.update(1L, new UserUpdateForm("Jefe", Role.EMPLOYEE), "jefe"))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("rol de administrador");
    }

    @Test
    void lastActiveAdminCannotBeDemoted() {
        when(repository.findById(1L)).thenReturn(Optional.of(user("jefe", Role.ADMIN)));
        when(repository.countByRoleAndActiveTrue(Role.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> service.update(1L, new UserUpdateForm("Jefe", Role.EMPLOYEE), "otro"))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void updateChangesNameAndRole() {
        UserAccount employee = user("ana", Role.EMPLOYEE);
        when(repository.findById(1L)).thenReturn(Optional.of(employee));

        service.update(1L, new UserUpdateForm("  Ana Pérez ", Role.ADMIN), "admin");

        assertThat(employee.getFullName()).isEqualTo("Ana Pérez");
        assertThat(employee.getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void operationsOnMissingUserThrowNotFound() {
        when(repository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.findById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    private static UserCreateForm createForm(String username, String password) {
        UserCreateForm form = new UserCreateForm();
        form.setUsername(username);
        form.setFullName("Usuario de prueba");
        form.setRole(Role.EMPLOYEE);
        form.setPassword(password);
        form.setConfirmPassword(password);
        return form;
    }

    private static UserAccount user(String username, Role role) {
        return new UserAccount(username, "hash", "Nombre " + username, role);
    }
}
