# Notificaciones-Stands

Sistema administrativo de venta de stands de la FILEY. Se opera por línea de comandos y usa el patrón **MVC + capa de base de datos (JDBC) + paquete de excepciones**. Incluye la administración de **pagos (abonos)** de las reservaciones.

- **Video explicativo del diseño (máx. 5 min):** _pega aquí el enlace y verifica el acceso en una ventana de incógnito_
- Requisitos, criterios de aceptación y excepciones: [`docs/requisitos.md`](docs/requisitos.md)
- Diagrama Entidad-Relación (Stands, Editorial, Reservación y Pagos): [`docs/Diagrama-ER.jpeg`](docs/Diagrama-ER.jpeg)
- Diagrama de clases de la capa de BD (conexión y operaciones, con Pagos): [`docs/Diagrama-de-Clases-bd.png`](docs/Diagrama-de-Clases-bd.png)
- Diagrama de clases (paquetes del sistema): [`docs/Diagrama-de-Clases-paquetes.jpg`](docs/Diagrama-de-Clases-paquetes.jpg)

## Qué se implementó (PD5: pagos)

Cada editorial tiene un costo total de reservación que debe cubrir con abonos parciales. El sistema registra cada abono asociado a una reservación y ofrece:

1. **Registrar pagos** por cada reservación de cada editorial.
2. **Listar los pagos de un mes específico** (por ejemplo `2026-11`).
3. **Listar los pagos de una reservación** de una editorial.

Reglas al registrar un abono: debe ser mayor a cero, la reservación debe estar activa y vigente, no puede exceder el saldo pendiente, el primer pago fija el descuento por pronto pago y, al cubrir el 30 % del costo, el stand pasa a Ocupado. Cada pago recibe un folio corto (`PAG-0001`, `PAG-0002`...).

La fecha máxima de pago se configura en `configuracion.properties` (`fechaMaximaPago`) y el módulo de notificaciones avisa cuando está por vencer; el registro de un abono no bloquea pagos posteriores a esa fecha.

Todo se opera desde `Mainbd`, opción **4. Pagos**: registrar abono, consultar por mes, consultar por reservación, actualizar y eliminar.

## Estructura

```
src/main/java/mx/filey/stands/
├── datos/            Stand, EstadoStand, Editorial, Reservacion, Pago,
│                     Repositorio, RepositorioPagos, RepositorioEnMemoria
├── configuracion/    Configuracion (lee configuracion.properties)
├── negocio/          ServicioStands, ServicioEditoriales, ServicioReservaciones (incluye pagos),
│                     ServicioTransferencias, CalculadoraPrecios, Reloj, RelojSimulado
├── notificaciones/   ServicioNotificaciones, Notificacion, TipoNotificacion, Notificador, NotificadorConsola
├── bd/               ConexionBD, ReadQuery, DAOBase, InicializadorBD,
│                     StandDAO, EditorialDAO, ReservacionDAO, PagoDAO
├── excepciones/      StandsException, ErrorBaseDatos, NegocioException, RegistroDuplicadoException,
│                     RegistroNoEncontradoException, IntegridadReferencialException
└── app/              Main (simulación), Mainbd (CRUD sobre la base de datos), DatosDemo
src/main/resources/configuracion.properties
src/main/resources/bd/schema.sql, datos.sql    Tablas y datos de ejemplo
src/test/java/...     Pruebas JUnit 5, un paquete por cada paquete de producción
bd.properties.ejemplo                          Plantilla de conexión (copiar como bd.properties)
```

## Arquitectura: MVC + capa de base de datos

| Capa | Paquete | Qué hace |
|---|---|---|
| Modelo | `datos` | Entidades `Stand`, `Editorial`, `Reservacion`, `Pago` y las interfaces `Repositorio<T>` y `RepositorioPagos` |
| Controlador | `negocio` | Lógica y reglas. Recibe repositorios (interfaces): no sabe si los datos vienen de memoria o de la base |
| Vista | `app` | Consola: `Main` (simulación) y `Mainbd` (CRUD). Solo habla con los servicios |
| Base de datos | `bd` | Todo lo que usa JDBC; un DAO por tabla que implementa el repositorio |
| Excepciones | `excepciones` | Errores propios del sistema, todos sin chequeo |

