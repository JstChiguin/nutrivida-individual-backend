# Diagramas de la edición individual (PostgreSQL)

## Arquitectura y flujo de datos

```mermaid
flowchart TD
    N[Navegador · React] --> X[Nginx 127.0.0.1:9180]
    X --> A[Autenticación :8081]
    X --> C[Clínico :8082]
    X --> G[Agenda :8083]
    A --> PA[(nutrivida_autenticacion)]
    C --> PC[(nutrivida_clinico)]
    G --> PG[(nutrivida_agenda)]
    A -- perfil al registrar --> C
    C -- revocación y auditoría --> A
    C -- auditoría --> G
    G -- revocación --> A
    G -- prestación y profesional --> C
```

## Componentes (modalidad demostrativa y piloto gratuito)

```mermaid
flowchart LR
    V[Visitante] --> CF[Cloudflare Pages · React y pasarela]
    V -. desafío .-> TS[Turnstile]
    CF -- secreto de pasarela --> AU[Render · autenticación]
    CF -- secreto de pasarela --> CL[Render · clínico]
    CF -- secreto de pasarela --> AG[Render · agenda]
    AU -- verifica el desafío en el servidor --> TS
    AU -- token interno de reinicio --> CL
    AU -- token interno de reinicio --> AG
    AU --> N1[(Neon · autenticación)]
    CL --> N2[(Neon · clínico)]
    AG --> N3[(Neon · agenda)]
```

## Estados de un entorno demostrativo

```mermaid
stateDiagram-v2
    [*] --> LIBRE
    LIBRE --> PREPARANDO: reserva
    PREPARANDO --> EN_USO: reinicio de los tres esquemas
    PREPARANDO --> LIBRE: falla un servicio
    PREPARANDO --> LIBRE: más de 120 s
    EN_USO --> LIBRE: cierre del visitante
    EN_USO --> LIBRE: vence a los 30 minutos
```

## Modelo relacional

```mermaid
erDiagram
    usuarios ||--o{ sesiones_refresco : tiene
    sesiones_refresco ||--o{ tokens_refresco : rota
    usuarios ||--o{ cambios_contrasena : registra
    pacientes ||--o{ paciente_nutricionistas : autoriza
    nutricionistas ||--o{ paciente_nutricionistas : atiende
    nutricionistas ||--o{ nutricionista_servicios : ofrece
    servicios ||--o{ nutricionista_servicios : asignado
    servicios ||--o{ servicio_incluye : detalla
    pacientes ||--o| fichas_clinicas : posee
    fichas_clinicas ||--o{ evoluciones : acumula
    fichas_clinicas ||--o{ correcciones_ficha : conserva
    pacientes ||--o{ mediciones : registra
    pacientes ||--o{ planes_alimentarios : versiona
    planes_alimentarios ||--o{ plan_comidas : contiene
    plan_comidas ||--o{ comida_alimentos : detalla
    citas ||--o{ cita_eventos : historial
    citas ||--o{ ocupaciones_agenda : ocupa
    citas ||--o{ pagos : cobra
    agendas ||--o{ agenda_horarios : define
    agendas ||--o{ agenda_bloqueos : bloquea
```

Las relaciones entre bases de servicios distintos se guardan como identificadores y se validan por HTTP.

## Secuencia: sesión

```mermaid
sequenceDiagram
    participant N as Navegador
    participant A as Autenticación
    participant D as PostgreSQL
    N->>A: Correo y contraseña
    A->>D: Límite de intentos y cuenta
    A->>D: Sesión, huella y auditoría
    A-->>N: Token de 15 min y cookie HttpOnly
    N->>A: Refrescar (cookie y CSRF)
    A->>D: Rota el token de refresco
    N->>A: Cerrar sesión
    A->>D: Revoca token y sesión
```

## Secuencia: reserva y pago simulado

```mermaid
sequenceDiagram
    participant P as Paciente
    participant G as Agenda
    participant C as Clínico
    participant D as PostgreSQL
    P->>G: Consulta disponibilidad
    G->>C: Prestación y profesional
    P->>P: Revisa y confirma
    P->>G: Solicita la cita
    G->>D: Cita y ocupaciones únicas
    G-->>P: Solicitada o conflicto 409
    P->>G: Pago simulado
    G->>D: Un pago aprobado por cita
    G-->>P: Comprobante ficticio
```

## Seguridad en capas

```mermaid
flowchart LR
    R[Petición] --> J{Token válido y no revocado}
    J -- no --> E1[401]
    J -- sí --> Rol{Rol permitido}
    Rol -- no --> E2[403]
    Rol -- sí --> Prop{Recurso propio o autorizado}
    Prop -- no --> E3[403 o 404]
    Prop -- sí --> BD[(Identidad de aplicación sin permisos de esquema)]
```

## Claves y tokens con RS256 (rama candidata)

```mermaid
flowchart LR
  subgraph AUT[servicio-autenticacion]
    KU[(clave privada de usuarios)]
    KIA[(privada interna autenticación)]
  end
  subgraph CLI[servicio-clinico]
    KIC[(privada interna clínico)]
  end
  subgraph AGE[servicio-agenda]
    KIG[(privada interna agenda)]
  end
  PU[(pública de usuarios)]
  KU -- firma tokens de usuario --> T1[token RS256 audiencia nutrivida-usuarios]
  T1 --> CLI
  T1 --> AGE
  PU -. verifica .-> CLI
  PU -. verifica .-> AGE
  KIC -- token interno audiencia = destino, permisos --> AUT
  KIG -- token interno --> AUT
  KIA -- token interno PACIENTES_CREAR --> CLI
```

## Secuencia: comunicación interna con permiso específico

```mermaid
sequenceDiagram
  participant V as Visitante
  participant A as servicio-autenticacion
  participant C as servicio-clinico
  participant G as servicio-agenda
  V->>A: POST /api/v1/demostracion/sesiones {rol}
  A->>A: limites de creación y reserva de un entorno (FOR UPDATE SKIP LOCKED)
  A->>C: reinicio demo_NN (token interno, permiso DEMOSTRACION_REINICIAR, inquilino NN)
  A->>G: reinicio demo_NN
  A->>A: reinicia su propio esquema demo_NN
  A-->>V: token RS256 con inq y ent, vigencia máxima 30 min
  V->>C: solicitudes con el token (search_path = demo_NN)
  V->>A: DELETE /api/v1/demostracion/sesiones/actual
  A->>A: libera el entorno y revoca el token
```

Secuencia de la modalidad demostrativa aislada (19-12-2026).

```mermaid
sequenceDiagram
  participant G as servicio-agenda
  participant A as servicio-autenticacion
  G->>G: firma token interno (RS256, kid agenda, aud autenticación, permisos, 60 s)
  G->>A: GET /internos/revocaciones con Bearer
  A->>A: busca clave por kid, comprueba emisor, audiencia, propósito y vigencia
  A->>A: permisos concedidos = solicitados ∩ permitidos al emisor
  alt permiso REVOCACIONES_CONSULTAR concedido
    A-->>G: 200 {revocado}
  else sin permiso o clave no registrada
    A-->>G: 401 o 403
  end
```
