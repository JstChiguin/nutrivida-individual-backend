# Arquitectura y modelo de datos · etapa PostgreSQL

NutriVida comenzó con MySQL, adoptó MongoDB para reutilizar el proyecto en otra asignatura y, en su evolución individual, adopta PostgreSQL por criterio técnico propio: los datos son relacionales y las reglas de citas y pagos se expresan mejor como restricciones. PostgreSQL no hace por sí solo que la aplicación sea segura y no implica certificación sanitaria alguna.

## Componentes

```mermaid
flowchart LR
  N[Navegador] --> W[nginx + React]
  W -->|/autenticacion| A[Autenticación 8081]
  W -->|/clinico| C[Clínico 8082]
  W -->|/agenda| G[Agenda 8083]
  C -->|revocaciones, auditorías| A
  G -->|revocaciones| A
  G -->|catálogo, pacientes, profesionales| C
  A -->|crear perfil| C
  C -->|auditorías| G
  A --> DA[(nutrivida_autenticacion)]
  C --> DC[(nutrivida_clinico)]
  G --> DG[(nutrivida_agenda)]
```

Una instancia de PostgreSQL 17 con tres bases. Cada base tiene cuatro identidades (migrador, aplicación, respaldo, restauración) y ninguna puede conectarse a otra base. Los servicios solo se comunican por API.

## Relaciones

Autenticación:

```mermaid
erDiagram
  usuarios ||--o{ sesiones_refresco : abre
  sesiones_refresco ||--o{ tokens_refresco : rota
  usuarios ||--o| cambios_contrasena : marca
```

`tokens_revocados`, `usuarios_invalidados`, `intentos_acceso` y `auditorias` son independientes y los tres primeros tienen vencimiento.

Clínico:

```mermaid
erDiagram
  nutricionistas ||--o{ nutricionista_servicios : ofrece
  servicios ||--o{ nutricionista_servicios : es_ofrecido
  nutricionistas ||--o{ nutricionista_especialidades : tiene
  pacientes ||--o{ paciente_nutricionistas : autoriza
  nutricionistas ||--o{ paciente_nutricionistas : atiende
  pacientes ||--o| fichas_clinicas : tiene
  fichas_clinicas ||--o{ evoluciones : registra
  fichas_clinicas ||--o{ correcciones_ficha : conserva
  pacientes ||--o{ mediciones : mide
  pacientes ||--o{ planes_alimentarios : recibe
  planes_alimentarios ||--o{ plan_comidas : contiene
  plan_comidas ||--o{ comida_alimentos : contiene
```

Agenda:

```mermaid
erDiagram
  agendas ||--o{ agenda_horarios : define
  agendas ||--o{ agenda_bloqueos : bloquea
  citas ||--o{ cita_eventos : historial
  citas ||--o{ ocupaciones_agenda : reserva
  citas ||--o{ pagos : registra
```

Entre bases no hay claves foráneas: `citas.paciente_id` o `nutricionistas.usuario_id` son referencias que validan los servicios. El detalle de columnas está en [DICCIONARIO_DE_DATOS.md](DICCIONARIO_DE_DATOS.md).

## Modalidad demostrativa: esquemas, permisos y ciclo de vida

Con la modalidad activa, cada una de las tres bases contiene además de `public`:

| Esquema | Contenido | Quién escribe |
|---|---|---|
| `demo_plantilla` | Copia de las tablas con datos ficticios | Solo el aprovisionamiento (rol de migración); el rol de ejecución solo lee |
| `demo_01` a `demo_NN` | Una copia por visitante | Rol de ejecución, con las sentencias de datos |
| `public` | Datos de la modalidad habitual y, en autenticación, `entornos_demostracion` y `creaciones_demostracion` | La modalidad habitual no cambia |

Permisos: el rol de migración es propietario de la base y de los esquemas y ejecuta Flyway y el aprovisionamiento; el rol de ejecución (`<base>_app`) no es superusuario ni crea roles, bases o esquemas, y solo recibe permisos de datos. La función `public.demostracion_reiniciar(n)` es `SECURITY DEFINER` con `search_path` fijo y solo la ejecuta `<base>_app`.

Aislamiento: un envoltorio del `DataSource` ejecuta `SET search_path TO demo_NN` al entregar cada conexión según el entorno del token; sin entorno el camino es `demo_plantilla`. Nunca incluye `public`, por lo que el visitante no ve datos de la modalidad habitual. Por eso se exige conexión directa a PostgreSQL.

Ciclo de vida de un entorno: LIBRE → PREPARANDO (reserva con `FOR UPDATE SKIP LOCKED`; si supera 120 s se recupera) → EN_USO (vigencia máxima de 30 minutos, sin renovación) → LIBRE al cerrar o vencer. Al reservarlo se reinician los tres esquemas desde la plantilla, de modo que el siguiente visitante recibe datos limpios. Si falla un servicio, el entorno vuelve a LIBRE y se responde 503.

## Decisiones de integridad y concurrencia

| Regla | Mecanismo |
|---|---|
| Sin doble reserva de un profesional | clave primaria `(nutricionista_id, bloque_inicio)` en bloques de 15 minutos |
| Un paciente sin citas activas superpuestas | restricción de exclusión sobre el rango horario |
| Un solo pago aprobado por cita | índice único parcial y bloqueo de fila |
| Un solo plan vigente por paciente | índice único parcial |
| Escrituras simultáneas | columna `version`, bloqueo pesimista en citas y pagos; los conflictos responden 409 |
| Vencimiento de datos temporales | tarea cada 15 minutos (antes, índices TTL de MongoDB) |

`pagada` se calcula desde los pagos; no se duplica. La única columna JSONB es `auditorias.detalle`, cuyo contenido varía según la operación. Los nombres de paciente, profesional y servicio se copian en la cita a propósito, como fotografía histórica.

No existe atomicidad entre bases: la agenda consulta al servicio clínico fuera de la transacción local y las llamadas posteriores pueden fallar de forma independiente.

## Esquema

Flyway aplica `V1__esquema_*.sql` con la identidad migradora antes de arrancar cada servicio; `afterMigrate.sql` retira a la aplicación la posibilidad de modificar la bitácora. Hibernate solo valida.

Desde la migración V2 (17-12-2026), `servicios` incorpora `dirigido_a`, `desarrollo` y `preparacion`, y la tabla hija `servicio_incluye` guarda en orden lo que incluye cada prestación. Los diagramas están en `DIAGRAMAS.md`.
