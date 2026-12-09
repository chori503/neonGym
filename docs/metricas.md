# Estrategia de validación y métricas

Este documento describe **cómo** se validó la aplicación Neon Gym y presenta los **resultados obtenidos al ejecutar** las pruebas. Ningún valor está escrito a mano: todos provienen de los reportes que generan las herramientas, y se pueden volver a obtener con un solo comando.

```cmd
iniciar-db.cmd
medir-metricas.cmd
```

El script (`scripts/medir-metricas.ps1`) genera `target/metricas/resumen.md`. La copia íntegra de la ejecución que se reporta aquí está en [`resultados/resumen-2026-12-08.md`](resultados/resumen-2026-12-08.md), junto con los datos en CSV ([tiempos de respuesta](resultados/tiempos-respuesta-2026-12-08.csv), [tiempo de inicio](resultados/inicio-2026-12-08.csv)).

## 1. Qué se mide y cómo

| Métrica | Herramienta | Cómo se obtiene |
|---|---|---|
| Porcentaje de pruebas ejecutadas correctamente | JUnit 5 + Maven Surefire | `mvnw clean verify`; el script suma los atributos `tests`, `failures`, `errors` y `skipped` de los reportes XML `target/surefire-reports/TEST-*.xml` |
| Cobertura de código | JaCoCo | Agente de JaCoCo durante las pruebas; el script lee `target/site/jacoco/jacoco.csv` |
| Tiempo de respuesta de operaciones principales | Prueba `ResponseTimeMetricsTest` (perfil Maven `metrics`) | Aplicación completa con servidor HTTP real (puerto aleatorio) y PostgreSQL 16 (Testcontainers); se cargan 1 120 clientes, 1 000 membresías y 1 500 pagos ficticios; se inicia sesión como un navegador (cookie de sesión + token CSRF) y cada operación se ejecuta 20 veces de calentamiento y **100 veces medidas** con `System.nanoTime()`. Se reportan mínimo, promedio, mediana (p50), percentil 95 y máximo |
| Tiempo de inicio de la aplicación | Script + registro de Spring Boot | Se arranca el `.jar` empaquetado 5 veces contra el PostgreSQL de docker-compose y se lee la línea `Started NeonGymApplication in X seconds (process running for Y)` |
| Comportamiento ante datos inválidos, consultas sin resultados, errores y situaciones límite | Pruebas automatizadas específicas | Ver la matriz de la sección 4; su resultado forma parte del porcentaje de éxito |

Decisiones para que las mediciones sean confiables:

- **Base de datos real en todas las pruebas de integración** (PostgreSQL 16 con Testcontainers, la misma imagen que docker-compose). Así se validan también las restricciones e índices definidos por Flyway, cosa que una base en memoria (H2) no permitiría.
- **El agente de JaCoCo se desactiva al medir tiempos** (`jacoco.skip` en el perfil `metrics`), porque la instrumentación del código aumentaba los tiempos entre un 5 % y un 10 % en una medición previa.
- **Cada operación medida verifica su resultado** (código HTTP y, en los registros, que la redirección vaya a la ficha del cliente y no al login o al formulario con errores). Una medición de una operación que falla no se cuenta como válida: la prueba falla.
- **Calentamiento previo** (20 repeticiones) para que la compilación JIT de la JVM no distorsione las primeras muestras.
- **Se registran las condiciones del equipo** (CPU, memoria, sistema, versiones y estado de energía) porque los tiempos dependen del hardware.

## 2. Resultados (ejecución del 08/12/2026)

**Entorno:** AMD Ryzen 7 4800H (16 hilos), 15.4 GB de RAM, Windows 11 Home, OpenJDK 21.0.12.1, Docker 29.6.1. **El equipo funcionaba con batería y con el plan de energía "Ahorro de energía"** (ver la interpretación).

### 2.1 Pruebas automatizadas

| Indicador | Valor |
|---|---:|
| Pruebas ejecutadas | 148 |
| Exitosas | 148 |
| Fallidas / con error / omitidas | 0 / 0 / 0 |
| **Porcentaje de éxito** | **100.00 %** |
| Tiempo de las pruebas (suma de las 19 clases) | 71.0 s |
| Tiempo total de `mvnw clean verify` | 106.7 s |

