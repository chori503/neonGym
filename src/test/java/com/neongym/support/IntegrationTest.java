package com.neongym.support;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

/**
 * Anotación común para pruebas de integración contra PostgreSQL en Testcontainers.
 * Todas las pruebas comparten la misma configuración, por lo que Spring reutiliza
 * un único contexto (y un único contenedor) para toda la ejecución.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({TestcontainersConfiguration.class, TestFixtures.class})
public @interface IntegrationTest {
}
