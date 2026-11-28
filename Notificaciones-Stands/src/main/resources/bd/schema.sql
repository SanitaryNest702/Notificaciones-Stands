-- Esquema de la base de datos de Notificaciones-Stands.
-- Incluye el historial de pagos parciales asociados a cada reservación.
-- SQL compatible con PostgreSQL y SQLite.

CREATE TABLE IF NOT EXISTS stands (
    id               VARCHAR(10)   PRIMARY KEY,
    metros_cuadrados NUMERIC(6,2)  NOT NULL CHECK (metros_cuadrados > 0),
    precio           NUMERIC(10,2) NOT NULL CHECK (precio > 0),
    estado           VARCHAR(12)   NOT NULL
                     CHECK (estado IN ('DISPONIBLE', 'RESERVADO', 'OCUPADO', 'BLOQUEADO'))
);

CREATE TABLE IF NOT EXISTS editoriales (
    id     VARCHAR(10)  PRIMARY KEY,
    nombre VARCHAR(100) NOT NULL,
    correo VARCHAR(120) NOT NULL
);

CREATE TABLE IF NOT EXISTS reservaciones (
    id                  VARCHAR(10) PRIMARY KEY,
    stand_id            VARCHAR(10) NOT NULL REFERENCES stands (id),
    editorial_id        VARCHAR(10) NOT NULL REFERENCES editoriales (id),
    fecha_reserva       DATE        NOT NULL,
    fecha_vigencia      DATE        NOT NULL,
    activa              BOOLEAN     NOT NULL DEFAULT TRUE,
    costo_aplicable     NUMERIC(10,2) NOT NULL DEFAULT 0,
    descuento_asegurado BOOLEAN     NOT NULL DEFAULT FALSE,
    CHECK (fecha_vigencia >= fecha_reserva),
    CHECK (costo_aplicable >= 0)
);

CREATE TABLE IF NOT EXISTS pagos (
    id             VARCHAR(36)   PRIMARY KEY,
    reservacion_id VARCHAR(10)   NOT NULL REFERENCES reservaciones (id),
    monto          NUMERIC(10,2) NOT NULL CHECK (monto > 0),
    fecha          DATE          NOT NULL
);
