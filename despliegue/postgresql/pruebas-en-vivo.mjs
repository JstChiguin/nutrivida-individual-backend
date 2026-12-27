import { execFileSync } from 'node:child_process';
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const carpetaActual = dirname(fileURLToPath(import.meta.url));
const carpetaSecretos = resolve(process.env.NUTRIVIDA_PG_DIR_SECRETOS ?? join(carpetaActual, '..', '..', 'secretos-postgresql'));
const base = process.env.NUTRIVIDA_PG_URL_WEB ?? 'http://localhost:9280';
const proyecto = process.env.NUTRIVIDA_PG_PROYECTO ?? 'nutrivida-pg-prueba-inst';
const informe = process.argv[2];

if (!/^nutrivida-pg-(prueba|piloto)[a-z0-9-]*$/.test(proyecto) || !/^http:\/\/localhost:\d+$/.test(base)) {
  throw new Error('Estas pruebas modifican datos y solo se admiten sobre un proyecto de prueba local');
}

const leerSecreto = (nombre) => readFileSync(join(carpetaSecretos, nombre), 'utf8').trim();
const resultados = [];
const anotar = (categoria, prueba, correcto, detalle) => resultados.push({ categoria, prueba, correcto, detalle });

async function pedir(ruta, { metodo = 'GET', token, cuerpo, cabeceras = {} } = {}) {
  const respuesta = await fetch(`${base}${ruta}`, {
    method: metodo,
    headers: {
      'X-Nutrivida-Csrf': '1',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(cuerpo ? { 'Content-Type': 'application/json' } : {}),
      ...cabeceras,
    },
    body: cuerpo ? JSON.stringify(cuerpo) : undefined,
  });
  const texto = await respuesta.text();
  let datos = null;
  try { datos = JSON.parse(texto); } catch { datos = null; }
  return { estado: respuesta.status, datos, cabeceras: respuesta.headers };
}

async function ingresar(correo, contrasena = leerSecreto('contrasena_demo')) {
  const { estado, datos } = await pedir('/autenticacion/api/v1/autenticacion/iniciar-sesion', { metodo: 'POST', cuerpo: { correo, contrasena } });
  if (estado !== 200) throw new Error(`No se pudo iniciar sesión con ${correo.split("@")[0]}: ${estado}`);
  return datos.tokenAcceso ?? datos.token;
}

async function probarSeguridad() {
  for (const ruta of ['/agenda/api/v1/citas', '/clinico/api/v1/pacientes', '/autenticacion/api/v1/usuarios']) {
    const { estado } = await pedir(ruta);
    anotar('seguridad', `sin sesión ${ruta}`, estado === 401, estado);
  }
  const alterado = await pedir('/agenda/api/v1/citas', { token: 'eyJhbGciOiJub25lIn0.eyJzdWIiOiJ4Iiwicm9sIjoiQURNSU5JU1RSQURPUiJ9.' });
  anotar('seguridad', 'token sin firma', alterado.estado === 401, alterado.estado);
  for (const ruta of ['/autenticacion/api/v1/internos/revocaciones', '/clinico/api/v1/internos/auditorias', '/agenda/api/v1/internos/auditorias']) {
    const { estado } = await pedir(ruta);
    anotar('seguridad', `ruta interna por la web ${ruta}`, estado === 404, estado);
  }
  const ajeno = await pedir('/clinico/api/v1/servicios', { cabeceras: { Origin: 'http://origen-no-permitido.example' } });
  anotar('seguridad', 'origen no permitido', ajeno.estado === 403 && !ajeno.cabeceras.get('access-control-allow-origin'), ajeno.estado);
  const inicio = await pedir('/');
  for (const cabecera of ['content-security-policy', 'x-frame-options', 'x-content-type-options', 'referrer-policy']) {
    anotar('seguridad', `cabecera ${cabecera}`, Boolean(inicio.cabeceras.get(cabecera)), inicio.cabeceras.get(cabecera) ? 'presente' : 'ausente');
  }
  const estados = [];
  for (let intento = 0; intento < 7; intento += 1) {
    estados.push((await pedir('/autenticacion/api/v1/autenticacion/iniciar-sesion', {
      metodo: 'POST', cuerpo: { correo: 'paciente.090@nutrivida.demo', contrasena: 'ContrasenaErronea1' },
    })).estado);
  }
  anotar('seguridad', 'límite de intentos de ingreso', estados.includes(429) && !estados.includes(200), estados.join(','));
}

