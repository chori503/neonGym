package com.neongym.dto;

import com.neongym.entity.Client;
import com.neongym.entity.DocumentType;
import java.time.LocalDate;

/** Datos de un cliente para mostrar en pantalla. */
public record ClientSummary(Long id, String firstName, String lastName, DocumentType documentType,
                            String documentNumber, String phone,
                            String email, String address, LocalDate registrationDate, boolean active) {

    public static ClientSummary from(Client c) {
        return new ClientSummary(c.getId(), c.getFirstName(), c.getLastName(), c.getDocumentType(),
                c.getDocumentNumber(), c.getPhone(),
                c.getEmail(), c.getAddress(), c.getRegistrationDate(), c.isActive());
    }

    public String fullName() {
        return firstName + " " + lastName;
    }
}