Las 148 pruebas son 72 unitarias (sin base de datos) y 76 de integración (PostgreSQL real). La clase que más tarda (`ClientControllerTest`, ≈ 45 s) es la primera en ejecutarse y absorbe el arranque del contenedor de PostgreSQL y del contexto de Spring, que luego reutilizan las demás.

### 2.2 Cobertura de código

| Métrica | Cubiertas / total | Cobertura |
|---|---:|---:|
| Líneas | 1043 / 1089 | **95.8 %** |
| Ramas (if/switch) | 240 / 283 | **84.8 %** |
| Instrucciones | 4899 / 5102 | 96.0 % |

El paquete con menor cobertura de líneas es el raíz (`com.neongym`, 33.3 %): contiene solo el método `main`, que las pruebas no ejecutan porque arrancan la aplicación por su cuenta. En esta ejecución el paquete `exception` tenía la menor cobertura de ramas (42.9 %): no se probaban la protección contra redirecciones abiertas ni el manejo de violaciones de integridad. Por eso se agregó después `GlobalExceptionHandlerTest` (ver sección 2.6).

### 2.3 Tiempos de respuesta

100 muestras por operación, secuenciales, un usuario, con 1 120 clientes, 1 000 membresías y 1 500 pagos. Objetivo de referencia fijado antes de medir: **p95 < 500 ms**.

| Operación | Endpoint | Mín (ms) | Promedio (ms) | p50 (ms) | p95 (ms) | Máx (ms) | p95 < 500 ms |
|---|---|---:|---:|---:|---:|---:|:---:|
| Dashboard (indicadores) | `GET /` | 131.9 | 148.9 | 144.5 | 175.4 | 228.6 | Sí |
| Listado de clientes (página 1) | `GET /clients` | 40.7 | 49.3 | 45.3 | 61.8 | 129.5 | Sí |
| Búsqueda de clientes por nombre | `GET /clients?q=…` | 47.4 | 53.3 | 50.0 | 67.6 | 122.0 | Sí |
| Búsqueda sin resultados | `GET /clients?q=…` | 20.8 | 24.0 | 22.1 | 34.2 | 37.5 | Sí |
| Ficha del cliente con historial | `GET /clients/{id}` | 42.2 | 48.1 | 46.8 | 57.4 | 67.4 | Sí |
| Membresías filtradas por estado | `GET /memberships?status=expiring_soon` | 45.9 | 55.5 | 51.4 | 80.9 | 128.5 | Sí |
| Pagos por rango de fechas (30 días) | `GET /payments?from…&to…` | 70.3 | 81.8 | 75.9 | 119.9 | 160.3 | Sí |
| Registro de cliente | `POST /clients` | 16.1 | 18.0 | 17.8 | 20.6 | 23.6 | Sí |
| Asignación de membresía | `POST /memberships` | 33.2 | 36.4 | 35.9 | 40.4 | 48.2 | Sí |
| Registro de pago | `POST /payments` | 40.4 | 43.9 | 43.6 | 46.0 | 52.6 | Sí |
| Registro de cliente con datos inválidos | `POST /clients` | 8.6 | 10.4 | 9.9 | 13.4 | 26.6 | Sí |
| Consulta de registro inexistente | `GET /clients/999999999` | 12.0 | 14.5 | 13.7 | 21.3 | 24.4 | Sí |

Las 12 operaciones cumplen el objetivo. La más lenta es el dashboard (p95 = 175.4 ms), porque ejecuta en cada visita unas diez consultas de agregación (conteos por estado, sumas de pagos y saldo pendiente) además de las dos listas. Los registros (`POST`) miden solo el procesamiento y la redirección, sin cargar la página siguiente.

### 2.4 Tiempo de inicio

| Arranque | Spring (s) | Proceso JVM (s) |
|---:|---:|---:|
| 1 | 20.325 | 22.174 |
| 2 | 20.043 | 21.696 |
| 3 | 19.826 | 21.504 |
| 4 | 20.290 | 22.088 |
| 5 | 20.251 | 21.876 |
| **Promedio** | **20.147** | **21.868** |
| Mínimo / máximo | 19.826 / 20.325 | 21.504 / 22.174 |

