package com.neongym.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.servlet.support.RequestContextUtils;

/**
 * Traduce las excepciones a mensajes comprensibles, sin exponer detalles internos.
 * Los errores no previstos los atiende Spring Boot con las plantillas templates/error/*.
 */
@ControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String handleNotFound(ResourceNotFoundException ex, Model model) {
        model.addAttribute("message", ex.getMessage());
        return "error/404";
    }

    /** Regla de negocio violada en una acción: vuelve a la página anterior con el mensaje. */
    @ExceptionHandler(BusinessException.class)
    public String handleBusiness(BusinessException ex, HttpServletRequest request) {
        return redirectBackWithError(request, ex.getMessage());
    }

    /** Restricción de BD violada (p. ej. dos registros simultáneos con el mismo dato único). */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public String handleDataIntegrity(DataIntegrityViolationException ex, HttpServletRequest request) {
        log.warn("Violación de integridad en {}: {}", request.getRequestURI(), ex.getMostSpecificCause().getMessage());
        return redirectBackWithError(request,
                "La operación no se pudo completar porque los datos entran en conflicto con registros existentes.");
    }

    private String redirectBackWithError(HttpServletRequest request, String message) {
        RequestContextUtils.getOutputFlashMap(request).put("errorMessage", message);
        return "redirect:" + safeReferer(request);
    }

    /** Usa solo la ruta del Referer (nunca un host externo) para evitar redirecciones abiertas. */
    static String safeReferer(HttpServletRequest request) {
        String referer = request.getHeader("Referer");
        if (referer != null) {
            try {
                URI uri = URI.create(referer);
                String path = uri.getRawPath();
                if (path != null && path.startsWith("/") && !path.startsWith("//")) {
                    String contextPath = request.getContextPath();
                    if (!contextPath.isEmpty() && path.startsWith(contextPath)) {
                        path = path.substring(contextPath.length());
                    }
                    return uri.getRawQuery() == null ? path : path + "?" + uri.getRawQuery();
                }
            } catch (IllegalArgumentException ignored) {
                // Referer mal formado: se usa la página de inicio
            }
        }
        return "/";
    }
}
