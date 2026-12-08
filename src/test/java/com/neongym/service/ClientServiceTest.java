package com.neongym.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.neongym.dto.ClientForm;
import com.neongym.dto.ClientSummary;
import com.neongym.entity.Client;
import com.neongym.exception.DuplicateResourceException;
import com.neongym.repository.ClientRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClientServiceTest {

    private static final ZoneId SV = ZoneId.of("America/El_Salvador");

    @Mock
    private ClientRepository repository;

    private ClientService service;

    @BeforeEach
    void setUp() {
        // 2026-03-15 23:30 en El Salvador = 2026-03-16 05:30 UTC: la fecha de registro debe ser la local
        Clock clock = Clock.fixed(Instant.parse("2026-03-16T05:30:00Z"), SV);
        service = new ClientService(repository, clock);
    }

    @Test
    void createNormalizesDataAndUsesLocalRegistrationDate() {
        when(repository.save(any(Client.class))).thenAnswer(inv -> inv.getArgument(0));

        ClientSummary created = service.create(form("  ana   maría ", " Pérez ", "123456784", " ANA@Ejemplo.COM ", "  "));

        assertThat(created.firstName()).isEqualTo("ana maría");
        assertThat(created.lastName()).isEqualTo("Pérez");
        assertThat(created.documentNumber()).isEqualTo("12345678-4");
        assertThat(created.email()).isEqualTo("ana@ejemplo.com");
        assertThat(created.phone()).isNull();
        assertThat(created.registrationDate()).isEqualTo(LocalDate.of(2026, 3, 15));
        assertThat(created.active()).isTrue();
    }

    @Test
    void createRejectsDuplicateDocument() {
        when(repository.existsByDocumentNumber("12345678-4")).thenReturn(true);

        assertThatThrownBy(() -> service.create(form("Ana", "Pérez", "12345678-4", null, null)))
                .isInstanceOf(DuplicateResourceException.class)
                .extracting("field").isEqualTo("documentNumber");
        verify(repository, never()).save(any());
    }

    @Test
    void createRejectsDuplicateEmailIgnoringCase() {
        when(repository.existsByEmailIgnoreCase("ana@ejemplo.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(form("Ana", "Pérez", "12345678-4", "Ana@Ejemplo.com", null)))
                .isInstanceOf(DuplicateResourceException.class)
                .extracting("field").isEqualTo("email");
    }

    @Test
    void updateAllowsKeepingOwnDocumentButNotAnotherClients() {
        Client existing = new Client("Ana", "Pérez", "12345678-4", LocalDate.of(2026, 1, 1));
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.existsByDocumentNumberAndIdNot("12345678-4", 1L)).thenReturn(false);

        service.update(1L, form("Ana", "Pérez López", "12345678-4", null, "7123-4567"));
        assertThat(existing.getLastName()).isEqualTo("Pérez López");
        assertThat(existing.getPhone()).isEqualTo("7123-4567");

        when(repository.existsByDocumentNumberAndIdNot("87654321-0", 1L)).thenReturn(true);
        assertThatThrownBy(() -> service.update(1L, form("Ana", "Pérez", "87654321-0", null, null)))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void searchEscapesLikeWildcards() {
        assertThat(SearchPatterns.contains(" 50%_Off ")).isEqualTo("%50\\%\\_off%");
        assertThat(SearchPatterns.contains(null)).isEqualTo("%%");
    }

    private static ClientForm form(String first, String last, String doc, String email, String phone) {
        ClientForm f = new ClientForm();
        f.setFirstName(first);
        f.setLastName(last);
        f.setDocumentNumber(doc);
        f.setEmail(email);
        f.setPhone(phone);
        return f;
    }
}
