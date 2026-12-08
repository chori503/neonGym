package com.neongym.dto;

import com.neongym.entity.Role;
import com.neongym.entity.UserAccount;
import java.time.OffsetDateTime;

/** Datos de un usuario para mostrar en pantalla (nunca incluye el hash de la contraseña). */
public record UserSummary(Long id, String username, String fullName, Role role, boolean active,
                          OffsetDateTime createdAt) {

    public static UserSummary from(UserAccount user) {
        return new UserSummary(user.getId(), user.getUsername(), user.getFullName(), user.getRole(),
                user.isActive(), user.getCreatedAt());
    }
}
