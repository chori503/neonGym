package com.neongym.dto;

import com.neongym.validation.ValidDocument;
import com.neongym.validation.ValidationPatterns;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Datos de registro/edición de un cliente. */
public class ClientForm {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 80, message = "Máximo 80 caracteres")
    @Pattern(regexp = ValidationPatterns.PERSON_NAME, message = "Solo letras, espacios, apóstrofo, punto o guion")
    private String firstName;

    @NotBlank(message = "El apellido es obligatorio")
    @Size(max = 80, message = "Máximo 80 caracteres")
    @Pattern(regexp = ValidationPatterns.PERSON_NAME, message = "Solo letras, espacios, apóstrofo, punto o guion")
    private String lastName;

    @NotBlank(message = "El documento es obligatorio")
    @Size(max = 20, message = "Máximo 20 caracteres")
    @ValidDocument
    private String documentNumber;

    @Size(max = 20, message = "Máximo 20 caracteres")
    @Pattern(regexp = ValidationPatterns.PHONE, message = "Teléfono no válido (ej.: 7123-4567 o +503 7123-4567)")
    private String phone;

    @Size(max = 120, message = "Máximo 120 caracteres")
    @Pattern(regexp = ValidationPatterns.EMAIL, message = "Correo electrónico no válido")
    private String email;

    @Size(max = 255, message = "Máximo 255 caracteres")
    private String address;

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String getDocumentNumber() {
        return documentNumber;
    }

    public void setDocumentNumber(String documentNumber) {
        this.documentNumber = documentNumber;
    }

    public String getPhone() {
        return phone;
    }

    public void setPhone(String phone) {
        this.phone = phone;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }
}
