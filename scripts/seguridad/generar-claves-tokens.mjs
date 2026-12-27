import { execFileSync } from "node:child_process";
import { generateKeyPairSync, createHash } from "node:crypto";
import { existsSync, mkdirSync, writeFileSync, chmodSync } from "node:fs";
import { dirname, join, resolve } from "node:path";
import { fileURLToPath } from "node:url";

const argumentos = process.argv.slice(2);
const rotar = argumentos.includes("--rotar");
const indiceDestino = argumentos.indexOf("--destino");
const destino = resolve(indiceDestino >= 0 ? argumentos[indiceDestino + 1] : "secretos-tokens");
const sufijo = argumentos.includes("--sufijo") ? argumentos[argumentos.indexOf("--sufijo") + 1] : "";

const identidades = ["usuarios", "interna-autenticacion", "interna-clinico", "interna-agenda"];

function huella(publicaPem) {
    const der = Buffer.from(publicaPem.replace(/-----[A-Z ]+-----/g, "").replace(/\s/g, ""), "base64");
    return createHash("sha256").update(der).digest("base64url").slice(0, 16);
}

function protegerCarpeta() {
    if (process.platform !== "win32") {
        chmodSync(destino, 0o700);
        return;
    }
    const guion = join(dirname(fileURLToPath(import.meta.url)), "..", "generador-datos", "proteger-carpeta-secretos.ps1");
    execFileSync("powershell", ["-NoProfile", "-ExecutionPolicy", "RemoteSigned", "-File", guion, "-Accion", "Aplicar", "-Carpeta", destino], { stdio: "inherit" });
}

mkdirSync(destino, { recursive: true });
protegerCarpeta();
for (const identidad of identidades) {
    const privada = join(destino, `${identidad}${sufijo}.privada.pem`);
    const publica = join(destino, `${identidad}${sufijo}.publica.pem`);
    if ((existsSync(privada) || existsSync(publica)) && !rotar) {
        console.error(`Ya existe ${identidad}${sufijo}; use --rotar --sufijo <nombre> para generar un par nuevo sin sobrescribir`);
        process.exit(1);
    }
}

for (const identidad of identidades) {
    const par = generateKeyPairSync("rsa", { modulusLength: 3072 });
    const privadaPem = par.privateKey.export({ type: "pkcs8", format: "pem" });
    const publicaPem = par.publicKey.export({ type: "spki", format: "pem" });
    const privada = join(destino, `${identidad}${sufijo}.privada.pem`);
    const publica = join(destino, `${identidad}${sufijo}.publica.pem`);
    writeFileSync(privada, privadaPem, { mode: 0o600, flag: "wx" });
    writeFileSync(publica, publicaPem, { mode: 0o644, flag: "wx" });
    try {
        chmodSync(privada, 0o600);
    } catch {
    }
    console.log(`${identidad}${sufijo}: huella ${huella(publicaPem)}`);
}
console.log(`Claves de laboratorio generadas en ${destino}. No se imprimió ningún contenido de clave.`);