Con el esquema ya migrado (Flyway solo valida las 6 migraciones).

### 2.5 Interpretación y condiciones de la medición

- **El tiempo de inicio (≈ 20 s) es alto para una aplicación de este tamaño.** El registro de un arranque muestra que no hay un único cuello de botella: todas las fases (contexto web ≈ 5 s, Hibernate ≈ 4 s, repositorios y seguridad ≈ 4 s) son proporcionalmente lentas. En el momento de medir, el equipo estaba **en batería con el plan "Ahorro de energía"**, que limita la frecuencia del procesador. Ese factor afecta a todos los tiempos de este documento; **no se cuantificó su efecto** (no se volvió a medir conectado a la corriente). Para un informe comparable se recomienda repetir `medir-metricas.cmd` con el equipo conectado y el plan "Equilibrado"; el script deja registradas esas condiciones en cada ejecución.
- Los tiempos de respuesta corresponden a **un solo usuario con solicitudes secuenciales**; no son una prueba de carga ni de concurrencia.
- La aplicación y PostgreSQL (en Docker Desktop) se ejecutaron en el mismo equipo; no hay latencia de red real.
- Los resultados varían entre ejecuciones: en una ejecución anterior del mismo día, con las mismas condiciones, el p95 del dashboard fue 188.3 ms y el arranque promedió 20.5 s.

### 2.6 Ejecución posterior con el código final (incompleta)

Después de la ejecución reportada se agregó `GlobalExceptionHandlerTest` (9 pruebas) y se repitió `medir-metricas.cmd`. **Esa tercera ejecución se interrumpió** en el quinto arranque del paso de tiempo de inicio, porque el sistema se quedó sin memoria disponible, y no llegó a generar el resumen. El paso 1 sí terminó; sus valores, leídos de los reportes que generó ([`resultados/pruebas-ejecucion3-2026-12-08.csv`](resultados/pruebas-ejecucion3-2026-12-08.csv) y `jacoco.csv`), son:

| Indicador | Ejecución reportada (sección 2.1–2.2) | Ejecución 3 (código final) |
|---|---:|---:|
| Pruebas ejecutadas | 148 | 157 |
| Exitosas | 148 | 157 |
| Porcentaje de éxito | 100.00 % | 100.00 % |
| Cobertura de líneas | 95.8 % (1043/1089) | 96.3 % (1049/1089) |
| Cobertura de ramas | 84.8 % (240/283) | 86.9 % (246/283) |
| Paquete `exception`: líneas / ramas | 81.8 % / 42.9 % | 100.0 % / 85.7 % |

Los tiempos de respuesta y los cuatro arranques que alcanzaron a completarse en la ejecución 3 no se reportan aquí porque la ejecución quedó incompleta. **Pendiente:** repetir `medir-metricas.cmd` con memoria suficiente (y, de preferencia, con el equipo conectado a la corriente) para obtener un resumen completo del código final.

## 3. Calidad de las pruebas

Que todas las pruebas pasen solo es significativo si las pruebas detectan errores. Además de la cobertura, se hicieron **pruebas de mutación manuales**: se introdujo un defecto a propósito, se confirmó que alguna prueba fallaba y se restauró el código.

| Defecto introducido | Prueba que lo detectó |
|---|---|
| Filtro SQL de "Activa" con `>=` en lugar de `>` (una membresía que vence en 5 días aparecía como activa) | `MembershipControllerTest.filtersListByComputedStatus` |
| Regla de sobrepago relajada ($1.00 de tolerancia) | `PaymentServiceTest.rejectsAmountAboveBalance` y `PaymentControllerTest.rejectsOverpaymentAndFullyPaidMembership` |
| Sin la corrección de zona horaria (fechas leídas en UTC) | `TimestampTimezoneTest` |

Durante la revisión también se encontraron y corrigieron dos aserciones que siempre se cumplían (ver "Problemas encontrados" en el README).

## 4. Matriz de escenarios validados

