# Diccionario de datos · PostgreSQL

Generado el 16-12-2026 desde el catálogo de las bases reales del entorno local. Las restricciones se transcriben tal como las informa PostgreSQL.

## Modalidad demostrativa aislada (tablas y funciones añadidas el 19-12-2026)

Solo se usan con `nutrivida.demostracion.habilitada=true`. Cada base tiene, además de `public`, los esquemas `demo_plantilla` (semilla de solo lectura) y `demo_01` a `demo_NN` (una copia por visitante, con las mismas tablas).

### `public.entornos_demostracion` (base de autenticación)

| Columna | Descripción |
|---|---|
| `numero` | Número del esquema `demo_NN` (1 a 99), clave primaria |
| `estado` | `LIBRE`, `PREPARANDO` o `EN_USO` |
| `entorno_id` | UUID generado por el servidor; se incluye en el token como `ent` |
| `vence_en`, `reservado_en` | Vencimiento (máximo 30 minutos) e instante de reserva |

### `public.creaciones_demostracion` (base de autenticación)

| Columna | Descripción |
|---|---|
| `id` | UUID, clave primaria |
| `origen` | Identificador de origen del visitante, para el límite por hora |
| `creada_en` | Instante de creación de la sesión |

### `public.demostracion_reiniciar(n)` (las tres bases)

Función `SECURITY DEFINER` con `search_path` fijo. Vacía las tablas de `demo_NN` y las repuebla desde `demo_plantilla` en orden de dependencias. Solo el rol `<base>_app` puede ejecutarla.

## Base `nutrivida_autenticacion`

