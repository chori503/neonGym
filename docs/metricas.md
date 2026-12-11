# Estrategia de validación y métricas

Este documento describe **cómo** se validó la aplicación Neon Gym y presenta los **resultados obtenidos al ejecutar** las pruebas. Ningún valor está escrito a mano: todos provienen de los reportes que generan las herramientas, y se pueden volver a obtener con un solo comando.

```cmd
iniciar-db.cmd
medir-metricas.cmd
```

El script (`scripts/medir-metricas.ps1`) genera `target/metricas/resumen.md`. La copia íntegra de la ejecución que se reporta aquí está en [`resultados/resumen-2026-12-09.md`](resultados/resumen-2026-12-09.md), junto con los datos en CSV ([pruebas](resultados/pruebas-2026-12-09.csv), [tiempos de respuesta](resultados/tiempos-respuesta-2026-12-09.csv), [tiempo de inicio](resultados/inicio-2026-12-09.csv)). La ejecución anterior, usada como comparación en la sección 2.5, está en [`resultados/resumen-2026-12-08.md`](resultados/resumen-2026-12-08.md).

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

## 2. Resultados (ejecución del 09/12/2026, código final)

**Entorno:** AMD Ryzen 7 4800H (16 hilos), 15.4 GB de RAM, Windows 11 Home, OpenJDK 21.0.12.1, Docker 29.6.1. Equipo **conectado a la corriente, plan de energía "Alto rendimiento"**.

### 2.1 Pruebas automatizadas

| Indicador | Valor |
|---|---:|
| Pruebas ejecutadas | 157 |
| Exitosas | 157 |
| Fallidas / con error / omitidas | 0 / 0 / 0 |
| **Porcentaje de éxito** | **100.00 %** |
| Tiempo de las pruebas (suma de las 20 clases) | 27.6 s |
| Tiempo total de `mvnw clean verify` | 42.2 s |

Las 157 pruebas son 81 unitarias (sin base de datos) y 76 de integración (PostgreSQL real). El detalle por clase está en [`resultados/pruebas-2026-12-09.csv`](resultados/pruebas-2026-12-09.csv). La primera clase de integración que se ejecuta absorbe el arranque del contenedor de PostgreSQL y del contexto de Spring, que luego reutilizan las demás.

### 2.2 Cobertura de código

| Métrica | Cubiertas / total | Cobertura |
|---|---:|---:|
| Líneas | 1049 / 1089 | **96.3 %** |
| Ramas (if/switch) | 246 / 283 | **86.9 %** |
| Instrucciones | 4929 / 5102 | 96.6 % |

| Paquete | Líneas | Ramas |
|---|---:|---:|
| com.neongym | 33.3 % | n/a |
| com.neongym.config | 100.0 % | n/a |
| com.neongym.controller | 89.8 % | 76.8 % |
| com.neongym.controller.support | 100.0 % | 100.0 % |
| com.neongym.dto | 98.1 % | 85.4 % |
| com.neongym.entity | 98.9 % | 85.7 % |
| com.neongym.exception | 100.0 % | 85.7 % |
| com.neongym.repository | 100.0 % | 77.8 % |
| com.neongym.security | 100.0 % | 75.0 % |
| com.neongym.service | 98.2 % | 94.4 % |
| com.neongym.validation | 97.3 % | 83.3 % |

El paquete raíz (`com.neongym`, 33.3 %) contiene solo el método `main`, que las pruebas no ejecutan porque arrancan la aplicación por su cuenta. La cobertura del paquete `exception` subió de 42.9 % a 85.7 % de ramas al agregar `GlobalExceptionHandlerTest`, después de que la ejecución del 08/12 mostrara que la protección contra redirecciones abiertas no estaba probada.

### 2.3 Tiempos de respuesta

100 muestras por operación, secuenciales, un usuario, con 1 120 clientes, 1 000 membresías y 1 500 pagos. Objetivo de referencia fijado antes de medir: **p95 < 500 ms**.

