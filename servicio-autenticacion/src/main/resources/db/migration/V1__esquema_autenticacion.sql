CREATE TABLE usuarios (
    id              varchar(24)  PRIMARY KEY,
    correo          varchar(254) NOT NULL UNIQUE CHECK (correo = lower(correo)),
    hash_contrasena varchar(100) NOT NULL,
    nombre_completo varchar(120) NOT NULL,
    rol             varchar(20)  NOT NULL CHECK (rol IN ('ADMINISTRADOR', 'NUTRICIONISTA', 'PACIENTE')),
    activo          boolean      NOT NULL,
    creado_en       timestamptz  NOT NULL,
    actualizado_en  timestamptz  NOT NULL,
    ultimo_acceso   timestamptz,
    version         bigint       NOT NULL
);

CREATE TABLE sesiones_refresco (
    familia           varchar(36) PRIMARY KEY,
    usuario_id        varchar(24) NOT NULL REFERENCES usuarios (id) ON DELETE CASCADE,
    sesion_expira_en  timestamptz NOT NULL,
    huella_credencial varchar(32),
    revocada          boolean     NOT NULL
);

CREATE INDEX sesiones_por_usuario ON sesiones_refresco (usuario_id);
CREATE INDEX sesiones_por_vencimiento ON sesiones_refresco (sesion_expira_en);

CREATE TABLE tokens_refresco (
    huella    varchar(64) PRIMARY KEY,
    familia   varchar(36) NOT NULL REFERENCES sesiones_refresco (familia) ON DELETE CASCADE,
    creado_en timestamptz NOT NULL,
    usado_en  timestamptz
);

CREATE INDEX tokens_refresco_por_familia ON tokens_refresco (familia);

CREATE TABLE tokens_revocados (
    identificador_token varchar(64) PRIMARY KEY,
    usuario_id          varchar(24) NOT NULL,
    revocado_en         timestamptz NOT NULL,
    expira_en           timestamptz NOT NULL
);

CREATE INDEX tokens_revocados_por_vencimiento ON tokens_revocados (expira_en);

CREATE TABLE usuarios_invalidados (
    usuario_id varchar(24) PRIMARY KEY,
    desde      timestamptz NOT NULL,
    expira_en  timestamptz NOT NULL
);

CREATE TABLE cambios_contrasena (
    usuario_id varchar(24) PRIMARY KEY REFERENCES usuarios (id) ON DELETE CASCADE,
    desde      timestamptz NOT NULL,
    expira_en  timestamptz NOT NULL
);

CREATE TABLE intentos_acceso (
    id        varchar(100) PRIMARY KEY,
    intentos  integer      NOT NULL CHECK (intentos >= 0),
    inicio    timestamptz  NOT NULL,
    expira_en timestamptz  NOT NULL
);

CREATE INDEX intentos_por_vencimiento ON intentos_acceso (expira_en);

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
