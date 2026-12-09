package com.neongym.exception;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.servlet.FlashMap;
import org.springframework.web.servlet.FlashMapManager;
import org.springframework.web.servlet.DispatcherServlet;
import org.springframework.web.servlet.support.SessionFlashMapManager;

/**
 * Redirección "a la página anterior" tras un error de negocio: solo se usa la ruta del encabezado
 * Referer, nunca un host externo (prevención de redirecciones abiertas).
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @ParameterizedTest(name = "Referer {0} → {1}")
    @CsvSource(nullValues = "NULL", value = {
            "http://localhost:8080/clients/5,         /clients/5",
            "http://localhost:8080/payments?q=ana&page=2, /payments?q=ana&page=2",
            // Host externo: se descarta el host y se conserva solo la ruta (redirección interna)
            "https://sitio-malicioso.example/robar,   /robar",
            // Ruta que empieza con // sería interpretada por el navegador como otro host
            "http://localhost:8080//sitio-malicioso.example, /",
            "http://[direccion-mal-formada,           /",
            "NULL,                                    /",
            "texto-sin-ruta,                          /"
    })
    void usesOnlyThePathOfTheReferer(String referer, String expected) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (referer != null) {
            request.addHeader("Referer", referer);
        }
        assertThat(GlobalExceptionHandler.safeReferer(request)).isEqualTo(expected);
    }

    @Test
    void removesContextPathBecauseRedirectAddsItAgain() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setContextPath("/neongym");
        request.addHeader("Referer", "http://localhost:8080/neongym/clients/5");

        assertThat(GlobalExceptionHandler.safeReferer(request)).isEqualTo("/clients/5");
    }

    @Test
    void integrityViolationRedirectsBackWithGenericMessage() {
        MockHttpServletRequest request = requestWithFlashSupport();
        request.addHeader("Referer", "http://localhost:8080/clients/new");

        String view = handler.handleDataIntegrity(
                new DataIntegrityViolationException("duplicate key", new SQLException("detalle interno de PostgreSQL")),
                request);

        assertThat(view).isEqualTo("redirect:/clients/new");
        FlashMap flash = (FlashMap) request.getAttribute(DispatcherServlet.OUTPUT_FLASH_MAP_ATTRIBUTE);
        assertThat((String) flash.get("errorMessage"))
                .contains("entran en conflicto")
                .doesNotContain("PostgreSQL", "duplicate key");
    }

    private static MockHttpServletRequest requestWithFlashSupport() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        FlashMapManager manager = new SessionFlashMapManager();
        request.setAttribute(DispatcherServlet.FLASH_MAP_MANAGER_ATTRIBUTE, manager);
        request.setAttribute(DispatcherServlet.OUTPUT_FLASH_MAP_ATTRIBUTE, new FlashMap());
        return request;
    }
}