### `usuarios` — Cuentas y rol

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `correo` | character varying(254) | sí |
| `hash_contrasena` | character varying(100) | sí |
| `nombre_completo` | character varying(120) | sí |
| `rol` | character varying(20) | sí |
| `activo` | boolean | sí |
| `creado_en` | timestamp with time zone | sí |
| `actualizado_en` | timestamp with time zone | sí |
| `ultimo_acceso` | timestamp with time zone | no |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK (((correo)::text = lower((correo)::text)))`
- `CHECK (((rol)::text = ANY ((ARRAY['ADMINISTRADOR'::character varying, 'NUTRICIONISTA'::character varying, 'PACIENTE'::character varying])::text[])))`
- `PRIMARY KEY (id)`
- `UNIQUE (correo)`

### `sesiones_refresco` — Familia de una sesión renovable

| Columna | Tipo | Obligatoria |
|---|---|---|
| `familia` | character varying(36) | sí |
| `usuario_id` | character varying(24) | sí |
| `sesion_expira_en` | timestamp with time zone | sí |
| `huella_credencial` | character varying(32) | no |
| `revocada` | boolean | sí |

Restricciones e índices:

- `FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE CASCADE`
- `PRIMARY KEY (familia)`
- `CREATE INDEX sesiones_por_usuario ON sesiones_refresco USING btree (usuario_id)`
- `CREATE INDEX sesiones_por_vencimiento ON sesiones_refresco USING btree (sesion_expira_en)`

### `tokens_refresco` — Huellas de tokens de refresco rotados

| Columna | Tipo | Obligatoria |
|---|---|---|
| `huella` | character varying(64) | sí |
| `familia` | character varying(36) | sí |
| `creado_en` | timestamp with time zone | sí |
| `usado_en` | timestamp with time zone | no |

Restricciones e índices:

- `FOREIGN KEY (familia) REFERENCES sesiones_refresco(familia) ON DELETE CASCADE`
- `PRIMARY KEY (huella)`
- `CREATE INDEX tokens_refresco_por_familia ON tokens_refresco USING btree (familia)`

### `tokens_revocados` — Tokens de acceso cerrados

| Columna | Tipo | Obligatoria |
|---|---|---|
| `identificador_token` | character varying(64) | sí |
| `usuario_id` | character varying(24) | sí |
| `revocado_en` | timestamp with time zone | sí |
| `expira_en` | timestamp with time zone | sí |

Restricciones e índices:

- `PRIMARY KEY (identificador_token)`
- `CREATE INDEX tokens_revocados_por_vencimiento ON tokens_revocados USING btree (expira_en)`

### `usuarios_invalidados` — Cuentas con tokens anteriores invalidados

| Columna | Tipo | Obligatoria |
|---|---|---|
| `usuario_id` | character varying(24) | sí |
| `desde` | timestamp with time zone | sí |
| `expira_en` | timestamp with time zone | sí |

Restricciones e índices:

- `PRIMARY KEY (usuario_id)`

### `cambios_contrasena` — Marca de cambio de contraseña

| Columna | Tipo | Obligatoria |
|---|---|---|
| `usuario_id` | character varying(24) | sí |
| `desde` | timestamp with time zone | sí |
| `expira_en` | timestamp with time zone | sí |

Restricciones e índices:

- `FOREIGN KEY (usuario_id) REFERENCES usuarios(id) ON DELETE CASCADE`
- `PRIMARY KEY (usuario_id)`

### `intentos_acceso` — Contadores para limitar intentos

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(100) | sí |
| `intentos` | integer | sí |
| `inicio` | timestamp with time zone | sí |
| `expira_en` | timestamp with time zone | sí |

Restricciones e índices:

- `CHECK ((intentos >= 0))`
- `PRIMARY KEY (id)`
- `CREATE INDEX intentos_por_vencimiento ON intentos_acceso USING btree (expira_en)`

### `auditorias` — Bitácora del servicio

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `servicio_origen` | character varying(60) | sí |
| `entidad` | character varying(60) | sí |
| `entidad_id` | character varying(64) | no |
| `operacion` | character varying(60) | sí |
| `usuario_id` | character varying(64) | no |
| `rol` | character varying(20) | no |
| `detalle` | jsonb | sí |
| `fecha` | timestamp with time zone | sí |

Restricciones e índices:

- `PRIMARY KEY (id)`
- `CREATE INDEX auditorias_por_entidad ON auditorias USING btree (entidad, entidad_id)`
- `CREATE INDEX auditorias_por_fecha ON auditorias USING btree (fecha DESC)`
- `CREATE INDEX auditorias_por_usuario ON auditorias USING btree (usuario_id)`

## Base `nutrivida_clinico`

### `servicios` — Prestaciones

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `nombre` | character varying(100) | sí |
| `descripcion` | character varying(500) | sí |
| `categoria` | character varying(60) | sí |
| `duracion_minutos` | integer | sí |
| `precio_referencial` | integer | sí |
| `activo` | boolean | sí |
| `creado_en` | timestamp with time zone | sí |
| `actualizado_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK ((((duracion_minutos >= 15) AND (duracion_minutos <= 180)) AND ((duracion_minutos % 15) = 0)))`
- `CHECK ((char_length((nombre)::text) >= 3))`
- `CHECK (((precio_referencial >= 0) AND (precio_referencial <= 1000000)))`
- `PRIMARY KEY (id)`
- `CREATE UNIQUE INDEX servicios_nombre_unico ON servicios USING btree (lower((nombre)::text))`

### `nutricionistas` — Profesionales

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `usuario_id` | character varying(24) | sí |
| `nombre_completo` | character varying(120) | sí |
| `titulo` | character varying(120) | no |
| `biografia` | character varying(1000) | no |
| `foto_url` | character varying(300) | no |
| `activo` | boolean | sí |
| `creado_en` | timestamp with time zone | sí |
| `actualizado_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `PRIMARY KEY (id)`
- `UNIQUE (usuario_id)`

### `nutricionista_especialidades` — Especialidades

| Columna | Tipo | Obligatoria |
|---|---|---|
| `nutricionista_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `especialidad` | character varying(120) | sí |

Restricciones e índices:

- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (nutricionista_id) REFERENCES nutricionistas(id) ON DELETE CASCADE`
- `PRIMARY KEY (nutricionista_id, posicion)`

### `nutricionista_servicios` — Prestaciones que ofrece cada profesional

