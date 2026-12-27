import { createCipheriv, createDecipheriv, randomBytes, scryptSync } from 'node:crypto';
import { spawnSync } from 'node:child_process';
import { mkdirSync, readFileSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

const DOMINIOS = ['autenticacion', 'clinico', 'agenda'];
const MARCA = Buffer.from('NVPG1');
const contenedor = process.env.NUTRIVIDA_PG_CONTENEDOR ?? 'nutrivida-pg-postgresql-1';

export function cifrar(datos, frase) {
  const sal = randomBytes(16);
  const vector = randomBytes(12);
  const cifrador = createCipheriv('aes-256-gcm', scryptSync(frase, sal, 32), vector);
  const cuerpo = Buffer.concat([cifrador.update(datos), cifrador.final()]);
  return Buffer.concat([MARCA, sal, vector, cifrador.getAuthTag(), cuerpo]);
}

export function descifrar(datos, frase) {
  if (!datos.subarray(0, 5).equals(MARCA)) throw new Error('El archivo no es un respaldo cifrado de NutriVida');
  const descifrador = createDecipheriv('aes-256-gcm', scryptSync(frase, datos.subarray(5, 21), 32), datos.subarray(21, 33));
  descifrador.setAuthTag(datos.subarray(33, 49));
  return Buffer.concat([descifrador.update(datos.subarray(49)), descifrador.final()]);
}

function docker(argumentos, entrada) {
  const resultado = spawnSync('docker', ['exec', '-i', contenedor, ...argumentos], { input: entrada, maxBuffer: 512 * 1024 * 1024 });
  if (resultado.status !== 0) throw new Error(resultado.stderr.toString().split('\n')[0]);
  return resultado.stdout;
}

function descifrarRespaldo(contenido, frase) {
  try {
    return descifrar(contenido, frase);
  } catch {
    throw new Error('No se pudo descifrar el respaldo: la frase es incorrecta o el archivo está dañado');
  }
}

function principal() {
  const [accion, carpeta, archivoFrase] = process.argv.slice(2);
  if (!['respaldar', 'restaurar'].includes(accion) || !carpeta || !archivoFrase) {
    throw new Error('Uso: node respaldo.mjs respaldar|restaurar <carpeta> <archivo-con-la-frase>');
  }
  const frase = readFileSync(resolve(archivoFrase), 'utf8').trim();
  if (frase.length < 16) throw new Error('La frase de cifrado debe tener al menos 16 caracteres');
  const destino = resolve(carpeta);
  if (accion === 'respaldar') mkdirSync(destino, { recursive: true });

  for (const dominio of DOMINIOS) {
    const base = `nutrivida_${dominio}`;
    const archivo = join(destino, `${base}.dump.cifrado`);
    if (accion === 'respaldar') {
      const volcado = docker(['pg_dump', '-Fc', '-U', `${base}_respaldo`, '-d', base]);
      writeFileSync(archivo, cifrar(volcado, frase), { flag: 'wx' });
      console.log(`Respaldada ${base}`);
    } else {
      const existentes = docker(['psql', '-t', '-A', '-U', `${base}_restauracion`, '-d', base, '-c',
        "SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public'"]).toString().trim();
      if (existentes !== '0') throw new Error(`${base} no está vacía: la restauración solo se hace sobre una base nueva`);
      docker(['pg_restore', '--exit-on-error', '--single-transaction', '--no-owner', `--role=${base}_migrador`,
        '-U', `${base}_restauracion`, '-d', base], descifrarRespaldo(readFileSync(archivo), frase));
      const endurecimiento = readFileSync(new URL(`../../servicio-${dominio}/src/main/resources/db/migration/afterMigrate.sql`, import.meta.url), 'utf8');
      docker(['psql', '-v', 'ON_ERROR_STOP=1', '-q', '-U', `${base}_restauracion`, '-d', base],
        `SET ROLE ${base}_migrador;\n${endurecimiento}`);
      console.log(`Restaurada ${base}`);
    }
  }
}

try {
  principal();
} catch (error) {
  console.error(error.message);
  process.exitCode = 1;
}
