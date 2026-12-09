package com.neongym.dto;

import com.neongym.entity.DocumentType;
import com.neongym.validation.ValidDocument;
import com.neongym.validation.ValidationPatterns;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Datos de registro/edición de un cliente. */
@ValidDocument
public class ClientForm {

    @NotBlank(message = "El nombre es obligatorio")
    @Size(max = 80, message = "Máximo 80 caracteres")
    @Pattern(regexp = ValidationPatterns.PERSON_NAME, message = "Solo letras (al menos 2), sin números ni símbolos; se permiten espacios, apóstrofo, punto y guion")
    private String firstName;

    @NotBlank(message = "El apellido es obligatorio")
    @Size(max = 80, message = "Máximo 80 caracteres")
    @Pattern(regexp = ValidationPatterns.PERSON_NAME, message = "Solo letras (al menos 2), sin números ni símbolos; se permiten espacios, apóstrofo, punto y guion")
    private String lastName;

    @NotNull(message = "Seleccione el tipo de documento")
    private DocumentType documentType = DocumentType.DUI;

    @NotBlank(message = "El documento es obligatorio")
    @Size(max = 20, message = "Máximo 20 caracteres")
    private String documentNumber;

    @Pattern(regexp = ValidationPatterns.PHONE,
            message = "Teléfono no válido: 8 dígitos que inicien con 2, 6 o 7 (ej.: 7123-4567)")
    private String phone;

    @Size(max = 120, message = "Máximo 120 caracteres")
    @Email(message = "Correo electrónico no válido")
    @Pattern(regexp = ValidationPatterns.EMAIL, message = "Correo electrónico no válido (ej.: nombre@dominio.com)")
    private String email;

    @Size(max = 255, message = "Máximo 255 caracteres")
    @Pattern(regexp = ValidationPatterns.FREE_TEXT, message = "La dirección contiene caracteres no permitidos (< > o de control)")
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

    public DocumentType getDocumentType() {
        return documentType;
    }

    public void setDocumentType(DocumentType documentType) {
        this.documentType = documentType;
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
