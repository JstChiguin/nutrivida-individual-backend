CREATE TABLE servicios (
    id                 varchar(24)  PRIMARY KEY,
    nombre             varchar(100) NOT NULL CHECK (char_length(nombre) >= 3),
    descripcion        varchar(500) NOT NULL,
    categoria          varchar(60)  NOT NULL,
    duracion_minutos   integer      NOT NULL CHECK (duracion_minutos BETWEEN 15 AND 180 AND duracion_minutos % 15 = 0),
    precio_referencial integer      NOT NULL CHECK (precio_referencial BETWEEN 0 AND 1000000),
    activo             boolean      NOT NULL,
    creado_en          timestamptz  NOT NULL,
    actualizado_en     timestamptz  NOT NULL,
    version            bigint       NOT NULL
);

CREATE UNIQUE INDEX servicios_nombre_unico ON servicios (lower(nombre));

CREATE TABLE nutricionistas (
    id              varchar(24)  PRIMARY KEY,
    usuario_id      varchar(24)  NOT NULL UNIQUE,
    nombre_completo varchar(120) NOT NULL,
    titulo          varchar(120),
    biografia       varchar(1000),
    foto_url        varchar(300),
    activo          boolean      NOT NULL,
    creado_en       timestamptz  NOT NULL,
    actualizado_en  timestamptz  NOT NULL,
    version         bigint       NOT NULL
);

CREATE TABLE nutricionista_especialidades (
    nutricionista_id varchar(24)  NOT NULL REFERENCES nutricionistas (id) ON DELETE CASCADE,
    posicion         integer      NOT NULL CHECK (posicion >= 0),
    especialidad     varchar(120) NOT NULL,
    PRIMARY KEY (nutricionista_id, posicion)
);