async function buscarHorario(token, desde) {
  const servicios = (await pedir('/clinico/api/v1/servicios?texto=Control')).datos.contenido;
  const profesionales = (await pedir('/clinico/api/v1/nutricionistas?texto=Carolina')).datos.contenido;
  const servicioId = servicios[0].id;
  const nutricionistaId = profesionales[0].id;
  for (let dias = desde; dias < desde + 40; dias += 1) {
    const fecha = new Date(Date.now() + dias * 86400000).toISOString().slice(0, 10);
    const { datos } = await pedir(`/agenda/api/v1/agendas/${nutricionistaId}/disponibilidad?servicioId=${servicioId}&fecha=${fecha}&dias=1`, { token });
    const inicio = JSON.stringify(datos).match(/\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(?:\.\d+)?Z/)?.[0];
    if (inicio) return { servicioId, nutricionistaId, inicio };
  }
  throw new Error('No se encontró un horario libre');
}

async function probarConcurrencia() {
  const tokens = [];
  for (let numero = 1; numero <= 10; numero += 1) tokens.push(await ingresar(`paciente.${String(numero).padStart(3, "0")}@nutrivida.demo`));
  const horario = await buscarHorario(tokens[0], 160);
  const reservas = await Promise.all(tokens.map((token) => pedir('/agenda/api/v1/citas', {
    metodo: 'POST', token, cuerpo: { ...horario, motivoConsulta: 'Prueba de concurrencia ficticia' },
  })));
  const creadas = reservas.filter((r) => r.estado === 201);
  anotar('concurrencia', '10 reservas simultáneas del mismo horario', creadas.length === 1 && reservas.every((r) => [201, 409].includes(r.estado)),
    reservas.map((r) => r.estado).join(','));
  if (creadas.length !== 1) return;
  const dueno = tokens[reservas.indexOf(creadas[0])];
  const citaId = creadas[0].datos.id;
  const profesional = await ingresar('carolina.fuentes@nutrivida.demo');
  await pedir(`/agenda/api/v1/citas/${citaId}/confirmacion`, { metodo: 'PATCH', token: profesional });
  const pagos = await Promise.all(Array.from({ length: 8 }, () => pedir(`/agenda/api/v1/citas/${citaId}/pagos`, {
    metodo: 'POST', token: dueno, cuerpo: { metodo: 'TARJETA_SIMULADA' },
  })));
  anotar('concurrencia', '8 pagos simultáneos de la misma cita', pagos.filter((r) => r.estado < 300).length === 1
    && pagos.every((r) => r.estado < 300 || r.estado === 409), pagos.map((r) => r.estado).join(','));
}