| Columna | Tipo | Obligatoria |
|---|---|---|
| `nutricionista_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `servicio_id` | character varying(24) | sí |

Restricciones e índices:

- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (nutricionista_id) REFERENCES nutricionistas(id) ON DELETE CASCADE`
- `FOREIGN KEY (servicio_id) REFERENCES servicios(id)`
- `PRIMARY KEY (nutricionista_id, posicion)`
- `UNIQUE (nutricionista_id, servicio_id) DEFERRABLE INITIALLY DEFERRED`
- `CREATE INDEX nutricionista_servicios_por_servicio ON nutricionista_servicios USING btree (servicio_id)`

### `pacientes` — Perfil de paciente

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `usuario_id` | character varying(24) | sí |
| `nombre_completo` | character varying(120) | sí |
| `rut` | character varying(12) | no |
| `correo` | character varying(254) | sí |
| `telefono` | character varying(13) | no |
| `fecha_nacimiento` | date | no |
| `sexo` | character varying(12) | no |
| `direccion` | character varying(200) | no |
| `activo` | boolean | sí |
| `creado_en` | timestamp with time zone | sí |
| `actualizado_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK (((sexo)::text = ANY ((ARRAY['FEMENINO'::character varying, 'MASCULINO'::character varying, 'OTRO'::character varying, 'NO_INFORMA'::character varying])::text[])))`
- `PRIMARY KEY (id)`
- `UNIQUE (rut)`
- `UNIQUE (usuario_id)`
- `CREATE INDEX pacientes_por_creacion ON pacientes USING btree (creado_en)`

### `paciente_nutricionistas` — Profesionales autorizados por paciente

| Columna | Tipo | Obligatoria |
|---|---|---|
| `paciente_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `nutricionista_id` | character varying(24) | sí |

Restricciones e índices:

- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (nutricionista_id) REFERENCES nutricionistas(id)`
- `FOREIGN KEY (paciente_id) REFERENCES pacientes(id) ON DELETE CASCADE`
- `PRIMARY KEY (paciente_id, posicion)`
- `UNIQUE (paciente_id, nutricionista_id) DEFERRABLE INITIALLY DEFERRED`
- `CREATE INDEX paciente_nutricionistas_por_nutricionista ON paciente_nutricionistas USING btree (nutricionista_id)`

### `fichas_clinicas` — Ficha de un paciente

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `paciente_id` | character varying(24) | sí |
| `nutricionista_responsable_id` | character varying(24) | sí |
| `fecha_apertura` | timestamp with time zone | sí |
| `motivo_consulta` | character varying(1000) | sí |
| `registra_antecedentes` | boolean | sí |
| `habitos_alimentarios` | character varying(2000) | no |
| `actividad_nivel` | character varying(12) | no |
| `actividad_descripcion` | text | no |
| `actividad_sesiones_por_semana` | integer | no |
| `registra_actividad_fisica` | boolean | sí |
| `evaluacion` | character varying(3000) | no |
| `diagnostico_nutricional` | character varying(1000) | no |
| `plan_intervencion` | character varying(3000) | no |
| `indicaciones` | character varying(3000) | no |
| `estado` | character varying(8) | sí |
| `actualizado_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK (((actividad_nivel)::text = ANY ((ARRAY['SEDENTARIO'::character varying, 'LIGERO'::character varying, 'MODERADO'::character varying, 'INTENSO'::character varying])::text[])))`
- `CHECK ((actividad_sesiones_por_semana >= 0))`
- `CHECK (((estado)::text = ANY ((ARRAY['ABIERTA'::character varying, 'CERRADA'::character varying])::text[])))`
- `FOREIGN KEY (nutricionista_responsable_id) REFERENCES nutricionistas(id)`
- `FOREIGN KEY (paciente_id) REFERENCES pacientes(id)`
- `PRIMARY KEY (id)`
- `UNIQUE (paciente_id)`

### `evoluciones` — Atenciones y correcciones