CREATE TABLE nutricionista_servicios (
    nutricionista_id varchar(24) NOT NULL REFERENCES nutricionistas (id) ON DELETE CASCADE,
    posicion         integer     NOT NULL CHECK (posicion >= 0),
    servicio_id      varchar(24) NOT NULL REFERENCES servicios (id),
    PRIMARY KEY (nutricionista_id, posicion),
    UNIQUE (nutricionista_id, servicio_id) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX nutricionista_servicios_por_servicio ON nutricionista_servicios (servicio_id);

CREATE TABLE pacientes (
    id               varchar(24)  PRIMARY KEY,
    usuario_id       varchar(24)  NOT NULL UNIQUE,
    nombre_completo  varchar(120) NOT NULL,
    rut              varchar(12)  UNIQUE,
    correo           varchar(254) NOT NULL,
    telefono         varchar(13),
    fecha_nacimiento date,
    sexo             varchar(12)  CHECK (sexo IN ('FEMENINO', 'MASCULINO', 'OTRO', 'NO_INFORMA')),
    direccion        varchar(200),
    activo           boolean      NOT NULL,
    creado_en        timestamptz  NOT NULL,
    actualizado_en   timestamptz  NOT NULL,
    version          bigint       NOT NULL
);

CREATE INDEX pacientes_por_creacion ON pacientes (creado_en);

CREATE TABLE paciente_nutricionistas (
    paciente_id      varchar(24) NOT NULL REFERENCES pacientes (id) ON DELETE CASCADE,
    posicion         integer     NOT NULL CHECK (posicion >= 0),
    nutricionista_id varchar(24) NOT NULL REFERENCES nutricionistas (id),
    PRIMARY KEY (paciente_id, posicion),
    UNIQUE (paciente_id, nutricionista_id) DEFERRABLE INITIALLY DEFERRED
);

CREATE INDEX paciente_nutricionistas_por_nutricionista ON paciente_nutricionistas (nutricionista_id);

CREATE TABLE fichas_clinicas (
    id                             varchar(24)   PRIMARY KEY,
    paciente_id                    varchar(24)   NOT NULL UNIQUE REFERENCES pacientes (id),
    nutricionista_responsable_id   varchar(24)   NOT NULL REFERENCES nutricionistas (id),
    fecha_apertura                 timestamptz   NOT NULL,
    motivo_consulta                varchar(1000) NOT NULL,
    registra_antecedentes          boolean       NOT NULL,
    habitos_alimentarios           varchar(2000),
    actividad_nivel                varchar(12)   CHECK (actividad_nivel IN ('SEDENTARIO', 'LIGERO', 'MODERADO', 'INTENSO')),
    actividad_descripcion          text,
    actividad_sesiones_por_semana  integer       CHECK (actividad_sesiones_por_semana >= 0),
    registra_actividad_fisica      boolean       NOT NULL,
    evaluacion                     varchar(3000),
    diagnostico_nutricional        varchar(1000),
    plan_intervencion              varchar(3000),
    indicaciones                   varchar(3000),
    estado                         varchar(8)    NOT NULL CHECK (estado IN ('ABIERTA', 'CERRADA')),
    actualizado_en                 timestamptz   NOT NULL,
    version                        bigint        NOT NULL
);

CREATE TABLE ficha_antecedentes_morbidos (
    ficha_id varchar(24) NOT NULL REFERENCES fichas_clinicas (id) ON DELETE CASCADE,
    posicion integer     NOT NULL CHECK (posicion >= 0),
    valor    text        NOT NULL,
    PRIMARY KEY (ficha_id, posicion)
);

CREATE TABLE ficha_antecedentes_quirurgicos (LIKE ficha_antecedentes_morbidos INCLUDING ALL);
CREATE TABLE ficha_antecedentes_familiares (LIKE ficha_antecedentes_morbidos INCLUDING ALL);
CREATE TABLE ficha_antecedentes_farmacos (LIKE ficha_antecedentes_morbidos INCLUDING ALL);
CREATE TABLE ficha_alergias (LIKE ficha_antecedentes_morbidos INCLUDING ALL);
CREATE TABLE ficha_intolerancias (LIKE ficha_antecedentes_morbidos INCLUDING ALL);
CREATE TABLE ficha_objetivos (LIKE ficha_antecedentes_morbidos INCLUDING ALL);

ALTER TABLE ficha_antecedentes_quirurgicos ADD FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas (id) ON DELETE CASCADE;
ALTER TABLE ficha_antecedentes_familiares ADD FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas (id) ON DELETE CASCADE;
ALTER TABLE ficha_antecedentes_farmacos ADD FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas (id) ON DELETE CASCADE;
ALTER TABLE ficha_alergias ADD FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas (id) ON DELETE CASCADE;
ALTER TABLE ficha_intolerancias ADD FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas (id) ON DELETE CASCADE;
ALTER TABLE ficha_objetivos ADD FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas (id) ON DELETE CASCADE;

CREATE TABLE evoluciones (
    ficha_id             varchar(24)   NOT NULL REFERENCES fichas_clinicas (id) ON DELETE CASCADE,
    posicion             integer       NOT NULL CHECK (posicion >= 0),
    identificador        varchar(36)   NOT NULL UNIQUE,
    fecha                timestamptz   NOT NULL,
    nutricionista_id     varchar(24)   NOT NULL REFERENCES nutricionistas (id),
    cita_id              varchar(24),
    descripcion          varchar(3000) NOT NULL,
    indicaciones         varchar(3000),
    corrige_evolucion_id varchar(36)   UNIQUE REFERENCES evoluciones (identificador) DEFERRABLE INITIALLY DEFERRED,
    motivo_correccion    varchar(500),
    corregida            boolean       NOT NULL,
    PRIMARY KEY (ficha_id, posicion),
    CHECK ((corrige_evolucion_id IS NULL) = (motivo_correccion IS NULL))
);

CREATE TABLE correcciones_ficha (
    ficha_id       varchar(24)  NOT NULL REFERENCES fichas_clinicas (id) ON DELETE CASCADE,
    posicion       integer      NOT NULL CHECK (posicion >= 0),
    fecha          timestamptz  NOT NULL,
    usuario_id     varchar(24)  NOT NULL,
    motivo         varchar(500) NOT NULL,
    valor_anterior text         NOT NULL,
    PRIMARY KEY (ficha_id, posicion)
);

CREATE TABLE mediciones (
    id               varchar(24)      PRIMARY KEY,
    paciente_id      varchar(24)      NOT NULL REFERENCES pacientes (id),
    nutricionista_id varchar(24)      NOT NULL REFERENCES nutricionistas (id),
    fecha            timestamptz      NOT NULL,
    peso_kg          double precision NOT NULL CHECK (peso_kg BETWEEN 2 AND 400),
    estatura_cm      double precision NOT NULL CHECK (estatura_cm BETWEEN 40 AND 250),
    imc              double precision NOT NULL CHECK (imc > 0),
    cintura_cm       double precision CHECK (cintura_cm BETWEEN 20 AND 250),
    observaciones    varchar(1000),
    estado           varchar(8)       NOT NULL CHECK (estado IN ('VIGENTE', 'ANULADA')),
    motivo_anulacion varchar(500),
    creado_en        timestamptz      NOT NULL,
    version          bigint           NOT NULL,
    CHECK (estado = 'ANULADA' OR motivo_anulacion IS NULL)
);

CREATE INDEX mediciones_por_paciente ON mediciones (paciente_id, fecha);

CREATE TABLE medicion_otras (
    medicion_id varchar(24)      NOT NULL REFERENCES mediciones (id) ON DELETE CASCADE,
    nombre      varchar(120)     NOT NULL,
    valor       double precision NOT NULL,
    PRIMARY KEY (medicion_id, nombre)
);

CREATE TABLE planes_alimentarios (
    id                       varchar(24)   PRIMARY KEY,
    paciente_id              varchar(24)   NOT NULL REFERENCES pacientes (id),
    nutricionista_id         varchar(24)   NOT NULL REFERENCES nutricionistas (id),
    numero_version           integer       NOT NULL CHECK (numero_version >= 1),
    estado                   varchar(12)   NOT NULL CHECK (estado IN ('VIGENTE', 'REEMPLAZADO', 'FINALIZADO')),
    vigente_desde            date          NOT NULL,
    vigente_hasta            date,
    recomendaciones_generales varchar(3000),
    plan_anterior_id         varchar(24)   REFERENCES planes_alimentarios (id),
    creado_en                timestamptz   NOT NULL,
    version                  bigint        NOT NULL,
    UNIQUE (paciente_id, numero_version),
    CHECK (vigente_hasta IS NULL OR vigente_hasta >= vigente_desde)
);

CREATE UNIQUE INDEX un_plan_vigente_por_paciente ON planes_alimentarios (paciente_id) WHERE estado = 'VIGENTE';

CREATE TABLE plan_objetivos (
    plan_id  varchar(24)  NOT NULL REFERENCES planes_alimentarios (id) ON DELETE CASCADE,
    posicion integer      NOT NULL CHECK (posicion >= 0),
    objetivo varchar(300) NOT NULL,
    PRIMARY KEY (plan_id, posicion)
);

CREATE TABLE plan_comidas (
    id              varchar(24) PRIMARY KEY,
    plan_id         varchar(24) NOT NULL REFERENCES planes_alimentarios (id) ON DELETE CASCADE,
    posicion        integer     CHECK (posicion >= 0),
    nombre          text        NOT NULL,
    horario         text,
    recomendaciones text,
    UNIQUE (plan_id, posicion) DEFERRABLE INITIALLY DEFERRED
);

CREATE TABLE comida_alimentos (
    comida_id varchar(24)      NOT NULL REFERENCES plan_comidas (id) ON DELETE CASCADE,
    posicion  integer          NOT NULL CHECK (posicion >= 0),
    alimento  text             NOT NULL,
    cantidad  double precision NOT NULL CHECK (cantidad >= 0),
    unidad    text,
    PRIMARY KEY (comida_id, posicion)
);

CREATE TABLE solicitudes_contacto (
    id              varchar(24)  PRIMARY KEY,
    nombre          varchar(120) NOT NULL,
    correo          varchar(254) NOT NULL,
    telefono        varchar(13),
    mensaje         varchar(500) NOT NULL,
    estado          varchar(12)  NOT NULL CHECK (estado IN ('PENDIENTE', 'EN_REVISION', 'RESUELTA')),
    clave_duplicado varchar(64)  NOT NULL UNIQUE,
    creado_en       timestamptz  NOT NULL,
    actualizado_en  timestamptz  NOT NULL
);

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