async function probarAislamiento() {
  const primero = await ingresar('paciente.001@nutrivida.demo');
  const segundo = await ingresar('paciente.002@nutrivida.demo');
  const profesional = await ingresar('carolina.fuentes@nutrivida.demo');
  const ajenas = (await pedir('/agenda/api/v1/citas?tamano=1', { token: segundo })).datos.contenido;
  const citaAjena = ajenas[0];
  const rechazado = (estado) => [403, 404].includes(estado);
  anotar('aislamiento', 'el segundo paciente tiene citas para la prueba', Boolean(citaAjena), ajenas.length);
  if (!citaAjena) return;
  const intentos = [
    ['paciente lee una cita ajena', `/agenda/api/v1/citas/${citaAjena.id}`, primero],
    ['paciente lee los pagos de una cita ajena', `/agenda/api/v1/citas/${citaAjena.id}/pagos`, primero],
    ['paciente lee la ficha clínica ajena', `/clinico/api/v1/pacientes/${citaAjena.pacienteId}/ficha-clinica`, primero],
    ['paciente lista las cuentas', '/autenticacion/api/v1/usuarios', primero],
    ['paciente lee los reportes', '/agenda/api/v1/reportes/actividad-agenda', primero],
    ['paciente lee la auditoría', '/clinico/api/v1/auditorias', primero],
    ['nutricionista lista las cuentas', '/autenticacion/api/v1/usuarios', profesional],
    ['nutricionista lee todos los pagos', '/agenda/api/v1/pagos', profesional],
    ['nutricionista lee los reportes', '/agenda/api/v1/reportes/actividad-agenda', profesional],
  ];
  for (const [prueba, ruta, token] of intentos) {
    const { estado } = await pedir(ruta, { token });
    anotar('aislamiento', prueba, rechazado(estado), estado);
  }
  const administrador = await ingresar(process.env.NUTRIVIDA_ADMIN_CORREO ?? 'admin@nutrivida.test', leerSecreto('administrador'));
  const pacientes = (await pedir('/clinico/api/v1/pacientes?tamano=100', { token: administrador })).datos.contenido;
  const propios = (await pedir('/clinico/api/v1/pacientes?tamano=100', { token: profesional })).datos.contenido;
  const sinAsignar = pacientes.find((paciente) => !propios.some((propio) => propio.id === paciente.id));
  if (!sinAsignar) {
    anotar('aislamiento', 'existe un paciente no asignado para la prueba', false, 'ninguno');
    return;
  }
  const ficha = await pedir(`/clinico/api/v1/pacientes/${sinAsignar.id}/ficha-clinica`, { token: profesional });
  anotar('aislamiento', 'nutricionista lee la ficha de un paciente no asignado', rechazado(ficha.estado), ficha.estado);
}

async function probarRevocacion() {
  const ingreso = await pedir('/autenticacion/api/v1/autenticacion/iniciar-sesion', {
    metodo: 'POST', cuerpo: { correo: 'paciente.003@nutrivida.demo', contrasena: leerSecreto('contrasena_demo') },
  });
  const token = ingreso.datos.tokenAcceso ?? ingreso.datos.token;
  const cookie = ingreso.cabeceras.get('set-cookie') ?? '';
  const refresco = cookie.split(';')[0];
  anotar('revocación', 'cookie de refresco HttpOnly y SameSite', /HttpOnly/i.test(cookie) && /SameSite/i.test(cookie), 'atributos revisados');
  const cierre = await pedir('/autenticacion/api/v1/autenticacion/cerrar-sesion', { metodo: 'POST', token, cabeceras: { Cookie: refresco } });
  anotar('revocación', 'cierre de sesión', cierre.estado === 204, cierre.estado);
  const renovacion = await pedir('/autenticacion/api/v1/autenticacion/refrescar', { metodo: 'POST', cabeceras: { Cookie: refresco } });
  anotar('revocación', 'la cookie cerrada no renueva la sesión', renovacion.estado === 401, renovacion.estado);
  const comienzo = Date.now();
  const rutas = ['/autenticacion/api/v1/autenticacion/yo', '/agenda/api/v1/citas', '/clinico/api/v1/pacientes'];
  let estados = [];
  do {
    estados = await Promise.all(rutas.map(async (ruta) => (await pedir(ruta, { token })).estado));
    if (estados.every((estado) => estado === 401)) break;
    await new Promise((resolver) => setTimeout(resolver, 3000));
  } while (Date.now() - comienzo < 90000);
  anotar('revocación', 'el token cerrado deja de servir en los tres servicios', estados.every((estado) => estado === 401),
    `${estados.join(',')} tras ${Math.round((Date.now() - comienzo) / 1000)} s`);
}

function comprobarIntegridad() {
  const activas = "('SOLICITADA','CONFIRMADA')";
  const comprobaciones = [
    ['citas activas superpuestas de un nutricionista', `select count(*) from citas a join citas b on a.id < b.id and a.nutricionista_id = b.nutricionista_id and a.inicio < b.fin and b.inicio < a.fin where a.estado in ${activas} and b.estado in ${activas}`],
    ['citas activas superpuestas de un paciente', `select count(*) from citas a join citas b on a.id < b.id and a.paciente_id = b.paciente_id and a.inicio < b.fin and b.inicio < a.fin where a.estado in ${activas} and b.estado in ${activas}`],
    ['citas con más de un pago aprobado', "select count(*) from (select cita_id from pagos where estado = 'APROBADO_SIMULADO' group by cita_id having count(*) > 1) repetidos"],
    ['horarios ocupados por citas canceladas o rechazadas', "select count(*) from ocupaciones_agenda o join citas c on c.id = o.cita_id where c.estado in ('CANCELADA','RECHAZADA')"],
    ['citas sin historial de eventos', 'select count(*) from citas c where not exists (select 1 from cita_eventos e where e.cita_id = c.id)'],
  ];
  for (const [prueba, sql] of comprobaciones) {
    const cantidad = consultar('nutrivida_agenda', sql);
    anotar('integridad', prueba, cantidad === '0', cantidad);
  }
}

