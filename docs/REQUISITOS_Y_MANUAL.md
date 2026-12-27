# Especificación de requisitos y manual de usuario

Aplicación académica de una clínica nutricional ficticia. Todos los datos son ficticios y los pagos son simulados.

## Requisitos funcionales verificables

| Id | Requisito | Rol |
|---|---|---|
| RF-01 | Registrarse, iniciar y cerrar sesión, editar el perfil y cambiar la contraseña | todos |
| RF-02 | Consultar servicios, profesionales, blog y enviar una consulta | visitante |
| RF-03 | Consultar disponibilidad, solicitar, reprogramar y cancelar citas | paciente |
| RF-04 | Pagar de forma simulada, ver el historial y los comprobantes | paciente |
| RF-05 | Ver su ficha, mediciones, evolución y plan | paciente |
| RF-06 | Gestionar agenda, bloqueos y ausencias; confirmar, rechazar, registrar asistencia o inasistencia | nutricionista |
| RF-07 | Registrar fichas, evoluciones, correcciones, mediciones y planes de pacientes autorizados | nutricionista |
| RF-08 | Gestionar usuarios, roles, profesionales, asignaciones, servicios, contactos, pagos y auditoría; ver reportes | administrador |

Modalidad demostrativa aislada (solo si se activa, ver `docs/MODALIDAD_DEMOSTRATIVA.md`):

| Id | Requisito | Rol |
|---|---|---|
| RF-09 | Entrar sin contraseña con «Probar como paciente», «Probar como nutricionista» o «Probar como administrador» y obtener un entorno temporal de 30 minutos con datos ficticios | visitante |
| RF-10 | Cambiar de rol dentro del mismo entorno sin extender su vigencia, y cerrar el entorno para liberarlo | visitante |
| RF-11 | Informar de forma distinta que los servicios están iniciándose, que la demostración está suspendida, que la capacidad o la cuota gratuita se agotaron, o que el servicio no está disponible | visitante |

Manual de la modalidad: en la página de inicio de sesión elegir el rol; los formularios admiten solo datos ficticios y se rechazan correos reales, RUT, teléfonos y enlaces. Los pagos son simulados y no se envían correos ni mensajes. El nombre del entorno es de uso interno y no se muestra.

Recordatorios: avisos dentro de la aplicación. No se envían correos, SMS ni WhatsApp.

## Requisitos no funcionales

Separación por microservicio y base de datos; API versionada `/api/v1` documentada con OpenAPI; diseño adaptable de 360 a 1920 px; firma «by Chiguin» con la versión real; costo cero.

## Manual por rol

**Paciente.** *Mis citas → Solicitar nueva cita*: elija servicio, profesional, fecha, hora y motivo. La cita queda «Solicitada» hasta que el profesional la confirme. *Pagar* abre el pago simulado; *Mis pagos* conserva el historial y permite ver o imprimir comprobantes. *Seguimiento* y *Mi plan* muestran mediciones y plan vigente.

**Nutricionista.** *Agenda* filtra por estado y permite confirmar, rechazar, reprogramar y registrar la atención; en *Horarios y bloqueos* define su jornada. *Pacientes* abre la ficha, el seguimiento y el plan de quienes le han sido autorizados.

**Administrador.** *Administración* reúne cuentas, profesionales, asignaciones, servicios, pagos, solicitudes de contacto y auditoría. *Reportes* muestra indicadores agregados sin datos clínicos.

## Reglas sin definir (se conserva el comportamiento actual)

| Tema | Comportamiento actual | Alternativas a decidir |
|---|---|---|
| Citas vencidas sin resolver (X-14) | permanecen «Solicitada» o «Confirmada» | marcar expiradas, pedir resolución al profesional o no hacer nada |
| Devoluciones y multas | no existen; el administrador puede anular un pago | definir política antes de implementar |
| Paciente bloqueado | su perfil clínico sigue «activo» y cuenta como paciente activo en reportes | separar ambos indicadores o sincronizarlos |
