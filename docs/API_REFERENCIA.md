# Referencia de la API REST

Versión 3.0.0 (candidata a 4.0.0). Documentación interactiva (OpenAPI/Swagger) generada por springdoc en cada servicio cuando `NUTRIVIDA_DOCUMENTACION_HABILITADA=true`; en la publicación demostrativa está desactivada y `/v3/api-docs` responde 404. Esta referencia resume las rutas; el contrato exacto, los esquemas y los códigos de error están en Swagger de cada servicio.

Convenciones: prefijo `/api/v1`; JSON; autenticación con `Authorization: Bearer <token>` (RS256 en modo público y demostrativo); errores con `{estado, codigo, mensaje, detalles}`; las operaciones que cambian estado exigen la cabecera `X-Nutrivida-Csrf: 1`. Las rutas `/api/v1/internos/**` solo aceptan tokens internos firmados por otro servicio, con audiencia y permiso específicos, y la pasarela pública las bloquea (404).

## Autenticación (`:8081`)
| Ruta | Descripción | Acceso |
|---|---|---|
| `POST /autenticacion/registro`, `iniciar-sesion`, `refrescar`, `cerrar-sesion`; `GET /autenticacion/yo` | Sesión | público / sesión |
| `/usuarios` (listar, detalle, crear, editar, `PATCH estado`, `PATCH rol`, eliminar) y `PATCH /usuarios/yo/contrasena` | Cuentas | administrador; contraseña propia: sesión |
| `GET /internos/revocaciones` | Consulta de revocación | token interno con `REVOCACIONES_CONSULTAR` |
| `GET /demostracion/estado` | Capacidad y vigencia de la demostración | público (solo con la modalidad activa) |
| `POST /demostracion/sesiones` | Crea un entorno y su sesión (`rol`, `tokenVerificacion`) o cambia de rol dentro del entorno vigente | público con verificación de Turnstile; con sesión de demostración solo cambia de rol |
| `DELETE /demostracion/sesiones/actual` | Libera el entorno y revoca el token | sesión de demostración |

## Clínico (`:8082`)
`/servicios`, `/nutricionistas` (incluye `/yo`), `/pacientes` (incluye `/yo`, asignaciones y planes alimentarios), `/pacientes/{id}/ficha-clinica` (evoluciones y correcciones), `/pacientes/{id}/mediciones`, `/solicitudes-contacto`, `/reportes/pacientes`, `/auditorias`, e internos `/internos/pacientes` y autorizaciones. Acceso por rol: el paciente solo ve lo propio; el nutricionista solo a sus pacientes asignados; el administrador gestiona.

## Agenda (`:8083`)
`/agendas/{nutricionistaId}` (horarios, bloqueos, disponibilidad), `/citas` (solicitar, listar, recordatorios, confirmar, rechazar, cancelar, reprogramar, atención realizada, inasistencia, pagos simulados y comprobantes), `/pagos` (listar, propios, anular) y `/reportes/*` (citas por estado, atenciones por nutricionista, servicios más solicitados, actividad de agenda, eventos de citas, pacientes atendidos).

## Rutas internas de reinicio (solo modalidad demostrativa)
`POST /api/v1/internos/demostracion/{n}/reinicio` en los tres servicios: exige un token interno emitido por autenticación con permiso `DEMOSTRACION_REINICIAR`, y `{n}` debe coincidir con el entorno del token. No es accesible para un visitante (403) ni por la pasarela (404).

## Códigos propios de la modalidad demostrativa
| Estado | Código | Significado |
|---|---|---|
| 403 | `VERIFICACION_REQUERIDA` | Falta o es inválido el desafío de Turnstile al crear un entorno |
| 403 | `NO_DISPONIBLE_EN_DEMOSTRACION` | Escritura sin entorno |
| 413 | | Cuerpo mayor de 64 KB |
| 422 | `DATOS_NO_PERMITIDOS_EN_DEMOSTRACION` | Correo real, RUT, teléfono, enlace o texto largo |
| 429 | | Más de 240 solicitudes por minuto en el entorno |
| 503 | `CAPACIDAD_DEMOSTRACION_AGOTADA` | No quedan entornos libres |
| 503 | `DEMOSTRACION_NO_DISPONIBLE` | No se pudo preparar el entorno (servicio caído o proveedor de verificación sin respuesta); la verificación falla cerrada |
| 503 | `DEMOSTRACION_PAUSADA`, `CUOTA_AGOTADA` | Respuestas de la pasarela de Cloudflare, sin llamar al origen |
