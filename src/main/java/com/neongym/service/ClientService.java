package com.neongym.service;

import com.neongym.dto.ClientForm;
import com.neongym.dto.ClientSummary;
import com.neongym.dto.StatusFilter;
import com.neongym.entity.Client;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.exception.ResourceNotFoundException;
import com.neongym.repository.ClientRepository;
import com.neongym.validation.DocumentNumbers;
import com.neongym.validation.PhoneNumbers;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Registro, consulta y mantenimiento de clientes. */
@Service
@Transactional
public class ClientService {

    public static final int PAGE_SIZE = 10;

    private final ClientRepository repository;
    private final Clock clock;

    public ClientService(ClientRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ClientSummary> search(String query, StatusFilter status, int page) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), PAGE_SIZE,
                Sort.by("lastName", "firstName", "id"));
        return repository.search(SearchPatterns.contains(query), status.active(), pageable).map(ClientSummary::from);
    }

    @Transactional(readOnly = true)
    public ClientSummary findById(Long id) {
        return ClientSummary.from(getClient(id));
    }

    @Transactional(readOnly = true)
    public ClientForm getForm(Long id) {
        Client c = getClient(id);
        ClientForm form = new ClientForm();
        form.setFirstName(c.getFirstName());
        form.setLastName(c.getLastName());
        form.setDocumentType(c.getDocumentType());
        form.setDocumentNumber(c.getDocumentNumber());
        form.setPhone(c.getPhone());
        form.setEmail(c.getEmail());
        form.setAddress(c.getAddress());
        return form;
    }

    public ClientSummary create(ClientForm form) {
        String document = DocumentNumbers.normalize(form.getDocumentType(), form.getDocumentNumber());
        String email = normalizeEmail(form.getEmail());
        if (repository.existsByDocumentNumber(document)) {
            throw duplicateDocument();
        }
        if (email != null && repository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }
        Client client = new Client(clean(form.getFirstName()), clean(form.getLastName()), form.getDocumentType(),
                document, LocalDate.now(clock));
        applyContactData(client, form, email);
        return ClientSummary.from(repository.save(client));
    }

    public ClientSummary update(Long id, ClientForm form) {
        Client client = getClient(id);
        String document = DocumentNumbers.normalize(form.getDocumentType(), form.getDocumentNumber());
        String email = normalizeEmail(form.getEmail());
        if (repository.existsByDocumentNumberAndIdNot(document, id)) {
            throw duplicateDocument();
        }
        if (email != null && repository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw duplicateEmail();
        }
        client.setFirstName(clean(form.getFirstName()));
        client.setLastName(clean(form.getLastName()));
        client.setDocumentType(form.getDocumentType());
        client.setDocumentNumber(document);
        applyContactData(client, form, email);
        return ClientSummary.from(client);
    }

    public void setActive(Long id, boolean active) {
        getClient(id).setActive(active);
    }

    /** Para otros servicios (p. ej. membresías): obtiene la entidad o lanza 404. */
    @Transactional(readOnly = true)
    public Client getClient(Long id) {
        return repository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("El cliente solicitado no existe"));
    }

    private static void applyContactData(Client client, ClientForm form, String email) {
        client.setPhone(PhoneNumbers.normalize(form.getPhone()));
        client.setEmail(email);
        client.setAddress(blankToNull(form.getAddress()));
    }

    private static DuplicateResourceException duplicateDocument() {
        return new DuplicateResourceException("documentNumber", "Ya existe un cliente con ese documento");
    }

    private static DuplicateResourceException duplicateEmail() {
        return new DuplicateResourceException("email", "Ya existe un cliente con ese correo electrónico");
    }

    private static String normalizeEmail(String email) {
        String e = blankToNull(email);
        return e == null ? null : e.toLowerCase(Locale.ROOT);
    }

    /** Recorta y reduce espacios internos repetidos. */
    private static String clean(String value) {
        return value.trim().replaceAll("\\s+", " ");
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : clean(value);
    }
}