| Operación | Endpoint | Mín (ms) | Promedio (ms) | p50 (ms) | p95 (ms) | Máx (ms) | p95 < 500 ms |
|---|---|---:|---:|---:|---:|---:|:---:|
| Dashboard (indicadores) | `GET /` | 55.1 | 63.9 | 62.5 | 74.0 | 85.7 | Sí |
| Listado de clientes (página 1) | `GET /clients` | 16.6 | 19.3 | 18.7 | 23.5 | 29.2 | Sí |
| Búsqueda de clientes por nombre | `GET /clients?q=…` | 18.9 | 21.0 | 20.6 | 24.2 | 34.3 | Sí |
| Búsqueda sin resultados | `GET /clients?q=…` | 9.4 | 10.3 | 10.2 | 11.2 | 13.1 | Sí |
| Ficha del cliente con historial | `GET /clients/{id}` | 19.7 | 22.9 | 22.6 | 25.8 | 28.2 | Sí |
| Membresías filtradas por estado | `GET /memberships?status=expiring_soon` | 20.8 | 23.7 | 23.5 | 27.2 | 31.4 | Sí |
| Pagos por rango de fechas (30 días) | `GET /payments?from…&to…` | 25.4 | 28.5 | 28.2 | 31.5 | 37.4 | Sí |
| Registro de cliente | `POST /clients` | 7.1 | 8.6 | 8.5 | 10.0 | 11.3 | Sí |
| Asignación de membresía | `POST /memberships` | 13.5 | 16.2 | 16.2 | 17.9 | 18.9 | Sí |
| Registro de pago | `POST /payments` | 16.0 | 18.3 | 18.0 | 20.7 | 22.6 | Sí |
| Registro de cliente con datos inválidos | `POST /clients` | 4.0 | 4.9 | 4.8 | 5.6 | 8.8 | Sí |
| Consulta de registro inexistente | `GET /clients/999999999` | 5.2 | 6.4 | 6.4 | 7.1 | 8.1 | Sí |

Las 12 operaciones cumplen el objetivo con amplio margen. La más lenta es el dashboard (p95 = 74.0 ms), porque en cada visita ejecuta más de diez consultas (conteos por estado, sumas de pagos, saldo pendiente y las dos listas). Los registros (`POST`) miden el procesamiento y la redirección, sin cargar la página siguiente.

### 2.4 Tiempo de inicio

| Arranque | Spring (s) | Proceso JVM (s) |
|---:|---:|---:|
| 1 | 7.545 | 8.137 |
| 2 | 9.453 | 10.027 |
| 3 | 7.808 | 8.437 |
| 4 | 7.487 | 8.085 |
| 5 | 7.758 | 8.353 |
| **Promedio** | **8.010** | **8.608** |
| Mínimo / máximo | 7.487 / 9.453 | 8.085 / 10.027 |

Con el esquema ya migrado (Flyway solo valida las 6 migraciones).

### 2.5 Efecto de las condiciones de energía

La ejecución anterior (08/12/2026, [`resumen-2026-12-08.md`](resultados/resumen-2026-12-08.md)) se hizo en el mismo equipo pero **con batería y el plan "Ahorro de energía"**. En ese momento el arranque de ≈ 20 s parecía excesivo; el registro mostraba que todas las fases eran proporcionalmente lentas, lo que apuntaba al entorno y no al código. La repetición con el equipo conectado lo confirma:

| Medida | 08/12 · batería, "Ahorro de energía" | 09/12 · corriente, "Alto rendimiento" | Cambio |
|---|---:|---:|---:|
| Tiempo de inicio (promedio, Spring) | 20.147 s | 8.010 s | −60 % |
| `mvnw clean verify` | 106.7 s | 42.2 s | −60 % |
| Dashboard, p95 | 175.4 ms | 74.0 ms | −58 % |
| Listado de clientes, p95 | 61.8 ms | 23.5 ms | −62 % |
| Pagos por rango de fechas, p95 | 119.9 ms | 31.5 ms | −74 % |
| Registro de pago, p95 | 46.0 ms | 20.7 ms | −55 % |

La comparación no es completamente controlada: la ejecución del 08/12 tenía 148 pruebas (la del 09/12 incluye las 9 de `GlobalExceptionHandlerTest`) y no se aisló ningún otro factor del sistema. Aun así, el código de la aplicación medido era el mismo, y la reducción del 55–74 % en todas las medidas es consistente con la limitación del procesador en modo de ahorro. En ambas condiciones se cumple el objetivo p95 < 500 ms. **Conclusión práctica: las métricas de rendimiento deben tomarse con el equipo conectado y anotando el plan de energía**, que el script ahora registra automáticamente.