const consultar = (baseDatos, sql) => execFileSync('docker', ['exec', `${proyecto}-postgresql-1`, 'psql', '-U', 'postgres', '-At', '-d', baseDatos, '-c', sql], { encoding: 'utf8' }).trim();

function contar() {
  const consulta = consultar;
  return [
    consulta('nutrivida_autenticacion', 'select count(*) from usuarios'),
    consulta('nutrivida_clinico', 'select count(*) from pacientes'),
    consulta('nutrivida_clinico', 'select count(*) from mediciones'),
    consulta('nutrivida_agenda', 'select count(*) from citas'),
    consulta('nutrivida_agenda', 'select count(*) from pagos'),
  ].join('|');
}

async function probarPersistencia() {
  const antes = contar();
  const contenedores = ['postgresql', 'servicio-autenticacion', 'servicio-clinico', 'servicio-agenda', 'frontend'].map((s) => `${proyecto}-${s}-1`);
  execFileSync('docker', ['restart', ...contenedores], { stdio: 'ignore' });
  for (let i = 0; i < 100; i += 1) {
    await new Promise((resolver) => setTimeout(resolver, 3000));
    try {
      await ingresar('paciente.001@nutrivida.demo');
      if ((await pedir('/clinico/api/v1/servicios')).estado === 200 && (await pedir('/agenda/api/v1/citas')).estado === 401) break;
    } catch { continue; }
  }
  const despues = contar();
  anotar('persistencia', 'recuentos tras reiniciar todos los contenedores', antes === despues, `${antes} -> ${despues}`);
}

async function medirRendimiento() {
  const token = await ingresar('paciente.001@nutrivida.demo');
  const administrador = await ingresar(process.env.NUTRIVIDA_ADMIN_CORREO ?? 'admin@nutrivida.test', leerSecreto('administrador'));
  const consultas = [
    ['/', null], ['/clinico/api/v1/servicios', null], ['/clinico/api/v1/nutricionistas', null],
    ['/agenda/api/v1/citas', token], ['/clinico/api/v1/pacientes?tamano=20', administrador], ['/agenda/api/v1/reportes/actividad-agenda', administrador],
  ];
  for (const [ruta, credencial] of consultas) {
    const tiempos = [];
    let fallos = 0;
    for (let ronda = 0; ronda < 10; ronda += 1) {
      await Promise.all(Array.from({ length: 10 }, async () => {
        const comienzo = performance.now();
        const { estado } = await pedir(ruta, { token: credencial });
        tiempos.push(performance.now() - comienzo);
        if (estado !== 200) fallos += 1;
      }));
    }
    tiempos.sort((a, b) => a - b);
    const percentil = (p) => Math.round(tiempos[Math.ceil(tiempos.length * p) - 1]);
    anotar('rendimiento', `100 peticiones, 10 simultáneas: ${ruta}`, fallos === 0, `p50 ${percentil(0.5)} ms, p95 ${percentil(0.95)} ms, fallos ${fallos}`);
  }
}

async function principal() {
  await probarSeguridad();
  await probarAislamiento();
  await probarRevocacion();
  await probarConcurrencia();
  comprobarIntegridad();
  await medirRendimiento();
  await probarPersistencia();
  for (const r of resultados) console.log(`${r.correcto ? 'CORRECTO' : 'FALLO   '} ${r.categoria}: ${r.prueba} [${r.detalle}]`);
  console.log(`Resultado: ${resultados.filter((r) => r.correcto).length}/${resultados.length}`);
  if (informe) writeFileSync(informe, JSON.stringify({ fecha: new Date().toISOString(), resultados }, null, 2));
}

principal().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
