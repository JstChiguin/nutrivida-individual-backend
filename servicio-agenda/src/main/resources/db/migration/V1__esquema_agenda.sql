CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE agendas (
    nutricionista_id varchar(24) PRIMARY KEY,
    activa           boolean     NOT NULL,
    actualizada_en   timestamptz NOT NULL,
    version          bigint      NOT NULL
);

CREATE TABLE agenda_horarios (
    nutricionista_id varchar(24) NOT NULL REFERENCES agendas (nutricionista_id) ON DELETE CASCADE,
    posicion         integer     NOT NULL CHECK (posicion >= 0),
    dia              varchar(9)  NOT NULL CHECK (dia IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY')),
    hora_inicio      varchar(5)  NOT NULL CHECK (hora_inicio ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    hora_fin         varchar(5)  NOT NULL CHECK (hora_fin ~ '^([01][0-9]|2[0-3]):[0-5][0-9]$'),
    PRIMARY KEY (nutricionista_id, posicion),
    CHECK (hora_fin > hora_inicio)
);

CREATE TABLE agenda_bloqueos (
    nutricionista_id varchar(24) NOT NULL REFERENCES agendas (nutricionista_id) ON DELETE CASCADE,
    posicion         integer     NOT NULL CHECK (posicion >= 0),
    identificador    varchar(36) NOT NULL,
    inicio           timestamptz NOT NULL,
    fin              timestamptz NOT NULL,
    motivo           text,
    tipo             varchar(8)  NOT NULL CHECK (tipo IN ('BLOQUEO', 'AUSENCIA')),
    PRIMARY KEY (nutricionista_id, posicion),
    CHECK (fin > inicio)
);

CREATE TABLE citas (
    id                   varchar(24)  PRIMARY KEY,
    paciente_id          varchar(24)  NOT NULL,
    nombre_paciente      varchar(120) NOT NULL,
    nutricionista_id     varchar(24)  NOT NULL,
    nombre_nutricionista varchar(120) NOT NULL,
    servicio_id          varchar(24)  NOT NULL,
    nombre_servicio      varchar(100) NOT NULL,
    duracion_minutos     integer      NOT NULL CHECK (duracion_minutos > 0),
    precio_referencial   integer      NOT NULL CHECK (precio_referencial >= 0),
    inicio               timestamptz  NOT NULL,
    fin                  timestamptz  NOT NULL,
    motivo_consulta      text         NOT NULL,
    estado               varchar(12)  NOT NULL CHECK (estado IN ('SOLICITADA', 'CONFIRMADA', 'RECHAZADA', 'CANCELADA', 'REALIZADA', 'INASISTENCIA')),
    creada_en            timestamptz  NOT NULL,
    actualizada_en       timestamptz  NOT NULL,
    version              bigint       NOT NULL,
    CHECK (fin > inicio),
    CONSTRAINT paciente_sin_citas_activas_superpuestas
        EXCLUDE USING gist (paciente_id WITH =, tstzrange(inicio, fin) WITH &&)
        WHERE (estado IN ('SOLICITADA', 'CONFIRMADA'))
);

CREATE INDEX citas_por_nutricionista ON citas (nutricionista_id, inicio);
CREATE INDEX citas_por_paciente ON citas (paciente_id, inicio);
CREATE INDEX citas_por_estado ON citas (estado, inicio);
CREATE INDEX citas_por_inicio ON citas (inicio);

CREATE TABLE cita_eventos (
    cita_id    varchar(24) NOT NULL REFERENCES citas (id) ON DELETE CASCADE,
    posicion   integer     NOT NULL CHECK (posicion >= 0),
    evento     varchar(20) NOT NULL CHECK (evento IN ('SOLICITUD', 'CONFIRMACION', 'RECHAZO', 'CANCELACION', 'REPROGRAMACION', 'ATENCION_REALIZADA', 'INASISTENCIA')),
    estado     varchar(12) NOT NULL CHECK (estado IN ('SOLICITADA', 'CONFIRMADA', 'RECHAZADA', 'CANCELADA', 'REALIZADA', 'INASISTENCIA')),
    fecha      timestamptz NOT NULL,
    usuario_id varchar(64),
    detalle    text,
    PRIMARY KEY (cita_id, posicion)
);

CREATE TABLE ocupaciones_agenda (
    nutricionista_id varchar(24) NOT NULL,
    bloque_inicio    timestamptz NOT NULL,
    cita_id          varchar(24) NOT NULL REFERENCES citas (id) ON DELETE CASCADE,
    PRIMARY KEY (nutricionista_id, bloque_inicio)
);

CREATE INDEX ocupaciones_por_cita ON ocupaciones_agenda (cita_id);

CREATE TABLE pagos (
    id                     varchar(24) PRIMARY KEY,
    cita_id                varchar(24) NOT NULL REFERENCES citas (id),
    monto                  integer     NOT NULL CHECK (monto >= 0),
    estado                 varchar(18) NOT NULL CHECK (estado IN ('APROBADO_SIMULADO', 'RECHAZADO_SIMULADO', 'ANULADO')),
    metodo                 varchar(22) NOT NULL CHECK (metodo IN ('TARJETA_SIMULADA', 'TRANSFERENCIA_SIMULADA', 'EFECTIVO_SIMULADO')),
    comprobante_numero     varchar(32) UNIQUE,
    comprobante_emitido_en timestamptz,
    comprobante_glosa      varchar(120),
    creado_en              timestamptz NOT NULL,
    version                bigint      NOT NULL,
    CHECK ((estado = 'RECHAZADO_SIMULADO') = (comprobante_numero IS NULL))
);

CREATE UNIQUE INDEX un_pago_aprobado_por_cita ON pagos (cita_id) WHERE estado = 'APROBADO_SIMULADO';
CREATE INDEX pagos_por_cita ON pagos (cita_id, creado_en DESC);
CREATE INDEX pagos_por_fecha ON pagos (creado_en);

CREATE TABLE auditorias (
    id              varchar(24) PRIMARY KEY,
    servicio_origen varchar(60) NOT NULL,
    entidad         varchar(60) NOT NULL,
    entidad_id      varchar(64),
    operacion       varchar(60) NOT NULL,
    usuario_id      varchar(64),
    rol             varchar(20),
    detalle         jsonb       NOT NULL,
    fecha           timestamptz NOT NULL
);

CREATE INDEX auditorias_por_fecha ON auditorias (fecha DESC);
CREATE INDEX auditorias_por_entidad ON auditorias (entidad, entidad_id);
CREATE INDEX auditorias_por_usuario ON auditorias (usuario_id);