Otras condiciones de la medición:

- Los tiempos de respuesta corresponden a **un solo usuario con solicitudes secuenciales**; no son una prueba de carga ni de concurrencia.
- La aplicación y PostgreSQL (en Docker Desktop) se ejecutaron en el mismo equipo; no hay latencia de red real.
- Hubo además una ejecución intermedia el 08/12, interrumpida porque el sistema se quedó sin memoria disponible; no se usa en este documento salvo como evidencia ([`pruebas-ejecucion-incompleta-2026-12-08.csv`](resultados/pruebas-ejecucion-incompleta-2026-12-08.csv)).

### 2.6 Cambios posteriores a la ejecución reportada

Después de la medición del 09/12/2026 se agregaron:

- la **anulación de pagos** (migración V7 y 9 pruebas): `mvnw verify` → 166/166;
- la **validación estricta de formularios** (migración V8 con tipo de documento y formatos, filtros de entrada en el navegador y `FormValidationTest` con 98 casos, más pruebas de restricciones en PostgreSQL): `mvnw verify` → 277/277;
- el **modelo de pago único con matrícula** (migración V9, pantalla Configuración, `SettingsControllerTest` y pruebas de pagos reescritas): `mvnw verify` → **287 pruebas, 287 superadas, 0 fallidas**.

No se repitió todavía `medir-metricas.cmd`, por lo que la cobertura y los tiempos de este documento corresponden al código anterior a esos cambios. Para actualizarlos basta con volver a ejecutar el script.

## 3. Calidad de las pruebas

Que todas las pruebas pasen solo es significativo si las pruebas detectan errores. Además de la cobertura, se hicieron **pruebas de mutación manuales**: se introdujo un defecto a propósito, se confirmó que alguna prueba fallaba y se restauró el código.

| Defecto introducido | Prueba que lo detectó |
|---|---|
| Filtro SQL de "Activa" con `>=` en lugar de `>` (una membresía que vence en 5 días aparecía como activa) | `MembershipControllerTest.filtersListByComputedStatus` |
| Regla de sobrepago relajada ($1.00 de tolerancia) — *modelo anterior de abonos, reemplazado el 11/12/2026* | Las pruebas de sobrepago de ese modelo (ya retiradas junto con la regla) |
| Sin la corrección de zona horaria (fechas leídas en UTC) | `TimestampTimezoneTest` |
| Matrícula cobrada en todos los pagos (sin verificar si el cliente ya la pagó) | `PaymentControllerTest.laterMembershipsChargeOnlyTheirPrice` y `PaymentServiceTest.laterPaymentsDoNotChargeEnrollmentAgain` |
| Pagos anulados contados en el saldo de la membresía (sin `p.voided = false`) — *realizada con el modelo anterior* | Las pruebas de anulación de ese momento; hoy la cubren `PaymentControllerTest.voidingThePaymentAlsoVoidsItsEnrollmentAndAllowsPayingAgain` y `membershipWhosePaymentWasVoidedCanBeCancelled` |

Durante la revisión también se encontraron y corrigieron dos aserciones que siempre se cumplían (ver "Problemas encontrados" en el README).

## 4. Matriz de escenarios validados

