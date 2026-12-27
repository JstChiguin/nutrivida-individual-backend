import { spawnSync } from 'node:child_process';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const carpetaActual = dirname(fileURLToPath(import.meta.url));
const raiz = join(carpetaActual, '..', '..');
const proyecto = process.env.NUTRIVIDA_PG_PROYECTO ?? 'nutrivida-pg';
const puertoWeb = process.env.NUTRIVIDA_PG_PUERTO_WEB ?? '9180';
const base = `http://localhost:${puertoWeb}`;
const rutaCatalogo = '/clinico/api/v1/servicios';
const puertosDirectos = [
  process.env.NUTRIVIDA_PG_PUERTO_AUTENTICACION ?? '9181',
  process.env.NUTRIVIDA_PG_PUERTO_CLINICO ?? '9182',
  process.env.NUTRIVIDA_PG_PUERTO_AGENDA ?? '9183',
];

function ejecutar(programa, argumentos, entorno = {}) {
  const resultado = spawnSync(programa, argumentos, { cwd: raiz, stdio: 'inherit', env: { ...process.env, ...entorno } });
  if (resultado.status !== 0) {
    throw new Error(`Falló: ${programa} ${argumentos.join(' ')}`);
  }
}

async function responde(direccion) {
  try {
    return (await fetch(direccion, { signal: AbortSignal.timeout(5000) })).ok;
  } catch {
    return false;
  }
}

async function esperarServicios() {
  const direcciones = [`${base}${rutaCatalogo}`, ...puertosDirectos.map((puerto) => `http://localhost:${puerto}/v3/api-docs`)];
  const limite = Date.now() + 300000;
  while (Date.now() < limite) {
    if ((await Promise.all(direcciones.map(responde))).every(Boolean)) return;
    await new Promise((continuar) => setTimeout(continuar, 3000));
  }
  throw new Error('Los servicios no respondieron a tiempo; revise los registros con docker compose logs');
}

async function principal() {
  ejecutar(process.execPath, [join(carpetaActual, 'preparar-secretos.mjs')]);
  ejecutar('docker', ['compose', '-p', proyecto, '-f', join(carpetaActual, 'docker-compose.yml'), 'up', '-d', '--build']);
  await esperarServicios();
  ejecutar(process.execPath, [join(raiz, 'scripts', 'generador-datos', 'poblar-postgresql.mjs')], {
    NUTRIVIDA_PG_URL_WEB: base,
    NUTRIVIDA_PG_CONTENEDOR: `${proyecto}-postgresql-1`,
  });
  console.log(`NutriVida disponible en ${base}`);
}

principal().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