## Entidades y relaciones (y qué cambió)

```
EDITORIALES 1 ──< RESERVACIONES >── 1 STANDS
                       1
                       │
                       ^ 0..*
                     PAGOS
```

- Una editorial y un stand pueden tener varias reservaciones (relación que ya existía).
- **Nuevo:** una reservación tiene varios pagos; cada pago pertenece a una sola reservación (`pagos.reservacion_id`, llave foránea).
- **Cambios respecto a la entrega anterior:**
  - Entidad nueva: tabla `pagos` (`id`, `reservacion_id`, `monto`, `fecha`). Antes los pagos solo vivían en memoria.
  - `reservaciones` gana dos columnas: `costo_aplicable` (costo a cubrir, con o sin descuento) y `descuento_asegurado`.
  - `Pago` ahora tiene `id` y `idReservacion`.
  - Las tablas `stands` y `editoriales` no cambiaron.
- Si la base ya existía, `InicializadorBD` crea `pagos` y agrega las columnas sin borrar datos.

## Estrategia de división del CRUD

Cada entidad tiene su DAO, y la vista nunca lo usa directamente: pasa por un servicio.

| Entidad | DAO (`bd`) | Servicio (`negocio`) | Operaciones |
|---|---|---|---|
| Stand | `StandDAO` | `ServicioStands` | crear, listar, editar metros, cambiar estado, eliminar |
| Editorial | `EditorialDAO` | `ServicioEditoriales` | crear, listar, editar, eliminar |
| Reservación | `ReservacionDAO` | `ServicioReservaciones` | reservar, listar, cancelar, eliminar |
| **Pago** | `PagoDAO` | `ServicioReservaciones` | registrar, listar por mes, listar por reservación, actualizar, eliminar |

Reparto de responsabilidades para **Pagos**:

- **DAO:** solo SQL. Implementa el CRUD (`guardar`, `buscarPorId`, `listar`, `actualizar`, `eliminar`) y las dos consultas (`listarPorReservacion`, `listarPorMes`). La consulta por mes usa un rango (`fecha >= primer día del mes AND fecha < primer día del mes siguiente`).
- **Servicio:** las reglas. Crear (`registrarPago`) valida monto, saldo, vigencia y descuento. Actualizar solo se permite con la reservación activa y sin exceder el costo. Eliminar no deja un stand Ocupado por debajo del 30 % pagado.
- **Integridad:** una reservación con pagos no se puede eliminar (`IntegridadReferencialException`); primero hay que quitar sus pagos.
- **Lectura de reservaciones:** `ReservacionDAO` reconstruye cada reservación con su stand, su editorial y su lista de pagos.

## Separación de conexión y operaciones (capa `bd`)

- `ConexionBD` **solo abre la conexión** (`abrir()`): decide a qué base ir y convierte la URL de Neon a JDBC.
- `ReadQuery` **recibe esa `Connection`** y ejecuta las lecturas (`SELECT`) con parámetros.
- `DAOBase` guarda la conexión configurada y resuelve conteos de existencia y dependencias.
- Los DAOs usan `ConexionBD` para abrir la conexión, `ReadQuery` para leer y sentencias preparadas con `try-with-resources` para insertar, actualizar y borrar.
- `InicializadorBD` crea las tablas (`schema.sql`), carga los datos de ejemplo y migra bases anteriores.

## Excepciones

Todas heredan de `StandsException` (sin chequeo, para que las interfaces no declaren `SQLException`). Están en el paquete `excepciones`.