Cada fila está cubierta por pruebas automatizadas, todas superadas en la ejecución reportada (157 de 157).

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
| Pago sin fecha o sin método, con fecha futura o de más de 30 días atrás (el monto no se escribe: lo calcula el sistema) | Rechazado | `PaymentControllerTest.rejectsMissingDataAndInvalidDates` |
| Segundo pago de una membresía ya pagada; pago de membresía cancelada o sin costo | Rechazado | `PaymentControllerTest.membershipCannotBePaidTwice`, `PaymentServiceTest` |
| Segunda matrícula para el mismo cliente; pago con un cliente distinto al de la membresía (directamente en PostgreSQL) | La base de datos lo rechaza | `DatabaseConstraintsTest.onlyOneValidEnrollmentPerClientAndItMayShareTheReference`, `paymentClientMustBeTheMembershipClient` |
| Matrícula negativa, con 3 decimales, mayor a $9,999.99 o no numérica | Rechazada | `SettingsControllerTest.rejectsInvalidFees` |
| Tarjeta o transferencia sin referencia; referencia repetida | Error en el campo referencia | `PaymentControllerTest.referenceIsRequiredForCardAndUniqueAmongMembershipPayments` |
| Anulación sin motivo, con motivo de menos de 5 caracteres o de un pago ya anulado | Rechazada | `PaymentControllerTest.voidRequiresReasonAndOnlyAdmin`, `PaymentServiceTest.enrollmentCannotBeVoidedDirectlyNorTwiceNorWithoutReason` |
| Pago marcado como anulado sin fecha, usuario o motivo (directamente en PostgreSQL) | La base de datos lo rechaza | `DatabaseConstraintsTest.voidedPaymentRequiresDateUserAndReason` |
| Restricciones directamente en PostgreSQL (duplicados, traslapes, montos, fechas invertidas) | La base de datos rechaza el registro | `DatabaseConstraintsTest` |

| Letras o símbolos en teléfono, DUI con letras, nombres con números, tabuladores o símbolos, correos mal formados, pasaportes con guiones, `<script>` en textos libres, referencias con símbolos al inicio o al final | Rechazados por el servidor (y no se pueden escribir en el navegador) | `FormValidationTest` (98 casos) |
| Teléfono o documento con formato incorrecto insertado directamente en PostgreSQL | La base de datos lo rechaza | `DatabaseConstraintsTest.rejectsMalformedPhoneAndDocumentFormats` |

### 4.2 Consultas sin resultados

| Escenario | Prueba |
|---|---|
| Búsqueda de clientes sin coincidencias, incluso con comodines SQL (`%`) | `ClientControllerTest.searchWithoutResultsShowsFriendlyMessage` |
| Búsqueda de usuarios sin coincidencias | `UserControllerTest.listShowsUsersAndSearchWithoutResults` |
| Membresías sin coincidencias | `MembershipControllerTest.filtersListByComputedStatus` |
| Pagos fuera del rango de fechas | `PaymentControllerTest.historyFiltersByClientDateMethodAndConceptWithTotal` |
| Ninguna membresía pendiente de pago | `PaymentControllerTest.pickerListsOnlyUnpaidMemberships` |
| Lista de planes vacía; filtro de estado sin planes | `PlanControllerTest.emptyListAndMissingPlan`, `adminUpdatesAndTogglesPlan` |
| Dashboard con la base vacía (todos los indicadores en 0 y mensajes de lista vacía) | `DashboardServiceTest.emptyDatabaseShowsZeros`, `DashboardControllerTest.showsEmptyStatesWithoutData` |

### 4.3 Manejo de errores

| Escenario | Comportamiento esperado | Prueba |
|---|---|---|
| Registro inexistente (cliente, usuario, plan, membresía) | Página 404 propia, sin detalles técnicos | `ClientControllerTest.nonExistentClientShowsNotFound`, `UserControllerTest.editingNonExistentUserShowsNotFoundPage`, `PlanControllerTest.emptyListAndMissingPlan`, `MembershipControllerTest.notFoundCases`, `PaymentControllerTest.missingMembershipReturnsNotFound` |
| Acceso sin iniciar sesión | Redirección al login | `SecurityAccessTest.anonymousUserIsRedirectedToLogin` |
| EMPLOYEE en gestión de usuarios, edición de planes, cancelación de membresías o anulación de pagos | 403 y sin cambios en los datos | `SecurityAccessTest.employeeCannotAccessUserManagement`, `PlanControllerTest.employeeCanOnlyViewPlans`, `MembershipControllerTest.employeeCannotCancel`, `PaymentControllerTest.voidRequiresReasonAndOnlyAdmin`, `SettingsControllerTest.employeeCannotAccessSettings` |
| Formulario sin token CSRF | 403 | `SecurityAccessTest.postWithoutCsrfTokenIsRejected` |
| Credenciales incorrectas, usuario inexistente o desactivado | Mismo mensaje genérico (no revela cuál falló) | `SecurityAccessTest` |
| Filtros con fechas mal escritas, rango invertido o método inexistente | Mensaje en la página, no error 400 | `PaymentControllerTest.invalidFiltersShowMessagesInsteadOfErrors` |
| Redirección tras un error con un encabezado `Referer` de otro sitio, mal formado o ausente | Solo se usa la ruta propia; nunca se redirige a otro host | `GlobalExceptionHandlerTest` |
| Violación de una restricción de la base de datos (p. ej. dos registros simultáneos) | Mensaje genérico, sin detalles internos de PostgreSQL | `GlobalExceptionHandlerTest.integrityViolationRedirectsBackWithGenericMessage` |
| Acción no permitida por una regla (desactivarse a sí mismo, cancelar con pagos o vencida) | Regreso a la página con un mensaje | `UserControllerTest.adminCannotDeactivateThemselves`, `PaymentControllerTest.cancelledMembershipCannotBePaidAndPaidMembershipCannotBeCancelled`, `MembershipControllerTest.cannotCancelExpiredMembership` |