| Columna | Tipo | Obligatoria |
|---|---|---|
| `ficha_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `identificador` | character varying(36) | sí |
| `fecha` | timestamp with time zone | sí |
| `nutricionista_id` | character varying(24) | sí |
| `cita_id` | character varying(24) | no |
| `descripcion` | character varying(3000) | sí |
| `indicaciones` | character varying(3000) | no |
| `corrige_evolucion_id` | character varying(36) | no |
| `motivo_correccion` | character varying(500) | no |
| `corregida` | boolean | sí |

Restricciones e índices:

- `CHECK (((corrige_evolucion_id IS NULL) = (motivo_correccion IS NULL)))`
- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (corrige_evolucion_id) REFERENCES evoluciones(identificador) DEFERRABLE INITIALLY DEFERRED`
- `FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas(id) ON DELETE CASCADE`
- `FOREIGN KEY (nutricionista_id) REFERENCES nutricionistas(id)`
- `PRIMARY KEY (ficha_id, posicion)`
- `UNIQUE (corrige_evolucion_id)`
- `UNIQUE (identificador)`

### `correcciones_ficha` — Historial de cambios de la ficha

| Columna | Tipo | Obligatoria |
|---|---|---|
| `ficha_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `fecha` | timestamp with time zone | sí |
| `usuario_id` | character varying(24) | sí |
| `motivo` | character varying(500) | sí |
| `valor_anterior` | text | sí |

Restricciones e índices:

- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (ficha_id) REFERENCES fichas_clinicas(id) ON DELETE CASCADE`
- `PRIMARY KEY (ficha_id, posicion)`

### `mediciones` — Mediciones corporales

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `paciente_id` | character varying(24) | sí |
| `nutricionista_id` | character varying(24) | sí |
| `fecha` | timestamp with time zone | sí |
| `peso_kg` | double precision | sí |
| `estatura_cm` | double precision | sí |
| `imc` | double precision | sí |
| `cintura_cm` | double precision | no |
| `observaciones` | character varying(1000) | no |
| `estado` | character varying(8) | sí |
| `motivo_anulacion` | character varying(500) | no |
| `creado_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK ((((estado)::text = 'ANULADA'::text) OR (motivo_anulacion IS NULL)))`
- `CHECK (((cintura_cm >= (20)::double precision) AND (cintura_cm <= (250)::double precision)))`
- `CHECK (((estado)::text = ANY ((ARRAY['VIGENTE'::character varying, 'ANULADA'::character varying])::text[])))`
- `CHECK (((estatura_cm >= (40)::double precision) AND (estatura_cm <= (250)::double precision)))`
- `CHECK ((imc > (0)::double precision))`
- `CHECK (((peso_kg >= (2)::double precision) AND (peso_kg <= (400)::double precision)))`
- `FOREIGN KEY (nutricionista_id) REFERENCES nutricionistas(id)`
- `FOREIGN KEY (paciente_id) REFERENCES pacientes(id)`
- `PRIMARY KEY (id)`
- `CREATE INDEX mediciones_por_paciente ON mediciones USING btree (paciente_id, fecha)`

### `medicion_otras` — Mediciones adicionales

| Columna | Tipo | Obligatoria |
|---|---|---|
| `medicion_id` | character varying(24) | sí |
| `nombre` | character varying(120) | sí |
| `valor` | double precision | sí |

Restricciones e índices:

- `FOREIGN KEY (medicion_id) REFERENCES mediciones(id) ON DELETE CASCADE`
- `PRIMARY KEY (medicion_id, nombre)`