| Excepción | Argumentos del constructor | La lanzan | Cuándo |
|---|---|---|---|
| `StandsException` | `(mensaje)` o `(mensaje, causa)` | raíz de las demás | La vista la captura para mostrar el error |
| `ErrorBaseDatos` | `(mensaje, causa)` o `(mensaje)` | DAOs, `ConexionBD`, `InicializadorBD` | Falla de SQL, conexión caída, script no encontrado |
| `RegistroDuplicadoException` | `(entidad, id)` | `guardar` de los DAOs | Ya existe ese id (por ejemplo `un pago`, `PAG-0001`) |
| `RegistroNoEncontradoException` | `(entidad, id)` | `actualizar` y `eliminar` de los DAOs | No existe el registro, o la reservación de un pago no existe |
| `IntegridadReferencialException` | `(mensaje)` o `(mensaje, causa)` | `eliminar` de `StandDAO`, `EditorialDAO` y `ReservacionDAO` | El registro tiene dependientes (reservaciones o pagos) |
| `NegocioException` | `(mensaje)` | Servicios (y `PagoDAO` ante un pago sin reservación o un mes vacío) | Regla violada: pago mayor al saldo, reservación inactiva o vencida, stand no disponible |

Además, las entidades lanzan `IllegalArgumentException` ante valores inválidos (por ejemplo, un `Pago` con monto menor o igual a cero).

## Requisitos para ejecutar

- JDK 17 o superior
- Maven 3.8 o superior
- Opcional: una base PostgreSQL en la nube (Neon). Sin ella, el programa usa SQLite local.

## Comandos

```bash
mvn test                       # ejecuta las pruebas
mvn package                    # compila y genera target/notificaciones-stands-1.0.0.jar
java -jar target/notificaciones-stands-1.0.0.jar     # simulación (Main)
mvn compile exec:java@mainbd   # CRUD sobre la base de datos (Mainbd)
```

Ejecuta los comandos desde la carpeta que contiene el `pom.xml`.

## Simulación (Main)

La consola es solo de **simulación y auditoría**: no hay altas manuales. Al iniciar, `DatosDemo` precarga 8 stands, 4 editoriales y 6 reservaciones con fechas distintas (con pago que ocupa el stand, con pago parcial, sin pago, reciente y recién creadas) y el administrador bloquea un stand (B-03). Menú:

1. Ver mapa de stands y reservaciones activas (vigencia, monto pagado y porcentaje).
2. Avanzar la fecha del sistema: avanza día por día y, en cada fecha, libera las reservas vencidas y envía los avisos de cada editorial según la vigencia de su propia reserva.
3. Revisar vencimientos y enviar avisos en la fecha actual.

La simulación trabaja con datos en memoria: lo que ocurre al avanzar los días no se guarda en la base de datos.

## Base de datos (Mainbd)

`Mainbd` demuestra la conexión a la base de datos y ofrece el CRUD de las cuatro tablas (`stands`, `editoriales`, `reservaciones` y `pagos`) a través de la capa de negocio. Al arrancar imprime el tipo de base, la URL (sin contraseña) y **de dónde tomó la configuración**.

### Conexión

`ConexionBD` busca la configuración en este orden:

1. Variables de entorno `DB_URL`, `DB_USUARIO` y `DB_PASSWORD`.
2. Archivo `bd.properties` en la carpeta desde la que ejecutas el programa o en la carpeta de arriba (copia `bd.properties.ejemplo`). **No se sube al repositorio.**
3. Si no hay nada, usa **SQLite** en el archivo local `stands.db` y lo avisa con un mensaje `ATENCION: NO ESTAS CONECTADO A NEON`.

Al ejecutar `mvn compile exec:java@mainbd`, revisa estas líneas al inicio:

```
Tipo  : PostgreSQL            <- debe decir PostgreSQL para estar en Neon
Config: archivo ...bd.properties
Estado: conexion exitosa (PostgreSQL ...)
```

Si dice `SQLite`, estás trabajando en una copia local y Neon no cambia. La contraseña nunca se imprime.

## Configuración

Edita `src/main/resources/configuracion.properties`: precio por m², vigencia de la reserva, porcentaje mínimo para ocupar, descuento por pronto pago, fechas límite y días de anticipación de los avisos.

Las credenciales de la base de datos van en `bd.properties` (o en variables de entorno), nunca en el código.