Cada fila está cubierta por pruebas automatizadas, todas superadas tanto en la ejecución reportada (148 pruebas) como en la ejecución 3 (157 pruebas).

### 4.1 Datos inválidos

| Escenario | Comportamiento esperado | Prueba |
|---|---|---|
| Cliente sin nombre, con apellido con números, DUI con dígito verificador incorrecto, teléfono y correo mal formados | Se rechaza con un mensaje por campo; no se guarda nada | `ClientControllerTest.rejectsMissingAndMalformedFields` |
| DUI con verificador incorrecto; documentos con caracteres no permitidos o de longitud inválida | Rechazado | `DocumentNumbersTest` (19 casos) |
| Documento o correo duplicado (aunque cambien mayúsculas) | Error en el campo correspondiente | `ClientControllerTest.rejectsDuplicateDocumentAndEmail`, `ClientServiceTest` |
| Usuario con datos inválidos, contraseña débil o que no coincide, usuario duplicado | Errores por campo | `UserControllerTest` |
| Plan con duración 0 o > 3650, precio negativo o con 3 decimales, nombre duplicado | Errores por campo | `PlanControllerTest.rejectsInvalidDurationPriceAndName`, `rejectsDuplicateNameIgnoringCase` |
| Texto en campos numéricos ("abc", "treinta") | Mensaje comprensible, nunca "Failed to convert" | `PlanControllerTest.nonNumericValuesShowFriendlyMessages` |
| Membresía sin plan o fecha, fecha inexistente (30/02), fuera del rango permitido | Rechazada con mensaje | `MembershipControllerTest.rejectsMissingDataAndInvalidDates` |
| Membresía que se traslapa con otra del mismo cliente | Rechazada, indicando las fechas en conflicto | `MembershipControllerTest.rejectsOverlappingMembership`, `MembershipServiceTest` |
| Cliente o plan inactivo | No se puede asignar | `MembershipControllerTest.inactiveClientsAndPlansCannotBeAssigned` |
| Pago de 0, negativo, con 3 decimales o con texto; fecha futura | Rechazado | `PaymentControllerTest.rejectsInvalidAmountsAndDates` |
| Pago mayor que el saldo; pago en membresía ya pagada o cancelada | Rechazado | `PaymentControllerTest`, `PaymentServiceTest` |
| Tarjeta o transferencia sin referencia; referencia repetida | Error en el campo referencia | `PaymentControllerTest.referenceIsRequiredForCardAndMustBeUnique` |
| Restricciones directamente en PostgreSQL (duplicados, traslapes, montos, fechas invertidas) | La base de datos rechaza el registro | `DatabaseConstraintsTest` |

### 4.2 Consultas sin resultados

| Escenario | Prueba |
|---|---|
| Búsqueda de clientes sin coincidencias, incluso con comodines SQL (`%`) | `ClientControllerTest.searchWithoutResultsShowsFriendlyMessage` |
| Búsqueda de usuarios sin coincidencias | `UserControllerTest.listShowsUsersAndSearchWithoutResults` |
| Membresías sin coincidencias | `MembershipControllerTest.filtersListByComputedStatus` |
| Pagos fuera del rango de fechas | `PaymentControllerTest.historyFiltersByClientDateRangeAndMethodWithTotal` |
| Ninguna membresía con saldo pendiente | `PaymentControllerTest.pickerListsOnlyMembershipsWithPendingBalance` |
| Lista de planes vacía; filtro de estado sin planes | `PlanControllerTest.emptyListAndMissingPlan`, `adminUpdatesAndTogglesPlan` |
| Dashboard con la base vacía (todos los indicadores en 0 y mensajes de lista vacía) | `DashboardServiceTest.emptyDatabaseShowsZeros`, `DashboardControllerTest.showsEmptyStatesWithoutData` |

### 4.3 Manejo de errores

