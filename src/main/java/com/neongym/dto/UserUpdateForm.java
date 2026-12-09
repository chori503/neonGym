package com.neongym.dto;

import com.neongym.entity.Role;
import com.neongym.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Datos editables de un usuario existente (el nombre de usuario no se modifica). */
public class UserUpdateForm {

    @NotBlank(message = "El nombre completo es obligatorio")
    @Size(max = 120, message = "Máximo 120 caracteres")
    @Pattern(regexp = ValidationPatterns.PERSON_NAME, message = "Solo letras (al menos 2), sin números ni símbolos; se permiten espacios, apóstrofo, punto y guion")
    private String fullName;

    @NotNull(message = "Seleccione un rol")
    private Role role;

    public UserUpdateForm() {
    }

    public UserUpdateForm(String fullName, Role role) {
        this.fullName = fullName;
        this.role = role;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public Role getRole() {
        return role;
    }

    public void setRole(Role role) {
        this.role = role;
    }
}
