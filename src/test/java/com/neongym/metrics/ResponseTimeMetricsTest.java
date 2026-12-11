package com.neongym.metrics;

import static org.assertj.core.api.Assertions.assertThat;

import com.neongym.support.TestcontainersConfiguration;
import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

/**
 * MEDICIÓN de tiempos de respuesta (no forma parte de la ejecución normal: mvnw.cmd test -Pmetrics).
 * <p>
 * Levanta la aplicación con un servidor HTTP real (puerto aleatorio) contra PostgreSQL 16 en Testcontainers,
 * carga un volumen de datos ficticios, inicia sesión como lo haría un navegador y mide cada operación
 * {@value #SAMPLES} veces tras {@value #WARMUP} repeticiones de calentamiento. Los resultados se escriben en
 * target/metricas/tiempos-respuesta.md y .csv. La prueba solo falla si una operación no responde lo esperado
 * (código HTTP o redirección); los tiempos se registran, no se inventan ni se ajustan.
 */
@Tag("metrics")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ResponseTimeMetricsTest {

    static final int WARMUP = 20;
    static final int SAMPLES = 100;
    static final int CLIENTS = 1000;
    static final double TARGET_P95_MS = 500.0;

    private static final Pattern CSRF = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    @LocalServerPort
    private int port;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private Clock clock;

    private HttpClient http;
    private String csrf;

    @Test
    void measureMainOperations() throws Exception {
        LocalDate today = LocalDate.now(clock);
        Map<String, Integer> dataset = seed();
        http = HttpClient.newBuilder().cookieHandler(new CookieManager())
                .followRedirects(HttpClient.Redirect.NEVER).build();
        login();

        long sampleClientId = jdbc.queryForObject(
                "SELECT id FROM clients WHERE document_number = 'PERF00500'", Long.class);
        long planId = jdbc.queryForObject("SELECT id FROM membership_plans WHERE name = 'Perf Mensual'", Long.class);
        List<Long> freeClients = jdbc.queryForList(
                "SELECT id FROM clients WHERE document_number LIKE 'PERFA%' ORDER BY id", Long.class);
        List<Long> unpaidMemberships = jdbc.queryForList("""
                SELECT m.id FROM memberships m JOIN clients c ON c.id = m.client_id
                WHERE c.document_number LIKE 'PERFP%' ORDER BY m.id
                """, Long.class);
        AtomicInteger newClient = new AtomicInteger();
        AtomicInteger assignIndex = new AtomicInteger();
        AtomicInteger payIndex = new AtomicInteger();

        List<Result> results = new ArrayList<>();
        results.add(measure("Dashboard (indicadores)", "GET /", () -> get("/"), 200));
        results.add(measure("Listado de clientes (página 1)", "GET /clients", () -> get("/clients"), 200));
        results.add(measure("Búsqueda de clientes por documento", "GET /clients?q=…",
                () -> get("/clients?q=perf0050"), 200));
        results.add(measure("Búsqueda sin resultados", "GET /clients?q=…",
                () -> get("/clients?q=zzz-sin-resultados"), 200));
        results.add(measure("Ficha del cliente con historial", "GET /clients/{id}",
                () -> get("/clients/" + sampleClientId), 200));
        results.add(measure("Membresías filtradas por estado", "GET /memberships?status=expiring_soon",
                () -> get("/memberships?status=expiring_soon"), 200));
        results.add(measure("Pagos por rango de fechas (30 días)", "GET /payments?from…&to…",
                () -> get("/payments?from=" + today.minusDays(30) + "&to=" + today), 200));
        results.add(measure("Registro de cliente", "POST /clients",
                () -> post("/clients", Map.of(
                        "firstName", "Nuevo", "lastName", "Rendimiento", "documentType", "PASSPORT",
                        "documentNumber", String.format("PERFN%05d", newClient.incrementAndGet()),
                        "phone", "7000-0000")), 302));
        results.add(measure("Asignación de membresía", "POST /memberships",
                () -> post("/memberships", Map.of(
                        "clientId", freeClients.get(assignIndex.getAndIncrement()).toString(),
                        "planId", Long.toString(planId), "startDate", today.toString())), 302));
        results.add(measure("Registro de pago (membresía + matrícula)", "POST /payments",
                () -> post("/payments", Map.of(
                        "membershipId", unpaidMemberships.get(payIndex.getAndIncrement()).toString(),
                        "paymentDate", today.toString(), "method", "CASH")), 302));
        results.add(measure("Registro de cliente con datos inválidos", "POST /clients",
                () -> post("/clients", Map.of("firstName", "", "lastName", "", "documentNumber", "12345678-5")), 200));
        results.add(measure("Consulta de registro inexistente", "GET /clients/999999999",
                () -> get("/clients/999999999"), 404));

        write(results, dataset);
    }

    // ------------------------------------------------------------------ datos

    private Map<String, Integer> seed() {
        jdbc.update("INSERT INTO membership_plans (name, duration_days, price) VALUES ('Perf Mensual', 30, 25.00)");
        jdbc.update("""
                INSERT INTO clients (first_name, last_name, document_type, document_number, email, registration_date)
                SELECT 'Cliente', 'Rendimiento', 'PASSPORT', 'PERF' || lpad(g::text, 5, '0'),
                       'perf' || g || '@example.com', CURRENT_DATE - (g % 300)
                FROM generate_series(1, ?) g
                """, CLIENTS);
        // Una membresía por cliente, con fechas variadas para que existan todos los estados
        jdbc.update("""
                INSERT INTO memberships (client_id, plan_id, start_date, end_date, applied_price, created_by)
                SELECT c.id, p.id, CURRENT_DATE - (c.id % 60)::int, CURRENT_DATE - (c.id % 60)::int + 29, 25.00, u.id
                FROM clients c, membership_plans p, users u
                WHERE c.document_number LIKE 'PERF0%' AND p.name = 'Perf Mensual' AND u.username = 'admin'
                """);
        // Un pago completo por membresía y la matrícula de cada cliente (con su pago)
        jdbc.update("""
                INSERT INTO payments (membership_id, client_id, concept, amount, payment_date, method, reference,
                                      registered_by)
                SELECT m.id, m.client_id, 'MEMBERSHIP', m.applied_price, m.start_date, 'CARD', 'PERF-REF-' || m.id, u.id
                FROM memberships m, users u WHERE u.username = 'admin'
                """);
        jdbc.update("""
                INSERT INTO payments (membership_id, client_id, concept, amount, payment_date, method, reference,
                                      registered_by)
                SELECT m.id, m.client_id, 'ENROLLMENT', 3.00, m.start_date, 'CARD', 'PERF-REF-' || m.id, u.id
                FROM memberships m, users u WHERE u.username = 'admin'
                """);
        // Clientes sin membresía para medir la asignación
        jdbc.update("""
                INSERT INTO clients (first_name, last_name, document_type, document_number, registration_date)
                SELECT 'Libre', 'Rendimiento', 'PASSPORT', 'PERFA' || lpad(g::text, 5, '0'), CURRENT_DATE
                FROM generate_series(1, ?) g
                """, WARMUP + SAMPLES);
        // Clientes con una membresía sin pagar, para medir el registro del pago (con matrícula)
        jdbc.update("""
                INSERT INTO clients (first_name, last_name, document_type, document_number, registration_date)
                SELECT 'Deudor', 'Rendimiento', 'PASSPORT', 'PERFP' || lpad(g::text, 5, '0'), CURRENT_DATE
                FROM generate_series(1, ?) g
                """, WARMUP + SAMPLES);
        jdbc.update("""
                INSERT INTO memberships (client_id, plan_id, start_date, end_date, applied_price, created_by)
                SELECT c.id, p.id, CURRENT_DATE, CURRENT_DATE + 29, 25.00, u.id
                FROM clients c, membership_plans p, users u
                WHERE c.document_number LIKE 'PERFP%' AND p.name = 'Perf Mensual' AND u.username = 'admin'
                """);

        Map<String, Integer> dataset = new LinkedHashMap<>();
        dataset.put("Clientes", jdbc.queryForObject("SELECT count(*) FROM clients", Integer.class));
        dataset.put("Membresías", jdbc.queryForObject("SELECT count(*) FROM memberships", Integer.class));
        dataset.put("Pagos", jdbc.queryForObject("SELECT count(*) FROM payments", Integer.class));
        return dataset;
    }

    // ------------------------------------------------------------------ HTTP

    private void login() throws Exception {
        csrf = token(get("/login").body());
        HttpResponse<String> response = post("/login", Map.of("username", "admin", "password", "Admin123!"));
        assertThat(response.headers().firstValue("Location").orElse("")).doesNotContain("error");
        // Spring Security genera un token CSRF nuevo después de iniciar sesión
        csrf = token(get("/clients/new").body());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> post(String path, Map<String, String> form) throws IOException, InterruptedException {
        Map<String, String> fields = new LinkedHashMap<>(form);
        fields.put("_csrf", csrf);
        String body = fields.entrySet().stream()
                .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                        + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                .collect(Collectors.joining("&"));
        return http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String token(String html) {
        Matcher m = CSRF.matcher(html);
        assertThat(m.find()).as("token CSRF en la página").isTrue();
        return m.group(1);
    }

    // ------------------------------------------------------------------ medición

    @FunctionalInterface
    interface Call {
        HttpResponse<String> run() throws Exception;
    }

    record Result(String name, String endpoint, double min, double avg, double p50, double p95, double max) {
    }

    private Result measure(String name, String endpoint, Call call, int expectedStatus) throws Exception {
        for (int i = 0; i < WARMUP; i++) {
            check(name, call.run(), expectedStatus);
        }
        double[] ms = new double[SAMPLES];
        for (int i = 0; i < SAMPLES; i++) {
            long start = System.nanoTime();
            HttpResponse<String> response = call.run();
            ms[i] = (System.nanoTime() - start) / 1_000_000.0;
            check(name, response, expectedStatus);
        }
        Arrays.sort(ms);
        double avg = Arrays.stream(ms).average().orElse(0);
        return new Result(name, endpoint, ms[0], avg, percentile(ms, 50), percentile(ms, 95), ms[ms.length - 1]);
    }

    /** Verifica que la operación hizo lo esperado (p. ej. un registro exitoso redirige a la ficha, no al login). */
    private static void check(String name, HttpResponse<String> response, int expectedStatus) {
        assertThat(response.statusCode()).as(name).isEqualTo(expectedStatus);
        if (expectedStatus == 302) {
            assertThat(response.headers().firstValue("Location").orElse("")).as(name).contains("/clients/");
        }
    }

    /** Percentil por el método del rango más cercano sobre los datos ordenados. */
    static double percentile(double[] sorted, int p) {
        int rank = (int) Math.ceil(p / 100.0 * sorted.length);
        return sorted[Math.max(0, rank - 1)];
    }

    private void write(List<Result> results, Map<String, Integer> dataset) throws IOException {
        Path dir = Path.of("target", "metricas");
        Files.createDirectories(dir);

        StringBuilder csv = new StringBuilder("operacion,endpoint,min_ms,promedio_ms,p50_ms,p95_ms,max_ms\n");
        StringBuilder md = new StringBuilder();
        md.append("# Tiempos de respuesta\n\n")
                .append("- Fecha de la medición: ").append(OffsetDateTime.now(clock).withNano(0)).append('\n')
                .append("- Muestras por operación: ").append(SAMPLES).append(" (tras ").append(WARMUP)
                .append(" de calentamiento), secuenciales, un solo usuario\n")
                .append("- Volumen de datos: ").append(dataset.entrySet().stream()
                        .map(e -> e.getValue() + " " + e.getKey().toLowerCase(Locale.ROOT))
                        .collect(Collectors.joining(", "))).append('\n')
                .append("- Medido desde el cliente HTTP (incluye Spring Security, controlador, servicio, ")
                .append("consultas a PostgreSQL y renderizado Thymeleaf)\n")
                .append("- Objetivo de referencia: p95 < ").append((int) TARGET_P95_MS).append(" ms\n\n")
                .append("| Operación | Endpoint | Mín (ms) | Promedio (ms) | p50 (ms) | p95 (ms) | Máx (ms) | p95 < ")
                .append((int) TARGET_P95_MS).append(" ms |\n|---|---|---:|---:|---:|---:|---:|:---:|\n");
        for (Result r : results) {
            csv.append(String.format(Locale.ROOT, "\"%s\",\"%s\",%.2f,%.2f,%.2f,%.2f,%.2f%n",
                    r.name(), r.endpoint(), r.min(), r.avg(), r.p50(), r.p95(), r.max()));
            md.append(String.format(Locale.ROOT, "| %s | `%s` | %.1f | %.1f | %.1f | %.1f | %.1f | %s |%n",
                    r.name(), r.endpoint(), r.min(), r.avg(), r.p50(), r.p95(), r.max(),
                    r.p95() < TARGET_P95_MS ? "Sí" : "No"));
        }
        Files.writeString(dir.resolve("tiempos-respuesta.csv"), csv.toString(), StandardCharsets.UTF_8);
        Files.writeString(dir.resolve("tiempos-respuesta.md"), md.toString(), StandardCharsets.UTF_8);
        System.out.println(md);
    }
}