### 4.4 Situaciones límite

| Escenario | Prueba |
|---|---|
| Membresía que vence hoy, en 5 días (próxima a vencer) y en 6 días (activa); que inicia hoy o mañana | `MembershipStatusCalculatorTest` (fecha fija) y `MembershipControllerTest.filtersListByComputedStatus` (en SQL) |
| Fecha de fin inclusiva al cruzar febrero, en año bisiesto, al cambiar de año y en planes de 1 y 365 días | `MembershipStatusCalculatorTest.endDateIsInclusive` |
| Fecha de inicio exactamente en los límites permitidos (30 días atrás / 90 adelante) | `MembershipServiceTest.rejectsStartDateOutsideAllowedRange` |
| Renovación consecutiva (el día siguiente al vencimiento sí se permite) | `MembershipControllerTest.allowsConsecutiveRenewal` |
| Primer pago del cliente (cobra membresía + matrícula) frente a pagos posteriores (solo membresía); matrícula en $0.00 (no se cobra) | `PaymentServiceTest.firstPaymentChargesFullPriceAndEnrollment`, `laterPaymentsDoNotChargeEnrollmentAgain`, `zeroEnrollmentFeeIsNotCharged` |
| Membresía con un pago parcial del modelo anterior (debe anularse antes de cobrar el precio completo) | `PaymentControllerTest.legacyPartialPaymentMustBeVoidedBeforePayingInFull` |
| Reutilizar la referencia de un pago anulado (se permite) y repetirla entre dos pagos válidos (se rechaza) | `DatabaseConstraintsTest.referenceOfVoidedPaymentCanBeReused`, `PaymentControllerTest.voidingThePaymentAlsoVoidsItsEnrollmentAndAllowsPayingAgain` |
| Pagos anulados excluidos de ingresos, saldo pendiente y últimos pagos del dashboard | `DashboardServiceTest.computesEveryIndicatorFromTheDatabase`, `PaymentControllerTest.historyExcludesVoidedByDefaultAndCanShowThem` |
| Último administrador activo (no se puede desactivar ni degradar) | `UserServiceTest` |
| Paginación con página negativa o fuera de rango | `ClientControllerTest.paginatesTenClientsPerPage` |
| Registro a las 23:30 en El Salvador (05:30 UTC del día siguiente): la fecha debe ser la local | `ClientServiceTest.createNormalizesDataAndUsesLocalRegistrationDate`, `TimestampTimezoneTest` |

## 5. Limitaciones

- **Concurrencia:** el bloqueo de la membresía al registrar pagos (`SELECT … FOR UPDATE`) y la restricción `EXCLUDE` contra traslapes protegen frente a operaciones simultáneas, pero **no hay una prueba automatizada con solicitudes concurrentes**.
- **Carga:** no se midió el comportamiento con varios usuarios simultáneos.
- **Interfaz:** la revisión en el navegador (formularios, validación en el cliente, diseño) se hizo manualmente durante el desarrollo; no hay pruebas automatizadas de interfaz.
- **Energía y hardware:** los tiempos dependen fuertemente del estado de energía del equipo (ver 2.5); los resultados son válidos para el equipo y las condiciones registrados.