| Escenario | Comportamiento esperado | Prueba |
|---|---|---|
| Registro inexistente (cliente, usuario, plan, membresía) | Página 404 propia, sin detalles técnicos | `ClientControllerTest.nonExistentClientShowsNotFound`, `UserControllerTest.editingNonExistentUserShowsNotFoundPage`, `PlanControllerTest.emptyListAndMissingPlan`, `MembershipControllerTest.notFoundCases`, `PaymentControllerTest.missingMembershipReturnsNotFound` |
| Acceso sin iniciar sesión | Redirección al login | `SecurityAccessTest.anonymousUserIsRedirectedToLogin` |
| EMPLOYEE en gestión de usuarios, edición de planes o cancelación de membresías | 403 y sin cambios en los datos | `SecurityAccessTest.employeeCannotAccessUserManagement`, `PlanControllerTest.employeeCanOnlyViewPlans`, `MembershipControllerTest.employeeCannotCancel` |
| Formulario sin token CSRF | 403 | `SecurityAccessTest.postWithoutCsrfTokenIsRejected` |
| Credenciales incorrectas, usuario inexistente o desactivado | Mismo mensaje genérico (no revela cuál falló) | `SecurityAccessTest` |
| Filtros con fechas mal escritas, rango invertido o método inexistente | Mensaje en la página, no error 400 | `PaymentControllerTest.invalidFiltersShowMessagesInsteadOfErrors` |
| Redirección tras un error con un encabezado `Referer` de otro sitio, mal formado o ausente | Solo se usa la ruta propia; nunca se redirige a otro host | `GlobalExceptionHandlerTest` |
| Violación de una restricción de la base de datos (p. ej. dos registros simultáneos) | Mensaje genérico, sin detalles internos de PostgreSQL | `GlobalExceptionHandlerTest.integrityViolationRedirectsBackWithGenericMessage` |
| Acción no permitida por una regla (desactivarse a sí mismo, cancelar con pagos o vencida) | Regreso a la página con un mensaje | `UserControllerTest.adminCannotDeactivateThemselves`, `PaymentControllerTest.cancelledMembershipCannotReceivePaymentsAndPaidMembershipCannotBeCancelled`, `MembershipControllerTest.cannotCancelExpiredMembership` |

### 4.4 Situaciones límite

| Escenario | Prueba |
|---|---|
| Membresía que vence hoy, en 5 días (próxima a vencer) y en 6 días (activa); que inicia hoy o mañana | `MembershipStatusCalculatorTest` (fecha fija) y `MembershipControllerTest.filtersListByComputedStatus` (en SQL) |
| Fecha de fin inclusiva al cruzar febrero, en año bisiesto, al cambiar de año y en planes de 1 y 365 días | `MembershipStatusCalculatorTest.endDateIsInclusive` |
| Fecha de inicio exactamente en los límites permitidos (30 días atrás / 90 adelante) | `MembershipServiceTest.rejectsStartDateOutsideAllowedRange` |
| Renovación consecutiva (el día siguiente al vencimiento sí se permite) | `MembershipControllerTest.allowsConsecutiveRenewal` |
| Pago por el saldo exacto (se permite) y por un centavo más (se rechaza) | `PaymentServiceTest.acceptsExactRemainingBalance`, `rejectsAmountAboveBalance` |
| Último administrador activo (no se puede desactivar ni degradar) | `UserServiceTest` |
| Paginación con página negativa o fuera de rango | `ClientControllerTest.paginatesTenClientsPerPage` |
| Registro a las 23:30 en El Salvador (05:30 UTC del día siguiente): la fecha debe ser la local | `ClientServiceTest.createNormalizesDataAndUsesLocalRegistrationDate`, `TimestampTimezoneTest` |

## 5. Limitaciones

- **Concurrencia:** el bloqueo de la membresía al registrar pagos (`SELECT … FOR UPDATE`) y la restricción `EXCLUDE` contra traslapes protegen frente a operaciones simultáneas, pero **no hay una prueba automatizada con solicitudes concurrentes**.
- **Carga:** no se midió el comportamiento con varios usuarios simultáneos.
- **Interfaz:** la revisión en el navegador (formularios, validación en el cliente, diseño) se hizo manualmente durante el desarrollo; no hay pruebas automatizadas de interfaz.
- **Energía:** todas las mediciones se tomaron en batería con plan de ahorro de energía (ver 2.5).
