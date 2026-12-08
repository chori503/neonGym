package com.neongym.service;

import com.neongym.dto.PasswordResetForm;
import com.neongym.dto.UserCreateForm;
import com.neongym.dto.UserSummary;
import com.neongym.dto.UserUpdateForm;
import com.neongym.entity.Role;
import com.neongym.entity.UserAccount;
import com.neongym.exception.BusinessException;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.exception.ResourceNotFoundException;
import com.neongym.repository.UserAccountRepository;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Gestión de usuarios del sistema. Garantiza que siempre exista al menos un
 * administrador activo y que nadie pueda desactivarse o degradarse a sí mismo.
 */
@Service
@Transactional
public class UserService {

    private final UserAccountRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserAccountRepository repository, PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public List<UserSummary> search(String query) {
        String q = query == null ? "" : query.trim();
        return repository.search(q).stream().map(UserSummary::from).toList();
    }

    @Transactional(readOnly = true)
    public UserSummary findById(Long id) {
        return UserSummary.from(getUser(id));
    }

    public UserSummary create(UserCreateForm form) {
        String username = normalizeUsername(form.getUsername());
        if (repository.existsByUsername(username)) {
            throw new DuplicateResourceException("username", "Ya existe un usuario con ese nombre de usuario");
        }
        UserAccount user = new UserAccount(username, passwordEncoder.encode(form.getPassword()),
                form.getFullName().trim(), form.getRole());
        return UserSummary.from(repository.save(user));
    }

    public void update(Long id, UserUpdateForm form, String actingUsername) {
        UserAccount user = getUser(id);
        if (user.getRole() == Role.ADMIN && form.getRole() != Role.ADMIN) {
            if (user.getUsername().equals(actingUsername)) {
                throw new BusinessException("No puede quitarse a sí mismo el rol de administrador");
            }
            ensureAnotherActiveAdminExists(user);
        }
        user.setFullName(form.getFullName().trim());
        user.setRole(form.getRole());
    }

    public void resetPassword(Long id, PasswordResetForm form) {
        getUser(id).setPasswordHash(passwordEncoder.encode(form.getPassword()));
    }

    public void setActive(Long id, boolean active, String actingUsername) {
        UserAccount user = getUser(id);
        if (!active) {
            if (user.getUsername().equals(actingUsername)) {
                throw new BusinessException("No puede desactivar su propio usuario");
            }
            ensureAnotherActiveAdminExists(user);
        }
        user.setActive(active);
    }

    private void ensureAnotherActiveAdminExists(UserAccount user) {
        if (user.isActiveAdmin() && repository.countByRoleAndActiveTrue(Role.ADMIN) <= 1) {
            throw new BusinessException("Debe existir al menos un administrador activo");
        }
    }

    private UserAccount getUser(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El usuario solicitado no existe"));
    }

    static String normalizeUsername(String username) {
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
