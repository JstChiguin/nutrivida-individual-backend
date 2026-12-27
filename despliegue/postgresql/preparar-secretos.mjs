import { execFileSync } from 'node:child_process';
import { randomBytes } from 'node:crypto';
import { chmodSync, mkdirSync, writeFileSync, existsSync } from 'node:fs';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const carpetaActual = dirname(fileURLToPath(import.meta.url));
const carpetaSecretos = resolve(process.env.NUTRIVIDA_PG_DIR_SECRETOS ?? join(carpetaActual, '..', '..', 'secretos-postgresql'));

const identidades = ['autenticacion', 'clinico', 'agenda'].flatMap((dominio) =>
  ['migrador', 'app', 'respaldo', 'restauracion'].map((funcion) => `${dominio}_${funcion}`));

function generarContrasenaLegible() {
  return `Nv1-${randomBytes(18).toString('base64url')}`;
}

function protegerCarpeta() {
  if (process.platform !== 'win32') {
    chmodSync(carpetaSecretos, 0o700);
    return;
  }
  const guion = join(carpetaActual, '..', '..', 'scripts', 'generador-datos', 'proteger-carpeta-secretos.ps1');
  execFileSync('powershell', ['-NoProfile', '-ExecutionPolicy', 'RemoteSigned', '-File', guion, '-Accion', 'Aplicar', '-Carpeta', carpetaSecretos], { stdio: 'inherit' });
}

mkdirSync(carpetaSecretos, { recursive: true });
protegerCarpeta();

let creados = 0;
for (const nombre of ['superusuario', ...identidades, 'jwt', 'administrador', 'pasarela']) {
  const ruta = join(carpetaSecretos, nombre);
  if (existsSync(ruta)) continue;
  const valor = nombre === 'administrador' ? generarContrasenaLegible() : randomBytes(36).toString('base64url');
  writeFileSync(ruta, valor, { mode: 0o600, flag: 'wx' });
  creados += 1;
}

protegerCarpeta();
console.log(`Secretos creados: ${creados}. Carpeta: ${carpetaSecretos}. Los valores no se muestran.`);
