package com.neongym.dto;

import com.neongym.validation.FieldsMatch;
import com.neongym.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

@FieldsMatch(first = "password", second = "confirmPassword", message = "Las contraseñas no coinciden")
public class PasswordResetForm {

    @NotBlank(message = "La contraseña es obligatoria")
    @Pattern(regexp = ValidationPatterns.PASSWORD,
            message = "Mínimo 8 caracteres, con al menos una letra y un número")
    private String password;

    @NotBlank(message = "Confirme la contraseña")
    private String confirmPassword;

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
