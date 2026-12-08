package com.neongym.controller.support;

import java.util.Map;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Construye la URL base de un listado con sus filtros actuales, para que la paginación los conserve.
 * Resultado: "/clients?q=ana&status=active&" (lista para concatenar "page=N").
 */
public final class PageLinks {

    private PageLinks() {
    }

    public static String baseUrl(String path, Map<String, String> filters) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath(path);
        filters.forEach((name, value) -> {
            if (value != null && !value.isBlank()) {
                builder.queryParam(name, value);
            }
        });
        String url = builder.encode().build().toUriString();
        return url + (url.contains("?") ? "&" : "?");
    }
}