### `planes_alimentarios` — Versiones del plan

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `paciente_id` | character varying(24) | sí |
| `nutricionista_id` | character varying(24) | sí |
| `numero_version` | integer | sí |
| `estado` | character varying(12) | sí |
| `vigente_desde` | date | sí |
| `vigente_hasta` | date | no |
| `recomendaciones_generales` | character varying(3000) | no |
| `plan_anterior_id` | character varying(24) | no |
| `creado_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK (((vigente_hasta IS NULL) OR (vigente_hasta >= vigente_desde)))`
- `CHECK (((estado)::text = ANY ((ARRAY['VIGENTE'::character varying, 'REEMPLAZADO'::character varying, 'FINALIZADO'::character varying])::text[])))`
- `CHECK ((numero_version >= 1))`
- `FOREIGN KEY (nutricionista_id) REFERENCES nutricionistas(id)`
- `FOREIGN KEY (paciente_id) REFERENCES pacientes(id)`
- `FOREIGN KEY (plan_anterior_id) REFERENCES planes_alimentarios(id)`
- `PRIMARY KEY (id)`
- `UNIQUE (paciente_id, numero_version)`
- `CREATE UNIQUE INDEX un_plan_vigente_por_paciente ON planes_alimentarios USING btree (paciente_id) WHERE ((estado)::text = 'VIGENTE'::text)`

### `plan_objetivos` — Objetivos del plan

| Columna | Tipo | Obligatoria |
|---|---|---|
| `plan_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `objetivo` | character varying(300) | sí |

Restricciones e índices:

- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (plan_id) REFERENCES planes_alimentarios(id) ON DELETE CASCADE`
- `PRIMARY KEY (plan_id, posicion)`

### `plan_comidas` — Comidas del plan

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `plan_id` | character varying(24) | sí |
| `posicion` | integer | no |
| `nombre` | text | sí |
| `horario` | text | no |
| `recomendaciones` | text | no |

Restricciones e índices:

- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (plan_id) REFERENCES planes_alimentarios(id) ON DELETE CASCADE`
- `PRIMARY KEY (id)`
- `UNIQUE (plan_id, posicion) DEFERRABLE INITIALLY DEFERRED`

### `comida_alimentos` — Alimentos de cada comida

| Columna | Tipo | Obligatoria |
|---|---|---|
| `comida_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `alimento` | text | sí |
| `cantidad` | double precision | sí |
| `unidad` | text | no |

Restricciones e índices:

- `CHECK ((cantidad >= (0)::double precision))`
- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (comida_id) REFERENCES plan_comidas(id) ON DELETE CASCADE`
- `PRIMARY KEY (comida_id, posicion)`

### `solicitudes_contacto` — Formulario público

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `nombre` | character varying(120) | sí |
| `correo` | character varying(254) | sí |
| `telefono` | character varying(13) | no |
| `mensaje` | character varying(500) | sí |
| `estado` | character varying(12) | sí |
| `clave_duplicado` | character varying(64) | sí |
| `creado_en` | timestamp with time zone | sí |
| `actualizado_en` | timestamp with time zone | sí |

Restricciones e índices:

- `CHECK (((estado)::text = ANY ((ARRAY['PENDIENTE'::character varying, 'EN_REVISION'::character varying, 'RESUELTA'::character varying])::text[])))`
- `PRIMARY KEY (id)`
- `UNIQUE (clave_duplicado)`

### `auditorias` — Bitácora del servicio

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `servicio_origen` | character varying(60) | sí |
| `entidad` | character varying(60) | sí |
| `entidad_id` | character varying(64) | no |
| `operacion` | character varying(60) | sí |
| `usuario_id` | character varying(64) | no |
| `rol` | character varying(20) | no |
| `detalle` | jsonb | sí |
| `fecha` | timestamp with time zone | sí |

Restricciones e índices:

- `PRIMARY KEY (id)`
- `CREATE INDEX auditorias_por_entidad ON auditorias USING btree (entidad, entidad_id)`
- `CREATE INDEX auditorias_por_fecha ON auditorias USING btree (fecha DESC)`
- `CREATE INDEX auditorias_por_usuario ON auditorias USING btree (usuario_id)`

## Base `nutrivida_agenda`

### `agendas` — Agenda de un profesional

| Columna | Tipo | Obligatoria |
|---|---|---|
| `nutricionista_id` | character varying(24) | sí |
| `activa` | boolean | sí |
| `actualizada_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `PRIMARY KEY (nutricionista_id)`

### `agenda_horarios` — Jornada semanal

