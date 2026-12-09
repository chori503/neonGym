package com.neongym.dto;

import com.neongym.entity.Role;
import com.neongym.validation.FieldsMatch;
import com.neongym.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@FieldsMatch(first = "password", second = "confirmPassword", message = "Las contraseñas no coinciden")
public class UserCreateForm {

    @NotBlank(message = "El nombre de usuario es obligatorio")
    @Pattern(regexp = ValidationPatterns.USERNAME,
            message = "Use de 3 a 50 caracteres: letras, números, punto, guion o guion bajo")
    private String username;

    @NotBlank(message = "El nombre completo es obligatorio")
    @Size(max = 120, message = "Máximo 120 caracteres")
    @Pattern(regexp = ValidationPatterns.PERSON_NAME, message = "Solo letras (al menos 2), sin números ni símbolos; se permiten espacios, apóstrofo, punto y guion")
    private String fullName;

    @NotNull(message = "Seleccione un rol")
    private Role role;

    @NotBlank(message = "La contraseña es obligatoria")
    @Pattern(regexp = ValidationPatterns.PASSWORD,
            message = "Mínimo 8 caracteres, con al menos una letra y un número")
    private String password;

    @NotBlank(message = "Confirme la contraseña")
    private String confirmPassword;

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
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

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }
}
