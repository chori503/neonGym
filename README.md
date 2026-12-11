# Neon Gym — Sistema de Control de Membresías

Aplicación web para administrar los clientes, planes de membresía, membresías y pagos del gimnasio **Neon Gym**.

Proyecto de investigación de la asignatura **Inteligencia Artificial** (Universidad Salvadoreña Alberto Masferrer), desarrollado con apoyo de Claude Code como herramienta de IA para generación de código, análisis, corrección de errores y pruebas.

> **Estado:** las 8 etapas del plan están completas. Validación del 09/12/2026 (obtenida al ejecutar, no estimada): **157/157 pruebas superadas (100 %)**, **96.3 % de cobertura de líneas**, las 12 operaciones principales con **p95 < 75 ms** y **arranque en 8.0 s**. Detalle en **[docs/metricas.md](docs/metricas.md)**. Después se agregaron la anulación de pagos, la validación estricta de formularios y el modelo de pago único con matrícula (287/287 pruebas superadas en `mvnw verify`; ver docs/metricas.md, sección 2.6).

**Contenido:** [Tecnologías](#tecnologías) · [Arquitectura](#arquitectura) · [Requisitos](#requisitos-previos) · [Configuración](#configuración-del-entorno) · [PostgreSQL](#iniciar-y-detener-postgresql) · [Flyway](#migraciones-flyway) · [Iniciar la aplicación](#iniciar-la-aplicación) · [Funcionalidades](#funcionalidades-implementadas) · [Pruebas](#pruebas) · [Métricas](#métricas-de-validación) · [Decisiones técnicas](#decisiones-técnicas) · [Problemas encontrados](#problemas-encontrados-durante-el-desarrollo) · [Limitaciones](#limitaciones-conocidas)

---

## Tecnologías

| Capa | Tecnología |
|---|---|
| Lenguaje | Java 21 |
| Framework | Spring Boot 3.5 (Web, Data JPA, Validation, Security) |
| Vistas | Thymeleaf + Bootstrap 5 (servido localmente vía WebJars) |
| Base de datos | PostgreSQL 16 (Docker Compose) |
| Migraciones | Flyway |
| Build | Maven (Maven Wrapper incluido) |
| Pruebas | JUnit 5, Spring Boot Test, Testcontainers, JaCoCo |

## Arquitectura

Monolito por capas con renderizado en servidor:

```
Navegador → Spring Security → controller → service → repository → entity ↔ PostgreSQL
```

- `controller`: recibe DTOs validados y prepara vistas; sin lógica de negocio.
- `service`: reglas de negocio y transacciones.
- `repository`: Spring Data JPA (consultas parametrizadas).
- `entity`, `dto`, `config`, `exception`, `validation`: según su nombre.

### Estructura del proyecto

```
neonGym/
├── docker-compose.yml, .env.example     PostgreSQL 16 (las credenciales reales van en .env, ignorado por Git)
├── iniciar-db.cmd, detener-db.cmd       Iniciar / detener la base de datos en Windows
├── medir-metricas.cmd                   Obtener las métricas de validación (scripts/medir-metricas.ps1)
├── mvnw.cmd, pom.xml                    Maven Wrapper y dependencias
├── docs/                                Métricas, estrategia de validación y resultados medidos
└── src/
    ├── main/java/com/neongym/
    │   ├── config/        Seguridad, reloj (zona horaria), propiedades de negocio
    │   ├── controller/    Un controlador por módulo (+ support/ para paginación)
    │   ├── service/       Reglas de negocio (clientes, planes, membresías, pagos, dashboard, usuarios)
    │   ├── repository/    Repositorios JPA y filtros (Specifications)
    │   ├── entity/        Entidades y enums (Role, MembershipStatus, PaymentMethod, PaymentStatus)
    │   ├── dto/           Formularios (*Form), vistas (*View, *Summary) y filtros
    │   ├── exception/     Excepciones de negocio y manejador global
    │   ├── validation/    Validaciones propias (@ValidDocument, @FieldsMatch)
    │   └── security/      Carga de usuarios para Spring Security
    ├── main/resources/
    │   ├── db/migration/  Migraciones Flyway obligatorias (V1–V6)
    │   ├── db/demo/       Datos ficticios opcionales (V100, perfil demo)
    │   ├── templates/     Vistas Thymeleaf (layout, fragmentos y una carpeta por módulo)
    │   └── static/        CSS y JavaScript propios
    └── test/java/com/neongym/   Pruebas unitarias, de integración y de rendimiento
```

## Requisitos previos

- **JDK 21** (variable `JAVA_HOME` apuntando al JDK).
- **Docker Desktop** en ejecución (para la base de datos y para las pruebas).
- No es necesario instalar Maven: se usa `mvnw.cmd`.

## Configuración del entorno

1. Copiar `.env.example` como `.env` y cambiar la contraseña (el script `iniciar-db.cmd` lo copia automáticamente si no existe).
2. La aplicación lee el mismo `.env` (`spring.config.import`), por lo que la base de datos y la aplicación comparten credenciales sin escribirlas en el código.

Variables:

| Variable | Uso | Valor por defecto |
|---|---|---|
| `POSTGRES_DB` | Nombre de la base de datos | `neongym` |
| `POSTGRES_USER` | Usuario de PostgreSQL | `neongym` |
| `POSTGRES_PASSWORD` | Contraseña de PostgreSQL | *(sin valor)* |
| `POSTGRES_PORT` | Puerto publicado | `5432` |
| `DB_HOST` | Host de la BD (solo la app) | `localhost` |
| `SERVER_PORT` | Puerto de la aplicación | `8080` |

## Iniciar y detener PostgreSQL

**Iniciar:** doble clic en `iniciar-db.cmd` (o ejecutarlo desde CMD). El script:
1. Verifica que Docker esté instalado y que Docker Desktop esté en ejecución.
2. Crea `.env` desde `.env.example` si no existe.
3. Ejecuta `docker compose up -d`.
4. Espera a que el healthcheck de PostgreSQL indique `healthy` (máx. ~60 s).
5. Informa el resultado y cómo detener la base de datos.

**Detener:** doble clic en `detener-db.cmd`. Ejecuta `docker compose down` **sin** `-v`: los datos se conservan en el volumen `neongym-pgdata`.

Para borrar todos los datos (irreversible): `docker compose down -v`.

Ambos scripts aceptan `--no-pause` para usarlos desde otra consola o script.

## Migraciones (Flyway)

El esquema se administra **exclusivamente** con Flyway (`src/main/resources/db/migration`). Hibernate usa `ddl-auto=validate`: solo comprueba que las entidades coincidan con las tablas.

- Las migraciones se aplican **automáticamente al iniciar la aplicación**.
- Una migración ya aplicada nunca se edita; los cambios se hacen con una nueva versión `V{n}__descripcion.sql`.
- Para ver el estado: `docker exec neongym-postgres psql -U neongym -d neongym -c "select version, description, success from flyway_schema_history"`.

| Versión | Contenido |
|---|---|
| V1 | Tabla `users` (roles ADMIN/EMPLOYEE) |
| V2 | Tabla `clients` (documento y correo únicos) |
| V3 | Tabla `membership_plans` |
| V4 | Tabla `memberships` (restricción que impide membresías traslapadas por cliente) |
| V5 | Tabla `payments` (monto > 0, referencia única) |
| V6 | Usuario administrador inicial (ver credenciales de prueba) |
| V7 | Anulación de pagos (fecha, usuario y motivo; referencia única solo entre pagos válidos) |
| V8 | Tipo de documento del cliente (DUI, pasaporte, carné de residente) y formatos estrictos de documento y teléfono |
| V9 | Un solo pago por membresía, matrícula única por cliente (concepto del pago), configuración (`app_settings`, matrícula $3.00) y plan Mensual de $25.00 |
| V100 *(opcional, `db/demo`)* | Datos **ficticios** de demostración; solo con el perfil `demo` |

## Iniciar la aplicación

```cmd
iniciar-db.cmd
mvnw.cmd spring-boot:run
```

Abrir <http://localhost:8080>.

### Datos de demostración (opcional)

Para presentar el sistema con datos ya cargados, iniciar con el perfil `demo`:

```cmd
mvnw.cmd spring-boot:run -Dspring-boot.run.profiles=demo
```

Flyway aplica además `db/demo/V100__demo_data.sql`: 5 planes, 14 clientes **ficticios** (DUI `9000000x-x` con dígito verificador válido, correos `@example.com`), membresías en todos los estados, pagos completos con su matrícula, membresías pendientes de pago y un usuario EMPLOYEE. Las fechas son relativas al día en que se aplica. Después se puede volver a iniciar sin el perfil (`spring.flyway.ignore-migration-patterns: "*:missing"`); para quitar los datos hay que recrear la base (`docker compose down -v`, borra **todo**).

### Credenciales de prueba

La migración V6 crea un administrador inicial para el primer ingreso:

| Usuario | Contraseña | Rol |
|---|---|---|
| `admin` | `Admin123!` | ADMIN |
| `empleado` | `Empleado123!` | EMPLOYEE *(solo con el perfil `demo`)* |

> Son credenciales **solo para pruebas y demostración**. Cambie la contraseña desde *Usuarios → Editar → Restablecer contraseña* si la aplicación se usa fuera del entorno local.

## Funcionalidades implementadas

### Dashboard (etapa 7)

Indicadores calculados en cada visita con consultas a PostgreSQL (ningún valor estático):

| Indicador | Cálculo |
|---|---|
| Clientes registrados | total de clientes (y cuántos están activos) |
| Membresías activas | vigentes que vencen después de hoy + 5 días (y cuántas están programadas) |
| Próximas a vencer | vigentes que vencen entre hoy y hoy + 5 días |
| Membresías vencidas | no canceladas con fecha de fin anterior a hoy |
| Ingresos registrados | suma de todos los pagos (y los del mes en curso) |
| Saldo pendiente por cobrar | precio de las membresías no canceladas que aún no se han pagado |
| Ingresos por matrícula | incluidos en "Ingresos registrados", con su desglose |

Además lista las 5 membresías que vencen antes (con acceso directo a **Renovar**) y los 5 últimos pagos. Cada tarjeta enlaza al listado filtrado correspondiente. El diseño sigue la convención de tarjetas de indicadores: el número en color de texto y el color de estado solo como acento con ícono y etiqueta.

### Autenticación y usuarios (etapa 2)

- Inicio y cierre de sesión con formulario propio; sesión HTTP (expira a los 30 min de inactividad) y cambio del id de sesión al iniciar sesión.
- Contraseñas almacenadas con **BCrypt**; política mínima: 8 caracteres con al menos una letra y un número.
- Protección **CSRF** en todos los formularios.
- Mensaje de error genérico al fallar el inicio de sesión (no revela si el usuario existe o está desactivado).
- Usuario sin distinción de mayúsculas (se guarda en minúsculas).
- Gestión de usuarios (solo **ADMIN**): listar, buscar, crear, editar nombre y rol, restablecer contraseña, activar/desactivar.
- Reglas: un usuario no puede desactivarse a sí mismo ni quitarse su rol de administrador, y siempre debe quedar al menos un administrador activo.
- Páginas de error propias (403, 404, 4xx, 5xx) sin detalles técnicos.

### Clientes (etapa 3)

- Registro, consulta, edición y activación/desactivación de clientes (ADMIN y EMPLOYEE).
- Búsqueda por nombre, apellido, nombre completo (en cualquier orden) o documento, con filtro por estado y paginación de 10 en 10.
- Los comodines de SQL (`%`, `_`) escritos en la búsqueda se tratan como texto literal.
- Validaciones: ver [Validación de formularios](#validación-de-formularios).
- Sin documentos ni correos duplicados (en el servicio y con índices únicos en PostgreSQL).
- La fecha de registro se asigna automáticamente con la fecha local del gimnasio y no se modifica al editar.
- La ficha del cliente muestra su historial de membresías y de pagos.

### Planes de membresía (etapa 4)

- Crear, consultar, actualizar y activar/desactivar planes (nombre, descripción, duración en días y precio).
- Validaciones: nombre obligatorio y único (sin distinguir mayúsculas), duración de 1 a 3650 días, precio de $0.00 a $99,999.99 con máximo 2 decimales.
- Los valores no numéricos muestran mensajes comprensibles (`messages.properties`) en lugar del error técnico de conversión.
- Un plan desactivado no podrá asignarse a nuevas membresías; las ya asignadas no cambian. Cambiar el precio tampoco afecta a las membresías existentes, que guardan su propio precio aplicado.
- EMPLOYEE solo consulta el listado: los botones de gestión no se muestran y las rutas de modificación responden 403.

### Membresías (etapa 5)

- Asignación de un plan a un cliente en dos pasos: elegir un cliente **activo** y luego el plan **activo** y la fecha de inicio.
- **Fecha de vencimiento inclusiva** calculada por el sistema: `fin = inicio + duración − 1` (vista previa en el formulario).
- El **precio aplicado** se copia del plan al asignar; cambios posteriores del plan no lo alteran.
- **Estado calculado** con la fecha actual (zona `America/El_Salvador`):

  | Estado | Condición |
  |---|---|
  | Programada | inicia después de hoy |
  | Activa | vigente y vence después de hoy + 5 días |
  | Próxima a vencer | vigente y vence entre hoy y hoy + 5 días |
  | Vencida | la fecha de fin ya pasó |
  | Cancelada | anulada por un administrador |

- Reglas: sin **traslapes** con otra membresía no cancelada del cliente (validado en el servicio y por la restricción `EXCLUDE` de PostgreSQL), fecha de inicio entre 30 días atrás y 90 días adelante (configurable en `application.yml`).
- Sugerencia de **renovación sin cortes**: si el cliente tiene una membresía vigente, la fecha propuesta es el día siguiente a su vencimiento.
- Listado con búsqueda por cliente/documento, filtro por estado y paginación.
- **Cancelación** solo para ADMIN, solo de membresías vigentes o programadas y **sin pagos registrados**.

### Pagos y matrícula

- **Un solo pago por membresía, por su precio completo** (sin abonos). El monto no se escribe: lo calcula el sistema a partir del precio aplicado de la membresía, que viene del plan (el plan **Mensual** cuesta **$25.00** y su precio se cambia en *Planes*).
- **Matrícula de $3.00, una sola vez por cliente**, cobrada **junto con su primer pago** de membresía. El formulario muestra el desglose: *Membresía $25.00 + Matrícula $3.00 = Total $28.00*. En el historial quedan dos registros con conceptos distintos (Membresía y Matrícula), con el mismo método y referencia.
- El monto de la matrícula se configura en **Configuración** (solo ADMIN), sin reiniciar la aplicación; se guarda en la base de datos con el usuario y la fecha del último cambio. Con $0.00 no se cobra matrícula.
- La ficha del cliente indica si su matrícula está **pagada** (monto y fecha) o **pendiente** (se cobrará con el primer pago).
- Registro en dos pasos: elegir una membresía **pendiente de pago** y luego indicar fecha, método y referencia.
- Métodos: **Efectivo**, **Tarjeta** y **Transferencia**; la referencia es obligatoria para tarjeta y transferencia.
- Reglas (en el servicio y en PostgreSQL):
  - Una membresía solo puede tener **un pago válido** y un cliente **una matrícula válida** (índices únicos parciales).
  - El cliente del pago debe ser el de la membresía (clave foránea compuesta).
  - Referencia única entre pagos válidos del mismo concepto.
  - Fecha de pago no futura y de máximo 30 días atrás; no se cobran membresías canceladas ni sin costo.
  - Bloqueo de la membresía (`SELECT … FOR UPDATE`) durante el registro.
- **Estado de pago** de cada membresía: Pagada o Pendiente de pago (*Pago parcial* solo puede aparecer en pagos registrados con el modelo anterior de abonos).
- Historial con filtros por **cliente**, **rango de fechas**, **concepto**, **método** y **estado**, con el total filtrado.

#### Anulación de pagos

- Solo **ADMIN**, con **motivo obligatorio** y confirmación; el pago no se borra: queda anulado con fecha, usuario y motivo, y se muestra tachado.
- Al anular el pago de una membresía, **la matrícula cobrada con él también se anula**; la membresía vuelve a quedar pendiente y, al pagarla de nuevo, la matrícula se vuelve a cobrar. La matrícula no se puede anular por separado.
- La referencia de un pago anulado puede volver a usarse.
- Si se anula el pago de una membresía, esta vuelve a poder cancelarse.

### Validación de formularios

Cada campo se valida en **tres niveles**:

1. **Navegador (al escribir):** los caracteres no permitidos **no se pueden escribir ni pegar**, y las máscaras dan formato automáticamente (`app.js`, atributos `data-input` / `data-mask`). Es una ayuda: se puede saltar.
2. **Servidor (regla definitiva):** Bean Validation en los DTOs, con las expresiones de `ValidationPatterns` y validadores propios (`@ValidDocument`, `@FieldsMatch`); los datos se normalizan antes de guardarse.
3. **PostgreSQL:** restricciones `CHECK`, índices únicos y claves foráneas.

| Campo | Regla | Al escribir |
|---|---|---|
| Nombre, apellido, nombre completo de usuario | 2 a 80/120 caracteres; solo letras (con tildes y ñ), espacio simple, apóstrofo, punto y guion; sin números | Se descartan números, símbolos y espacios dobles |
| Tipo de documento | DUI, Pasaporte o Carné de residente | Cambia la máscara del número |
| DUI | 8 dígitos, guion y **dígito verificador** correcto | Solo dígitos; el guion se agrega solo; avisa si el verificador es incorrecto |
| Pasaporte / carné de residente | 6 a 20 letras o números, sin símbolos | Solo letras y números, en mayúsculas |
| Teléfono (opcional) | 8 dígitos de El Salvador que inician con 2, 6 o 7; se guarda como `####-####` | Solo dígitos; el guion se agrega solo |
| Correo (opcional) | usuario@dominio.ext (extensión de 2+ letras), sin espacios; se guarda en minúsculas | Se descartan los espacios |
| Usuario del sistema | 3 a 50: letras sin tilde, dígitos, punto, guion, guion bajo | Se descartan otros caracteres |
| Contraseña | 8 a 72 caracteres con al menos una letra y un número | — |
| Nombre de plan | 2 a 80: letras, números, espacio y `. , ' ( ) / + -`; empieza con letra o número | Se descartan otros caracteres |
| Duración del plan | Entero de 1 a 3650 | No se pueden escribir `e`, `+`, `-`, `.` |
| Precio, monto | 0.00 (0.01 en pagos) a 99,999.99, máximo 2 decimales | No se pueden escribir `e`, `+`, `-`; se recortan decimales extra |
| Referencia de pago | Letras, números, espacio, `. / -`; empieza y termina con letra o número | Mayúsculas; se descartan otros caracteres |
| Dirección, descripción, notas, motivo de anulación | Texto libre sin `<`, `>` ni caracteres de control (se permiten saltos de línea) | Se descartan `<`, `>` y caracteres de control |
| Fechas | Fecha real (no 30/02) dentro del rango permitido | Selector de fecha con mínimo y máximo |
| Búsquedas | Máximo 100 caracteres; `%` y `_` se buscan como texto | `maxlength` |

| Sección | ADMIN | EMPLOYEE |
|---|---|---|
| Dashboard, clientes, membresías (asignar y consultar), pagos | ✔ | ✔ |
| Cancelar membresías, anular pagos, Configuración | ✔ | ✘ (403) |
| Planes | ✔ (gestiona) | solo consulta |
| Usuarios | ✔ | ✘ (403) |

## Pruebas

Requieren Docker Desktop en ejecución: las pruebas de integración levantan un PostgreSQL 16 temporal con **Testcontainers** y aplican las migraciones reales.

```cmd
mvnw.cmd verify
```

- Resultados: `target/surefire-reports/`
- Cobertura (JaCoCo): `target/site/jacoco/index.html`

| Clase de prueba | Tipo | Qué valida |
|---|---|---|
| `FlywayMigrationTest` | Integración | Migraciones aplicadas y tablas creadas |
| `DatabaseConstraintsTest` | Integración | Restricciones de PostgreSQL (duplicados, traslapes, montos, fechas) |
| `TimestampTimezoneTest` | Integración | Fechas leídas en la zona horaria del gimnasio |
| `UserServiceTest` | Unitaria | Reglas de negocio de usuarios |
| `SecurityAccessTest` | Integración | Inicio/cierre de sesión, usuarios desactivados, acceso por rol, CSRF |
| `UserControllerTest` | Integración | Gestión de usuarios, validaciones, duplicados, búsqueda sin resultados, 404 |
| `DocumentNumbersTest` | Unitaria | DUI (dígito verificador) y otros documentos |
| `ClientServiceTest` | Unitaria | Normalización de datos, duplicados, fecha de registro local |
| `ClientControllerTest` | Integración | Registro, validaciones, duplicados, búsqueda, filtro, paginación, edición, 404 |
| `PlanServiceTest` | Unitaria | Creación, actualización, nombre duplicado, precio con 2 decimales |
| `PlanControllerTest` | Integración | Creación y actualización, datos inválidos y no numéricos, duplicados, acceso por rol |
| `MembershipStatusCalculatorTest` | Unitaria | Estados con fecha fija y casos límite (hoy, hoy+5, hoy+6); fin inclusivo, febrero, año bisiesto, cambio de año |
| `MembershipServiceTest` | Unitaria | Asignación, cliente/plan inactivo, rango de fechas, traslapes, sugerencia de renovación, cancelación |
| `MembershipControllerTest` | Integración | Asignación, historial, traslapes, renovación consecutiva, fechas inválidas, filtro por estado (incluidos límites), acceso por rol |
| `DashboardServiceTest` | Integración | Cada indicador con datos conocidos, base vacía, límites y orden de las listas |
| `DashboardControllerTest` | Integración | Estados vacíos e indicadores con formato de moneda |
| `DemoDataMigrationTest` | Integración (BD propia, perfil `demo`) | La migración de demostración genera todos los estados, respeta las reglas (DUI válido, pagos por el precio completo, una matrícula por cliente, correos de ejemplo) |
| `PaymentServiceTest` / `PaymentControllerTest` | Unitaria / Integración | Pago único por el precio completo; matrícula solo en el primer pago; no pagar dos veces; pago parcial heredado; anulación (con la matrícula); referencias; filtros por concepto y estado |
| `SettingsControllerTest` | Integración | Matrícula inicial de $3.00, cambio sin reiniciar aplicado al siguiente primer pago, montos inválidos, solo ADMIN |
| `FormValidationTest` | Unitaria | Cada campo de cada formulario con valores válidos, inválidos y límites (nombres, teléfonos, documentos según tipo, correos, textos libres, referencias, montos) |
| `GlobalExceptionHandlerTest` | Unitaria | Redirección segura tras un error (solo la ruta del `Referer`, nunca otro host) y mensaje genérico ante violaciones de integridad |

Además, fuera de la ejecución normal:

| Clase de prueba | Tipo | Qué mide |
|---|---|---|
| `ResponseTimeMetricsTest` | Medición (`mvnw.cmd test -Pmetrics`) | Tiempos de respuesta de 12 operaciones con un servidor HTTP real y 1 120 clientes / 1 000 membresías / 1 500 pagos |

> **Verificación de la calidad de las pruebas (prueba de mutación manual):** se cambió a propósito `>` por `>=` en el filtro SQL del estado "Activa"; `MembershipControllerTest` falló como se esperaba (una membresía que vence en 5 días aparecía como activa) y luego se restauró el código. Lo mismo se hizo con la corrección de zona horaria (`TimestampTimezoneTest`), con la regla de sobrepago del modelo anterior de abonos y, en el modelo actual, cobrando la matrícula en todos los pagos (lo detectaron `PaymentServiceTest` y `PaymentControllerTest`). Detalle en docs/metricas.md, sección 3.

## Métricas de validación

```cmd
iniciar-db.cmd
medir-metricas.cmd
```

El script ejecuta todas las pruebas con cobertura, mide los tiempos de respuesta y el tiempo de inicio, y genera `target/metricas/resumen.md` (más archivos CSV). Requiere Docker Desktop y la base iniciada; tarda unos 6 minutos. Registra también el hardware y el estado de energía del equipo, porque los tiempos dependen de ellos.

La estrategia completa, los resultados de la ejecución reportada y la matriz de escenarios validados (datos inválidos, consultas sin resultados, manejo de errores y situaciones límite) están en **[docs/metricas.md](docs/metricas.md)**.

## Decisiones técnicas

- **Estado de membresía calculado, no almacenado.** ACTIVA / PRÓXIMA A VENCER / VENCIDA / PROGRAMADA se derivan de las fechas y de la fecha actual; guardarlo provocaría datos desactualizados. Solo se almacena la cancelación.
- **Fecha de fin inclusiva:** `fin = inicio + duración − 1` (un plan de 30 días que inicia el día 1 vence el día 30).
- **Traslapes impedidos en la base de datos** con una restricción `EXCLUDE USING gist` (extensión `btree_gist`), además de la validación en el servicio.
- **El pago se relaciona con el cliente a través de la membresía**, evitando una columna redundante que podría quedar inconsistente.
- **Montos en `NUMERIC(10,2)`** y `BigDecimal` en Java (sin errores de redondeo de punto flotante).
- **Testcontainers en lugar de H2:** las migraciones usan funciones propias de PostgreSQL; probar contra el motor real da resultados fiables.
- **Bootstrap mediante WebJars:** la interfaz funciona sin conexión a internet.
- **Zona horaria `America/El_Salvador`** mediante un bean `Clock`, que además permite fijar la fecha en las pruebas.
- **Reglas de acceso centralizadas** en `SecurityConfig` (por URL), en lugar de repartirlas por los controladores.
- **Errores de negocio en acciones** (p. ej. desactivar) redirigen a la página anterior con un mensaje; solo se usa la *ruta* del encabezado `Referer` para evitar redirecciones a sitios externos.
- **Tipo de documento explícito** (DUI, pasaporte, carné de residente): permite aplicar a cada uno su propio formato y máscara de entrada; el DUI se valida con su dígito verificador y los documentos extranjeros no excluyen a clientes de otros países.
- **Teléfono solo de El Salvador** (8 dígitos, inicia con 2, 6 o 7): evita letras y formatos ambiguos; como consecuencia, no se aceptan números extranjeros.
- **Restricciones de formato `NOT VALID` en PostgreSQL** (V8): se aplican a todo registro nuevo o modificado sin impedir migrar bases con datos antiguos que no puedan normalizarse automáticamente.
- **Texto libre sin `<` ni `>`:** Thymeleaf ya escapa todo al mostrarlo (no hay riesgo de XSS); el rechazo es una defensa adicional y evita datos con apariencia de código.
- **Paginación en el servidor** (Spring Data `Page`) en lugar de cargar todos los registros.
- **Rango de la fecha de inicio** (30 días atrás / 90 adelante): permite registrar una membresía que empezó unos días antes o programar una renovación, pero evita errores de digitación (p. ej. año equivocado).
- **Cancelar en lugar de eliminar:** las membresías no se borran para conservar el historial; la cancelación libera el periodo para una nueva asignación.
- **Filtros por estado en SQL** (Specifications de Spring Data JPA, incluidas en Spring Data, sin dependencias adicionales) que reproducen las reglas del calculador, para paginar en la base de datos.
- **Datos de demostración separados de las migraciones obligatorias** (`db/demo`, perfil `demo`): una instalación normal arranca sin datos ficticios, y la demostración no requiere scripts manuales.
- **"Membresías vencidas" cuenta todas las membresías vencidas** (también las de clientes que ya renovaron), tal como lo pide el enunciado; el listado filtrado permite revisarlas.
- **Un solo pago por membresía y matrícula única** (decisión del 11/12/2026, reemplaza al modelo inicial de abonos): más simple de operar y de auditar. Se garantiza con índices únicos parciales en PostgreSQL (`WHERE NOT voided`), de modo que un pago anulado libera su lugar.
- **La matrícula es un pago con su propio concepto** (no un recargo dentro del monto de la membresía): así los ingresos por matrícula se distinguen en el historial y el dashboard, y la regla "una por cliente" se puede imponer en la base de datos.
- **Configuración en la base de datos** (tabla `app_settings` de una sola fila) en lugar de `application.yml`: el ADMIN cambia la matrícula sin reiniciar y queda registrado quién la cambió.
- **El precio de la membresía viene del plan** (no es un valor global): cada plan conserva su precio y la membresía guarda el precio aplicado al asignarla.
- **Migración segura del modelo anterior:** los pagos parciales existentes se conservan; si una membresía tuviera varios pagos válidos, V9 se detiene con instrucciones en lugar de decidir por su cuenta qué pago anular.
- **Pagos inmutables, con anulación auditada:** los pagos no se editan ni eliminan para conservar la trazabilidad de lo cobrado. Un pago erróneo se **anula** (solo ADMIN, con motivo, usuario y fecha) y deja de contar; así se corrigen errores sin perder el historial. Una membresía con pagos válidos no puede cancelarse (requeriría un proceso de reembolso, fuera del alcance).
- **Restricción `CHECK` de consistencia de la anulación** en PostgreSQL: un pago o es válido sin datos de anulación, o está anulado con fecha, usuario y motivo.
- **Bloqueo pesimista** de la membresía al registrar un pago, porque la regla "la suma de pagos no supera el precio" no puede expresarse como restricción `CHECK` de una sola fila.
- **Suma de pagos por membresía en una sola consulta agrupada** para los listados (evita una consulta por fila).
- **Aislamiento de las pruebas:** las pruebas de integración usan `@Transactional` y se revierten al terminar; la única que confirma datos (`DatabaseConstraintsTest`) limpia sus tablas al finalizar.
- **Entidad `UserAccount`** (tabla `users`) para no confundirla con la clase `User` de Spring Security.

## Problemas encontrados durante el desarrollo

| Problema | Solución |
|---|---|
| El JDK 21 estaba instalado (descargado por el IDE) pero no en el `PATH` ni en `JAVA_HOME`. | Se configuró `JAVA_HOME` y el `PATH` del usuario. |
| Maven no estaba instalado. | Se generó el Maven Wrapper (`mvnw.cmd`) con una distribución de Maven ya presente en la caché local. |
| El menú lateral se veía blanco en pantallas grandes. | Bootstrap aplica `background-color: transparent !important` a `.offcanvas-lg`; se sobrescribió en `app.css`. Detectado en la revisión visual. |
| Las fechas de creación se mostraban con el día siguiente después de las 18:00 (se leían en UTC). | `hibernate.timezone.default_storage: NORMALIZE`. Se agregó `TimestampTimezoneTest`, verificando que falla sin la corrección. |
| Errores como `/users/abc/edit` (400) mostraban la página "Whitelabel" de Spring. | Plantilla genérica `error/4xx.html`. |
| JDK 21 advertía sobre la carga dinámica del agente de Mockito. | Mockito se carga como `-javaagent` en Surefire. |
| La prueba de restricciones vaciaba la tabla `users` y borraba el administrador inicial que usan otras pruebas. | Se limpian solo las tablas propias de esa prueba. |
| Dos pruebas fallaron en la primera ejecución de la etapa 3: (1) `MockMvc.param()` **agrega** un segundo valor en lugar de reemplazarlo, por lo que el documento llegaba como `"12345678-4,87654321-0"`; (2) el texto "Mostrando 1–10" estaba dividido en varios `<span>`. | (1) Se corrigió la prueba; (2) se simplificó la plantilla a un solo texto. El código de la aplicación era correcto en ambos casos. |
| `mvnw verify` falló al empaquetar porque la aplicación seguía ejecutándose desde el mismo `.jar` (Windows bloquea el archivo). | Detener la aplicación antes de empaquetar, o ejecutarla desde una copia del `.jar`. |
| En las plantillas, `th:unless` junto con `th:replace` en el mismo elemento no tenía efecto (Thymeleaf procesa `th:replace` primero). | Se envolvió la inclusión en `<th:block th:unless="…">`. Detectado en revisión de código antes de ejecutar. |
| Una aserción de la prueba del filtro por estado era siempre verdadera ("Vencida" también aparece en el menú de estados). | Se ajustó para buscar el nombre exacto del cliente en la tabla y se agregaron los casos límite. |
| Error de compilación en una prueba nueva: `extracting("campo")` de AssertJ devuelve `Object` y no admite comparar como `long`. | Se usaron referencias de método tipadas (`MembershipView::daysToEnd`). |
| La primera medición de tiempos de respuesta se hizo con el agente de cobertura JaCoCo activo, que instrumenta el código y aumentaba los tiempos entre un 5 % y un 10 %. | El perfil `metrics` desactiva JaCoCo (`jacoco.skip`). Solo se reportan las mediciones sin el agente. |
| En PowerShell 5.1, con `$ErrorActionPreference = 'Stop'`, la salida de error de programas externos (p. ej. `java -version`) detiene el script. | El script usa `'Continue'` y detecta los fallos con `$LASTEXITCODE` y `throw`. |
| El script de métricas mostraba una excepción al leer el registro de arranque cuando el archivo aún estaba vacío. | Se valida el contenido antes de aplicar la expresión regular. Los valores medidos no se veían afectados. |
| El tiempo de inicio medido (≈ 20 s) era alto para el tamaño de la aplicación. | Se investigó: todas las fases del arranque eran proporcionalmente lentas y el equipo estaba en batería con el plan "Ahorro de energía". Repetida con el equipo conectado y en "Alto rendimiento", el arranque bajó a 8.0 s y los tiempos de respuesta entre un 55 % y un 74 %. El script registra ahora el estado de energía en cada medición (docs/metricas.md, sección 2.5). |
| El paquete `exception` tenía la menor cobertura de ramas: no se probaba la protección contra redirecciones abiertas ni el manejo de violaciones de integridad. | Se agregó `GlobalExceptionHandlerTest` (9 pruebas): 157/157 pruebas superadas y cobertura de líneas del 96.3 %. |
| La prueba de validaciones detectó que un nombre con **tabulación** ("Ana⇥María") se aceptaba: `\s` incluye tabuladores y saltos de línea. | La regla de nombres solo admite el espacio normal; mismo cambio en el patrón HTML. |
| En las pruebas del navegador, el inicio de sesión fallaba si se navegaba a otra página antes de que terminara la respuesta. | Se espera la redirección antes de continuar (problema de la automatización, no de la aplicación). |
| Al crear el plan "Mensual" en V9, las pruebas que esperaban la lista de planes vacía o creaban un plan con ese nombre dejaron de ser válidas, y `DatabaseConstraintsTest` borraba ese plan para las pruebas siguientes. | `PlanControllerTest` borra los planes dentro de su propia transacción (que se revierte); el fixture de planes agrega un sufijo si el nombre existe; `DatabaseConstraintsTest` usa su propio plan. |
| El fixture `voidedPayment` guardaba el pago como válido y luego lo anulaba: con el índice de pago único, en ese instante había dos pagos válidos. | El fixture guarda el pago ya anulado. Fue la regla nueva de la base de datos funcionando como se esperaba. |
| La primera medición con el código terminado se interrumpió porque el sistema se quedó sin memoria disponible. | Se repitió en primer plano, con memoria suficiente, y terminó completa (resultados del 09/12/2026). |

## Limitaciones conocidas

- **Una anulación de pago no se puede deshacer**; si se anula por error, el pago debe registrarse de nuevo.
- **No hay pruebas automatizadas de concurrencia ni de carga**; la protección ante operaciones simultáneas se basa en el bloqueo de la membresía y en las restricciones de PostgreSQL.
- **La interfaz se revisó manualmente** en el navegador; no hay pruebas automatizadas de interfaz.
- **"Membresías vencidas"** en el dashboard cuenta todas las membresías vencidas, incluidas las de clientes que ya renovaron.
- No incluye recuperación de contraseña por correo ni notificaciones de vencimiento (fuera del alcance del enunciado).