| Columna | Tipo | Obligatoria |
|---|---|---|
| `nutricionista_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `dia` | character varying(9) | sí |
| `hora_inicio` | character varying(5) | sí |
| `hora_fin` | character varying(5) | sí |

Restricciones e índices:

- `CHECK (((hora_fin)::text > (hora_inicio)::text))`
- `CHECK (((dia)::text = ANY ((ARRAY['MONDAY'::character varying, 'TUESDAY'::character varying, 'WEDNESDAY'::character varying, 'THURSDAY'::character varying, 'FRIDAY'::character varying, 'SATURDAY'::character varying, 'SUNDAY'::character varying])::text[])))`
- `CHECK (((hora_fin)::text ~ '^([01][0-9]\|2[0-3]):[0-5][0-9]$'::text))`
- `CHECK (((hora_inicio)::text ~ '^([01][0-9]\|2[0-3]):[0-5][0-9]$'::text))`
- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (nutricionista_id) REFERENCES agendas(nutricionista_id) ON DELETE CASCADE`
- `PRIMARY KEY (nutricionista_id, posicion)`

### `agenda_bloqueos` — Bloqueos y ausencias

| Columna | Tipo | Obligatoria |
|---|---|---|
| `nutricionista_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `identificador` | character varying(36) | sí |
| `inicio` | timestamp with time zone | sí |
| `fin` | timestamp with time zone | sí |
| `motivo` | text | no |
| `tipo` | character varying(8) | sí |

Restricciones e índices:

- `CHECK ((fin > inicio))`
- `CHECK ((posicion >= 0))`
- `CHECK (((tipo)::text = ANY ((ARRAY['BLOQUEO'::character varying, 'AUSENCIA'::character varying])::text[])))`
- `FOREIGN KEY (nutricionista_id) REFERENCES agendas(nutricionista_id) ON DELETE CASCADE`
- `PRIMARY KEY (nutricionista_id, posicion)`

### `citas` — Citas

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `paciente_id` | character varying(24) | sí |
| `nombre_paciente` | character varying(120) | sí |
| `nutricionista_id` | character varying(24) | sí |
| `nombre_nutricionista` | character varying(120) | sí |
| `servicio_id` | character varying(24) | sí |
| `nombre_servicio` | character varying(100) | sí |
| `duracion_minutos` | integer | sí |
| `precio_referencial` | integer | sí |
| `inicio` | timestamp with time zone | sí |
| `fin` | timestamp with time zone | sí |
| `motivo_consulta` | text | sí |
| `estado` | character varying(12) | sí |
| `creada_en` | timestamp with time zone | sí |
| `actualizada_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK ((fin > inicio))`
- `CHECK ((duracion_minutos > 0))`
- `CHECK (((estado)::text = ANY ((ARRAY['SOLICITADA'::character varying, 'CONFIRMADA'::character varying, 'RECHAZADA'::character varying, 'CANCELADA'::character varying, 'REALIZADA'::character varying, 'INASISTENCIA'::character varying])::text[])))`
- `CHECK ((precio_referencial >= 0))`
- `PRIMARY KEY (id)`
- `EXCLUDE USING gist (paciente_id WITH =, tstzrange(inicio, fin) WITH &&) WHERE (((estado)::text = ANY ((ARRAY['SOLICITADA'::character varying, 'CONFIRMADA'::character varying])::text[])))`
- `CREATE INDEX citas_por_estado ON citas USING btree (estado, inicio)`
- `CREATE INDEX citas_por_inicio ON citas USING btree (inicio)`
- `CREATE INDEX citas_por_nutricionista ON citas USING btree (nutricionista_id, inicio)`
- `CREATE INDEX citas_por_paciente ON citas USING btree (paciente_id, inicio)`

### `cita_eventos` — Historial de estados

| Columna | Tipo | Obligatoria |
|---|---|---|
| `cita_id` | character varying(24) | sí |
| `posicion` | integer | sí |
| `evento` | character varying(20) | sí |
| `estado` | character varying(12) | sí |
| `fecha` | timestamp with time zone | sí |
| `usuario_id` | character varying(64) | no |
| `detalle` | text | no |

Restricciones e índices:

- `CHECK (((estado)::text = ANY ((ARRAY['SOLICITADA'::character varying, 'CONFIRMADA'::character varying, 'RECHAZADA'::character varying, 'CANCELADA'::character varying, 'REALIZADA'::character varying, 'INASISTENCIA'::character varying])::text[])))`
- `CHECK (((evento)::text = ANY ((ARRAY['SOLICITUD'::character varying, 'CONFIRMACION'::character varying, 'RECHAZO'::character varying, 'CANCELACION'::character varying, 'REPROGRAMACION'::character varying, 'ATENCION_REALIZADA'::character varying, 'INASISTENCIA'::character varying])::text[])))`
- `CHECK ((posicion >= 0))`
- `FOREIGN KEY (cita_id) REFERENCES citas(id) ON DELETE CASCADE`
- `PRIMARY KEY (cita_id, posicion)`

### `ocupaciones_agenda` — Bloques de 15 minutos reservados

| Columna | Tipo | Obligatoria |
|---|---|---|
| `nutricionista_id` | character varying(24) | sí |
| `bloque_inicio` | timestamp with time zone | sí |
| `cita_id` | character varying(24) | sí |

Restricciones e índices:

- `FOREIGN KEY (cita_id) REFERENCES citas(id) ON DELETE CASCADE`
- `PRIMARY KEY (nutricionista_id, bloque_inicio)`
- `CREATE INDEX ocupaciones_por_cita ON ocupaciones_agenda USING btree (cita_id)`

### `pagos` — Pagos simulados y comprobantes

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `cita_id` | character varying(24) | sí |
| `monto` | integer | sí |
| `estado` | character varying(18) | sí |
| `metodo` | character varying(22) | sí |
| `comprobante_numero` | character varying(32) | no |
| `comprobante_emitido_en` | timestamp with time zone | no |
| `comprobante_glosa` | character varying(120) | no |
| `creado_en` | timestamp with time zone | sí |
| `version` | bigint | sí |

Restricciones e índices:

- `CHECK ((((estado)::text = 'RECHAZADO_SIMULADO'::text) = (comprobante_numero IS NULL)))`
- `CHECK (((estado)::text = ANY ((ARRAY['APROBADO_SIMULADO'::character varying, 'RECHAZADO_SIMULADO'::character varying, 'ANULADO'::character varying])::text[])))`
- `CHECK (((metodo)::text = ANY ((ARRAY['TARJETA_SIMULADA'::character varying, 'TRANSFERENCIA_SIMULADA'::character varying, 'EFECTIVO_SIMULADO'::character varying])::text[])))`
- `CHECK ((monto >= 0))`
- `FOREIGN KEY (cita_id) REFERENCES citas(id)`
- `PRIMARY KEY (id)`
- `UNIQUE (comprobante_numero)`
- `CREATE INDEX pagos_por_cita ON pagos USING btree (cita_id, creado_en DESC)`
- `CREATE INDEX pagos_por_fecha ON pagos USING btree (creado_en)`
- `CREATE UNIQUE INDEX un_pago_aprobado_por_cita ON pagos USING btree (cita_id) WHERE ((estado)::text = 'APROBADO_SIMULADO'::text)`

### `auditorias` — Bitácora del servicio

| Columna | Tipo | Obligatoria |
|---|---|---|
| `id` | character varying(24) | sí |
| `servicio_origen` | character varying(60) | sí |
| `entidad` | character varying(60) | sí |
| `entidad_id` | character varying(64) | no |
| `operacion` | character varying(60) | sí |
| `usuario_id` | character varying(64) | no |
| `rol` | character varying(20) | no |
| `detalle` | jsonb | sí |
| `fecha` | timestamp with time zone | sí |

Restricciones e índices:

- `PRIMARY KEY (id)`
- `CREATE INDEX auditorias_por_entidad ON auditorias USING btree (entidad, entidad_id)`
- `CREATE INDEX auditorias_por_fecha ON auditorias USING btree (fecha DESC)`
- `CREATE INDEX auditorias_por_usuario ON auditorias USING btree (usuario_id)`
