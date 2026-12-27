import { spawn } from 'node:child_process';
import { existsSync, mkdirSync, mkdtempSync, readFileSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { dirname, join, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';
import * as ampliada from './revision-ampliada.mjs';

const carpetaActual = dirname(fileURLToPath(import.meta.url));
const carpetaSecretos = resolve(process.env.NUTRIVIDA_PG_DIR_SECRETOS ?? join(carpetaActual, '..', '..', 'secretos-postgresql'));
const salida = resolve(process.argv[2] ?? join(carpetaActual, '..', '..', '..', 'Evidencias', 'recorrido_postgresql'));
const base = process.env.NUTRIVIDA_PG_URL_WEB ?? 'http://localhost:9180';
const rutaChrome = process.env.NUTRIVIDA_CHROME ?? 'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe';
const grabar = process.argv.includes('--grabar');
const ampliado = process.argv.includes('--ampliado');

if (!/^http:\/\/(localhost|127\.0\.0\.1):\d+$/.test(base)) {
  throw new Error('El recorrido solo admite un entorno local');
}

const leerSecreto = (nombre) => readFileSync(join(carpetaSecretos, nombre), 'utf8').trim();
const pausa = (ms) => new Promise((resolver) => setTimeout(resolver, ms));
const hallazgos = [];
const resultados = [];
const accesos = [];
const auditorias = [];
const estadosAuditados = [];
const ESPERA_MAXIMA_DE_CHROME = 60000;

async function abrirChrome() {
  const perfil = mkdtempSync(join(tmpdir(), 'nutrivida-recorrido-'));
  const proceso = spawn(rutaChrome, ['--headless=new', '--remote-debugging-port=0', `--user-data-dir=${perfil}`,
    '--no-first-run', '--no-default-browser-check', '--disable-extensions', '--hide-scrollbars', '--lang=es-CL', 'about:blank'], { stdio: 'ignore' });
  const archivoPuerto = join(perfil, 'DevToolsActivePort');
  for (let i = 0; i < 100 && !existsSync(archivoPuerto); i += 1) await pausa(100);
  const [puerto, ruta] = readFileSync(archivoPuerto, 'utf8').split('\n');
  const conexion = new WebSocket(`ws://127.0.0.1:${puerto}${ruta}`);
  await new Promise((resolver, rechazar) => { conexion.onopen = resolver; conexion.onerror = rechazar; });
  let secuencia = 0;
  const pendientes = new Map();
  const oyentes = new Map();
  conexion.onmessage = ({ data }) => {
    const mensaje = JSON.parse(data);
    if (mensaje.id) {
      const pendiente = pendientes.get(mensaje.id);
      pendientes.delete(mensaje.id);
      if (mensaje.error) pendiente.rechazar(new Error(mensaje.error.message));
      else pendiente.resolver(mensaje.result);
      return;
    }
    oyentes.get(mensaje.sessionId)?.(mensaje.method, mensaje.params);
  };
  const enviar = (method, params = {}, sessionId) => new Promise((resolver, rechazar) => {
    secuencia += 1;
    const identificador = secuencia;
    const limite = setTimeout(() => {
      pendientes.delete(identificador);
      rechazar(new Error(`Chrome no respondió a ${method}`));
    }, ESPERA_MAXIMA_DE_CHROME);
    pendientes.set(identificador, {
      resolver: (valor) => { clearTimeout(limite); resolver(valor); },
      rechazar: (error) => { clearTimeout(limite); rechazar(error); },
    });
    conexion.send(JSON.stringify({ id: secuencia, method, params, sessionId }));
  });
  const cerrar = async () => {
    await enviar('Browser.close').catch(() => {});
    await new Promise((resolver) => { proceso.once('exit', resolver); setTimeout(resolver, 5000); });
    try {
      rmSync(perfil, { recursive: true, force: true, maxRetries: 10, retryDelay: 1000 });
    } catch {
      console.warn('No se pudo borrar el perfil temporal del navegador; se conserva en la carpeta temporal.');
    }
  };
  return { enviar, oyentes, cerrar };
}

async function abrirPagina(chrome, nombre) {
  const { browserContextId } = await chrome.enviar('Target.createBrowserContext');
  const { targetId } = await chrome.enviar('Target.createTarget', { url: 'about:blank', browserContextId });
  const { sessionId } = await chrome.enviar('Target.attachToTarget', { targetId, flatten: true });
  const enviar = (method, params) => chrome.enviar(method, params, sessionId);
  await chrome.enviar('Browser.grantPermissions', { permissions: ['clipboardReadWrite', 'clipboardSanitizedWrite'], origin: base, browserContextId });
  let enCurso = 0;
  let cuadros = 0;
  chrome.oyentes.set(sessionId, (metodo, parametros) => {
    if (metodo === 'Network.requestWillBeSent') enCurso += 1;
    if (metodo === 'Network.loadingFinished' || metodo === 'Network.loadingFailed') enCurso -= 1;
    if (metodo === 'Network.responseReceived' && parametros.response.status >= 400 && parametros.response.url.startsWith(base)) {
      hallazgos.push({ sesion: nombre, tipo: 'http', detalle: `${parametros.response.status} ${new URL(parametros.response.url).pathname}` });
    }
    if (metodo === 'Runtime.exceptionThrown') {
      hallazgos.push({ sesion: nombre, tipo: 'excepcion', detalle: parametros.exceptionDetails.text });
    }
    if (metodo === 'Runtime.consoleAPICalled' && parametros.type === 'error') {
      hallazgos.push({ sesion: nombre, tipo: 'consola', detalle: String(parametros.args[0]?.value ?? parametros.args[0]?.description).slice(0, 200) });
    }
    if (metodo === 'Page.screencastFrame') {
      cuadros += 1;
      writeFileSync(join(salida, 'cuadros', nombre, `${String(cuadros).padStart(5, '0')}.jpg`), Buffer.from(parametros.data, 'base64'));
      enviar('Page.screencastFrameAck', { sessionId: parametros.sessionId }).catch(() => {});
    }
  });
  await enviar('Page.enable');
  await enviar('Runtime.enable');
  await enviar('Network.enable');
  await enviar('Emulation.setTimezoneOverride', { timezoneId: 'America/Santiago' });

  const evaluar = async (expresion) => {
    const { result, exceptionDetails } = await enviar('Runtime.evaluate', { expression: expresion, returnByValue: true, awaitPromise: true });
    if (exceptionDetails) throw new Error(exceptionDetails.exception?.description ?? exceptionDetails.text);
    return result.value;
  };
  const reposar = async () => {
    await pausa(350);
    for (let i = 0; i < 60; i += 1) {
      const ocupado = enCurso > 0 || await evaluar('Boolean(document.querySelector("[aria-busy=true]"))');
      if (!ocupado) break;
      await pausa(150);
    }
    await pausa(grabar ? 1400 : 300);
  };
  const dimensionar = (ancho, alto = 800) => enviar('Emulation.setDeviceMetricsOverride', { width: ancho, height: alto, deviceScaleFactor: 1, mobile: ancho < 768 });
  const visitar = async (ruta) => {
    await enviar('Page.navigate', { url: `${base}${ruta}` });
    await reposar();
  };
  const navegar = async (ruta) => {
    await evaluar(`window.history.pushState({}, '', ${JSON.stringify(ruta)}); window.dispatchEvent(new PopStateEvent('popstate')); true`);
    await reposar();
  };
  const esperar = async (expresion, descripcion) => {
    for (let i = 0; i < 60; i += 1) {
      if (await evaluar(expresion)) return;
      await pausa(150);
    }
    throw new Error(`No se cumplió la condición: ${descripcion}`);
  };
  const senalar = async (expresion) => {
    if (!grabar) return;
    await evaluar(`(() => {
      const destino = ${expresion};
      if (!destino) return false;
      let cursor = document.getElementById('cursor-de-demostracion');
      if (!cursor) {
        cursor = document.body.appendChild(document.createElement('div'));
        cursor.id = 'cursor-de-demostracion';
        cursor.setAttribute('aria-hidden', 'true');
        cursor.style.cssText = 'position:fixed;left:640px;top:400px;width:22px;height:30px;z-index:2147483647;pointer-events:none;transition:left .45s ease,top .45s ease';
        cursor.innerHTML = '<svg viewBox="0 0 22 30" width="22" height="30"><path d="M2 2v22l6-5 4 9 5-2-4-9h8z" fill="#111" stroke="#fff" stroke-width="2"/></svg>';
      }
      const caja = destino.getBoundingClientRect();
      cursor.style.left = (caja.left + caja.width / 2) + 'px';
      cursor.style.top = (caja.top + Math.min(caja.height / 2, 24)) + 'px';
      return true;
    })()`);
    await pausa(650);
  };
  const pulsar = async (texto, contenedor = 'document') => {
    const buscar = `[...${contenedor}.querySelectorAll('button, a')].find((e) => e.textContent.trim() === ${JSON.stringify(texto)} && !e.disabled && e.offsetParent !== null)`;
    await esperar(`Boolean(${buscar})`, `botón ${texto}`);
    await evaluar(`(() => { const e = ${buscar}; e.scrollIntoView({ block: 'center' }); return true; })()`);
    await senalar(buscar);
    await evaluar(`(() => { const e = ${buscar}; e.focus(); e.click(); return true; })()`);
    await reposar();
  };
  const escribir = async (selector, texto) => {
    await esperar(`Boolean(document.querySelector(${JSON.stringify(selector)}))`, selector);
    await senalar(`document.querySelector(${JSON.stringify(selector)})`);
    await evaluar(`document.querySelector(${JSON.stringify(selector)}).focus(); true`);
    await enviar('Input.insertText', { text: texto });
  };
  const capturar = async (archivo, completa = false) => {
    await evaluar('window.scrollTo(0, 0); true');
    await pausa(200);
    const { data } = await enviar('Page.captureScreenshot', { format: 'png', captureBeyondViewport: completa });
    writeFileSync(join(salida, `${archivo}.png`), Buffer.from(data, 'base64'));
    if (ampliado && !/_(360|1280)$/.test(archivo)) estadosAuditados.push(await ampliada.auditarEstado({ evaluar, tecla }, archivo));
  };
  const grabarPantalla = async () => {
    if (!grabar) return;
    mkdirSync(join(salida, 'cuadros', nombre), { recursive: true });
    await enviar('Page.startScreencast', { format: 'jpeg', quality: 80, maxWidth: 1280, maxHeight: 800 });
  };
  const iniciarSesion = async (correo, contrasena) => {
    await visitar('/iniciar-sesion');
    await escribir('input[type=email]', correo);
    await escribir('input[type=password]', contrasena);
    await evaluar('document.querySelector("form button[type=submit]").click(); true');
    await esperar('sessionStorage.getItem("nutrivida.sesion") !== null', `inicio de sesión de ${nombre}`);
    await reposar();
  };
  const llenar = async (etiqueta, valor, contenedor = 'document') => {
    const buscar = `(() => {
      const rotulo = [...${contenedor}.querySelectorAll('label')].find((l) => l.textContent.trim().startsWith(${JSON.stringify(etiqueta)}) && l.offsetParent !== null);
      return rotulo?.control ?? rotulo?.querySelector('input, textarea, select') ?? null;
    })()`;
    await esperar(`Boolean(${buscar})`, `campo ${etiqueta}`);
    await senalar(buscar);
    await evaluar(`(() => {
      const campo = ${buscar};
      const valor = ${JSON.stringify(String(valor))};
      const opcion = campo.tagName === 'SELECT' && [...campo.options].find((o) => o.value === valor || o.textContent.includes(valor));
      Object.getOwnPropertyDescriptor(Object.getPrototypeOf(campo), 'value').set.call(campo, opcion ? opcion.value : valor);
      campo.dispatchEvent(new Event('input', { bubbles: true }));
      campo.dispatchEvent(new Event('change', { bubbles: true }));
      return true;
    })()`);
    await pausa(120);
  };
  const tecla = async (key, codigo) => {
    for (const type of ['keyDown', 'keyUp']) await enviar('Input.dispatchKeyEvent', { type, key, code: key, windowsVirtualKeyCode: codigo });
    await pausa(200);
  };
  const texto = (buscado) => esperar(`document.body.innerText.includes(${JSON.stringify(buscado)})`, `texto «${buscado}»`);
  await dimensionar(1280);
  return { llenar, tecla, texto, evaluar, visitar, navegar, pulsar, escribir, esperar, capturar, dimensionar, reposar, iniciarSesion, grabarPantalla, enviar };
}

const ANCHOS = [360, 390, 768, 1024, 1280, 1920];

const MEDIR_CONTRASTE = `(() => {
  const lienzo = document.createElement('canvas').getContext('2d', { willReadFrequently: true });
  const color = (valor) => {
    lienzo.clearRect(0, 0, 1, 1);
    lienzo.fillStyle = valor;
    lienzo.fillRect(0, 0, 1, 1);
    const [r, g, b, a] = lienzo.getImageData(0, 0, 1, 1).data;
    return [r, g, b, a / 255];
  };
  const luminancia = ([r, g, b]) => [r, g, b]
    .map((c) => { const n = c / 255; return n <= 0.03928 ? n / 12.92 : ((n + 0.055) / 1.055) ** 2.4; })
    .reduce((suma, c, i) => suma + c * [0.2126, 0.7152, 0.0722][i], 0);
  const mezclar = (frente, fondo) => frente.slice(0, 3).map((c, i) => c * frente[3] + fondo[i] * (1 - frente[3]));
  const fallos = [];
  let medidos = 0;
  let sinMedir = 0;
  for (const elemento of document.querySelectorAll('body *')) {
    if (![...elemento.childNodes].some((n) => n.nodeType === 3 && n.textContent.trim().length > 1)) continue;
    const estilo = getComputedStyle(elemento);
    const caja = elemento.getBoundingClientRect();
    if (caja.width < 2 || caja.height < 2 || estilo.visibility === 'hidden' || elemento.closest('[aria-hidden=true], :disabled, .visually-hidden, .leaflet-container, option, [hidden]')) continue;
    const capas = [];
    let imagen = false;
    let opacidad = 1;
    for (let actual = elemento; actual; actual = actual.parentElement) {
      const propio = getComputedStyle(actual);
      opacidad *= Number(propio.opacity);
      if (propio.backgroundImage !== 'none') { imagen = true; break; }
      const fondo = color(propio.backgroundColor);
      if (fondo[3] > 0) capas.push(fondo);
      if (fondo[3] >= 1) break;
    }
    if (imagen || opacidad === 0) { sinMedir += 1; continue; }
    const fondo = capas.reduceRight((base, capa) => mezclar(capa, base), [255, 255, 255]);
    const tinta = color(estilo.color);
    tinta[3] *= opacidad;
    const [mayor, menor] = [luminancia(mezclar(tinta, fondo)), luminancia(fondo)].sort((a, b) => b - a);
    const razon = (mayor + 0.05) / (menor + 0.05);
    const tamano = parseFloat(estilo.fontSize);
    const minimo = tamano >= 24 || (tamano >= 18.66 && Number(estilo.fontWeight) >= 700) ? 3 : 4.5;
    medidos += 1;
    if (razon < minimo) fallos.push({ texto: elemento.textContent.trim().slice(0, 50), clase: String(elemento.className).slice(0, 60), razon: Number(razon.toFixed(2)), minimo });
  }
  return { medidos, sinMedir, fallos };
})()`;

const contrastes = [];

async function revisarDiseno(pagina, sesion, ruta) {
  for (const ancho of ANCHOS) {
    await pagina.dimensionar(ancho);
    await pausa(250);
    const medida = await pagina.evaluar(`(() => {
      const firma = [...document.querySelectorAll('body *')].find((e) => e.childElementCount === 0 && e.textContent.trim() === 'by Chiguin');
      const caja = firma?.getBoundingClientRect();
      const version = firma?.parentElement?.textContent.replace('by Chiguin', '').trim();
      return {
        desborde: document.documentElement.scrollWidth - document.documentElement.clientWidth,
        firmaVisible: Boolean(caja && caja.width > 0 && caja.right <= window.innerWidth && caja.bottom <= window.innerHeight),
        firmaDerecha: Boolean(caja && window.innerWidth - caja.right < 60 && window.innerHeight - caja.bottom < 90),
        version,
      };
    })()`);
    resultados.push({ sesion, ruta, ancho, ...medida });
    if (ancho === 360 || ancho === 1280) {
      await pagina.capturar(`${sesion}_${ruta.replaceAll('/', '_').replace(/^_/, '') || 'inicio'}_${ancho}`);
    }
  }
  await pagina.dimensionar(1280);
  await pausa(250);
  contrastes.push({ sesion, ruta, ...await pagina.evaluar(MEDIR_CONTRASTE) });
  if (ampliado) auditorias.push({ sesion, ruta, ...await ampliada.auditarVista(pagina) });
}

async function recorrer(pagina, sesion, rutas, revisar) {
  for (const ruta of rutas) {
    await pagina.navegar(ruta);
    if (revisar) await revisarDiseno(pagina, sesion, ruta);
    else await pagina.capturar(`${sesion}_${ruta.replaceAll('/', '_').replace(/^_/, '') || 'inicio'}`);
  }
}

const enDias = (dias) => new Date(Date.now() + dias * 86400000).toISOString().slice(0, 10);

const tarjetaCon = (contenido, selector = 'li') => `[...document.querySelectorAll(${JSON.stringify(selector)})].find((e) => e.textContent.includes(${JSON.stringify(contenido)}))`;

async function buscarPaginando(pagina, expresion, descripcion) {
  for (let i = 0; i < 25; i += 1) {
    await pagina.reposar();
    if (await pagina.evaluar(`Boolean(${expresion})`)) return;
    await pagina.pulsar('Siguiente');
  }
  throw new Error(`No se encontró: ${descripcion}`);
}

async function reservar(paciente, motivo, desde, capturas = false) {
  await paciente.visitar('/mis-citas/nueva');
  await paciente.esperar('document.querySelector("#servicio")?.options.length > 1', 'servicios disponibles');
  await paciente.llenar('Servicio', 'Control nutricional');
  await paciente.esperar('document.querySelectorAll("input[type=radio][name*=nutricionista]").length > 0', 'profesionales disponibles');
  await paciente.evaluar('[...document.querySelectorAll("input[type=radio][name*=nutricionista]")].find((r) => r.getAttribute("aria-label").includes("Carolina")).click(); true');
  await paciente.esperar('Boolean(document.querySelector("#fecha-cita"))', 'selector de fecha');
  let hayHorario = false;
  for (let dias = desde; dias < desde + 30 && !hayHorario; dias += 1) {
    await paciente.llenar('Fecha', enDias(dias));
    await paciente.reposar();
    hayHorario = await paciente.evaluar('Boolean(document.querySelector(".grilla-horarios button"))');
  }
  if (capturas) await paciente.capturar('flujo_02_fecha_y_horarios', true);
  if (capturas) {
    await paciente.dimensionar(390);
    await paciente.capturar('flujo_02_fecha_y_horarios_movil', true);
    await paciente.dimensionar(1280);
  }
  await paciente.evaluar('document.querySelector(".grilla-horarios button").click(); true');
  await paciente.escribir('#motivo', motivo);
  await paciente.pulsar('Revisar solicitud');
  await paciente.texto(motivo);
  if (capturas) await paciente.capturar('flujo_03_revision_antes_de_enviar', true);
  await paciente.pulsar('Confirmar solicitud');
  await paciente.texto('¡Solicitud enviada con éxito!');
  if (capturas) await paciente.capturar('flujo_04_solicitud_enviada');
}

async function recorrerCita(paciente, nutricionista) {
  const motivo = grabar ? `Control de seguimiento ${new Date().toLocaleTimeString('es-CL')}` : `Recorrido automatizado ${Date.now()}`;
  await reservar(paciente, motivo, 40, true);

  await nutricionista.visitar('/agenda');
  const tarjeta = tarjetaCon(motivo);
  await buscarPaginando(nutricionista, tarjeta, 'cita solicitada');
  await nutricionista.pulsar('Confirmar cita', tarjeta);
  await nutricionista.capturar('flujo_05_confirmacion');

  await paciente.visitar('/mis-citas');
  const confirmada = '[...document.querySelectorAll(".cita-tarjeta-confirmada")].find((e) => [...e.querySelectorAll("button")].some((b) => b.textContent.trim() === "Pagar"))';
  await buscarPaginando(paciente, confirmada, 'cita confirmada para pagar');
  await paciente.pulsar('Pagar', confirmada);
  await paciente.capturar('flujo_06_pago_simulado', true);
  await paciente.pulsar('Confirmar pago');
  await paciente.capturar('flujo_07_pago_aprobado');
  await paciente.visitar('/mis-pagos');
  await paciente.pulsar('Ver comprobante');
  await paciente.capturar('flujo_08_comprobante');
  await paciente.pulsar('Cerrar');
}

async function reprogramarYCancelar(paciente, nutricionista) {
  const motivo = grabar ? `Ajuste de horario ${new Date().toLocaleTimeString('es-CL')}` : `Reprogramación automatizada ${Date.now()}`;
  await reservar(paciente, motivo, 75);
  await nutricionista.visitar('/agenda');
  const tarjeta = tarjetaCon(motivo);
  await buscarPaginando(nutricionista, tarjeta, 'cita por reprogramar');
  await nutricionista.pulsar('Confirmar cita', tarjeta);
  await paciente.visitar('/mis-citas');
  const mia = '[...document.querySelectorAll(".cita-tarjeta")].find((e) => [...e.querySelectorAll("button")].some((b) => b.textContent.trim() === "Reprogramar"))';
  await buscarPaginando(paciente, mia, 'cita del paciente');
  await paciente.pulsar('Reprogramar', mia);
  let hay = false;
  for (let dias = 110; dias < 140 && !hay; dias += 1) {
    await paciente.llenar('Fecha', enDias(dias));
    await paciente.reposar();
    hay = await paciente.evaluar('Boolean(document.querySelector(".grilla-horarios button"))');
  }
  await paciente.evaluar('document.querySelector(".grilla-horarios button").click(); true');
  await paciente.pulsar('Confirmar nuevo horario');
  await paciente.capturar('operacion_reprogramacion_paciente', true);
  await paciente.visitar('/mis-citas');
  await buscarPaginando(paciente, mia, 'cita reprogramada');
  const fecha = await paciente.evaluar(`(${mia}).textContent.match(/\\d{2}-\\d{2}-\\d{4}/)[0]`);
  await paciente.pulsar('Cancelar cita', mia);
  await paciente.capturar('operacion_modal_de_cancelacion');
  await paciente.tecla('Escape', 27);
  await paciente.esperar('!document.querySelector("[role=dialog]")', 'Escape cierra el modal');
  await paciente.esperar('document.activeElement?.textContent.trim() === "Cancelar cita"', 'el foco vuelve al botón que abrió el modal');
  await paciente.pulsar('Cancelar cita', mia);
  await paciente.pulsar('Sí, cancelar la cita');
  await paciente.visitar('/mis-citas');
  await buscarPaginando(paciente, `[...document.querySelectorAll('.cita-tarjeta')].find((e) => e.textContent.includes('${fecha}') && e.textContent.includes('Cancelada'))`, 'cita cancelada tras recargar');
}

async function operarNutricionista(nutricionista) {
  await nutricionista.navegar('/pacientes');
  await nutricionista.esperar('Boolean(document.querySelector("a[href*=\'/ficha-clinica\']"))', 'enlace a ficha');
  const ruta = await nutricionista.evaluar('document.querySelector("a[href*=\'/ficha-clinica\']").getAttribute("href")');
  const prefijo = ruta.replace('/ficha-clinica', '');
  const marca = grabar ? `Avance favorable, control ${new Date().toLocaleTimeString('es-CL')}` : `Prueba de navegador ${Date.now()}`;

  await nutricionista.navegar(`${prefijo}/ficha-clinica`);
  await nutricionista.capturar('nutricionista_paciente_ficha', true);
  await nutricionista.llenar('Detalle de la atención', marca);
  await nutricionista.pulsar('Registrar atención');
  await nutricionista.texto(marca);

  await nutricionista.navegar(`${prefijo}/seguimiento`);
  await nutricionista.llenar('Peso (kg)', '70.4');
  await nutricionista.llenar('Estatura (cm)', '168');
  await nutricionista.llenar('Observaciones', marca);
  await nutricionista.pulsar('Registrar mediciones');
  await nutricionista.texto(marca);
  await nutricionista.capturar('nutricionista_paciente_seguimiento', true);

  await nutricionista.navegar(`${prefijo}/planes-alimentarios`);
  await nutricionista.reposar();
  const hayVigente = await nutricionista.evaluar('[...document.querySelectorAll("button")].some((b) => b.textContent.includes("nueva versión") || b.textContent.trim() === "Crear plan")');
  if (!hayVigente) await nutricionista.texto('Plan');
  await nutricionista.llenar('Objetivos (uno por línea)', marca);
  await nutricionista.llenar('Comidas (una por línea)', 'Desayuno: avena y fruta');
  await nutricionista.evaluar('document.querySelector("#comidas").closest("form").querySelector("button[type=submit]").click(); true');
  await nutricionista.reposar();
  await nutricionista.texto(marca);
  await nutricionista.capturar('nutricionista_paciente_plan', true);

  await nutricionista.visitar('/agenda');
  await nutricionista.evaluar('[...document.querySelectorAll("[role=tab]")][1].click(); true');
  await nutricionista.reposar();
  await nutricionista.llenar('Inicio', `${enDias(150)}T10:00`);
  await nutricionista.llenar('Término', `${enDias(150)}T11:00`);
  await nutricionista.llenar('Motivo', marca);
  await nutricionista.pulsar('Agregar bloqueo o ausencia');
  await nutricionista.texto(marca);
  await nutricionista.capturar('nutricionista_bloqueo', true);
  await nutricionista.pulsar('Quitar bloqueo', tarjetaCon(marca));
  await nutricionista.pulsar('Sí, liberar el horario');
  await nutricionista.esperar(`!document.body.innerText.includes(${JSON.stringify(marca)})`, 'bloqueo retirado');
  return prefijo;
}

async function operarAdministrador(administrador) {
  await administrador.visitar('/administracion');
  await administrador.pulsar('Servicios');
  const nombre = grabar ? `Taller de cocina saludable ${new Date().toLocaleTimeString('es-CL')}` : `Servicio de prueba ${Date.now()}`;
  await administrador.llenar('Nombre', nombre);
  await administrador.llenar('Categoría', grabar ? 'Educación' : 'Prueba');
  await administrador.llenar('Precio referencial', '10000');
  await administrador.llenar('Descripción', 'Actividad grupal ficticia de demostración.');
  await administrador.llenar('¿Para quién es?', 'Personas adultas inscritas en la clínica ficticia.');
  await administrador.llenar('¿Qué incluye?', 'Elemento uno\nElemento dos');
  await administrador.pulsar('Guardar servicio');
  const fila = `[...document.querySelectorAll('li, tr, article')].find((e) => e.textContent.includes(${JSON.stringify(nombre)}))`;
  await buscarPaginando(administrador, fila, 'servicio creado');
  await administrador.pulsar('Editar servicio', fila);
  await administrador.llenar('Precio referencial', '12000');
  await administrador.pulsar('Guardar servicio');
  await buscarPaginando(administrador, `(${fila})?.textContent.includes('12.000') ? true : null`, 'servicio editado');
  await administrador.pulsar('Desactivar', fila);
  await administrador.capturar('administrador_modal_desactivar');
  await administrador.pulsar('Sí, desactivar');
  await administrador.reposar();
  await administrador.capturar('administrador_servicio_desactivado', true);
  for (const [indice, pestana] of ['Usuarios', 'Nutricionistas', 'Asignaciones', 'Pagos simulados', 'Solicitudes de contacto', 'Auditoría'].entries()) {
    await administrador.pulsar(pestana);
    await administrador.capturar(`administrador_pestana_${indice + 1}`);
  }
}

function generarRutFicticio() {
  const cuerpo = 99000000 + Math.floor(Math.random() * 900000);
  let suma = 0;
  let factor = 2;
  for (const digito of String(cuerpo).split('').reverse()) {
    suma += Number(digito) * factor;
    factor = factor === 7 ? 2 : factor + 1;
  }
  const resto = 11 - (suma % 11);
  return `${cuerpo}-${resto === 11 ? '0' : resto === 10 ? 'K' : resto}`;
}

const abrirGrupo = (nombre) => `(() => { const b = [...document.querySelectorAll('.grupo-navegacion-boton')].find((e) => e.textContent.startsWith(${JSON.stringify(nombre)})); b.focus(); b.click(); return true; })()`;

async function reservarComoVisitante(visitante, contrasena) {
  await visitante.visitar('/servicios');
  await visitante.evaluar(abrirGrupo('Atención'));
  await visitante.reposar();
  await visitante.capturar('mejora_menu_agrupado');
  await visitante.tecla('Escape', 27);
  await visitante.esperar('!document.querySelector(".grupo-navegacion-boton[aria-expanded=true]")', 'Escape cierra el grupo');
  await visitante.evaluar('document.querySelector(".servicio-detalle-enlace").click(); true');
  await visitante.reposar();
  await visitante.texto('Control');
  await visitante.capturar('mejora_detalle_de_servicio', true);
  await visitante.pulsar('Reservar este servicio');
  await visitante.texto('Para reservar necesitas una cuenta');
  await visitante.capturar('mejora_aviso_antes_de_reservar');
  await visitante.pulsar('Crear cuenta');
  const correo = `recorrido.${Date.now()}@nutrivida.demo`;
  await visitante.llenar('Nombre completo', 'Persona Ficticia Recorrido');
  await visitante.llenar('RUT', generarRutFicticio());
  await visitante.llenar('Correo electrónico', correo);
  await visitante.llenar('Contraseña', contrasena);
  await visitante.llenar('Confirmar contraseña', contrasena);
  await visitante.capturar('flujo_01_registro', true);
  await visitante.pulsar('Registrarme');
  await visitante.pulsar('Solicitar mi primera cita');
  await visitante.esperar('location.pathname === "/mis-citas/nueva" && location.search.includes("servicioId=")', 'vuelve a la reserva con el servicio');
  await visitante.esperar('Boolean(document.querySelector("#servicio")?.value)', 'servicio conservado');
  await visitante.capturar('mejora_servicio_conservado', true);
  await visitante.evaluar(abrirGrupo('Persona'));
  await visitante.reposar();
  await visitante.pulsar('Cerrar sesión');
  await visitante.esperar('sessionStorage.getItem("nutrivida.sesion") === null', 'sesión cerrada');
  await visitante.navegar('/mis-citas');
  await visitante.esperar('location.pathname === "/iniciar-sesion"', 'ruta protegida tras cerrar sesión');
}

async function revisarMenuMovilYTeclado(visitante) {
  await visitante.dimensionar(360);
  await visitante.visitar('/');
  await visitante.evaluar('document.querySelector("[aria-controls=menu-secciones]").click(); true');
  await visitante.evaluar(abrirGrupo('Conócenos'));
  await visitante.reposar();
  await visitante.esperar('[...document.querySelectorAll("#menu-secciones a")].some((a) => a.textContent === "Contacto" && a.offsetParent !== null)', 'enlaces del menú móvil');
  await visitante.esperar('document.documentElement.scrollWidth <= document.documentElement.clientWidth', 'sin desborde con el menú abierto');
  await visitante.capturar('movil_menu_abierto');
  await visitante.dimensionar(1280);
  await visitante.visitar('/');
  for (let i = 0; i < 3; i += 1) await visitante.tecla('Tab', 9);
  await visitante.esperar('document.activeElement !== document.body && getComputedStyle(document.activeElement).outlineStyle !== "none"', 'foco visible con el teclado');
  await visitante.capturar('teclado_foco_visible');
}

async function revisarAccesos(paciente, prefijoAjeno) {
  const pacienteAjeno = prefijoAjeno.split('/').filter(Boolean).at(-1);
  const respuestas = await paciente.evaluar(`(async () => {
    const sesion = JSON.parse(sessionStorage.getItem('nutrivida.sesion'));
    const token = sesion.tokenAcceso ?? sesion.token ?? sesion.accessToken;
    const rutas = ['/autenticacion/api/v1/usuarios', '/clinico/api/v1/pacientes', ${JSON.stringify(`/clinico/api/v1/pacientes/${pacienteAjeno}`)},
      ${JSON.stringify(`/clinico/api/v1/pacientes/${pacienteAjeno}/ficha-clinica`)}, '/agenda/api/v1/reportes/actividad-agenda'];
    const propio = await fetch('/clinico/api/v1/pacientes/yo', { headers: { Authorization: 'Bearer ' + token } });
    const estados = [];
    for (const ruta of rutas) estados.push((await fetch(ruta, { headers: { Authorization: 'Bearer ' + token } })).status);
    return { conToken: Boolean(token), propio: propio.status, estados };
  })()`);
  accesos.push(respuestas);
  if (!respuestas.conToken || respuestas.estados.some((estado) => estado < 400 || estado === 401)) {
    throw new Error(`Acceso ajeno no rechazado como se esperaba: ${JSON.stringify(respuestas)}`);
  }
}

async function main() {
  mkdirSync(salida, { recursive: true });
  const chrome = await abrirChrome();
  const pasos = [];
  const paginas = [];
  const abrir = async (nombre) => {
    const pagina = await abrirPagina(chrome, nombre);
    paginas.push(pagina);
    return pagina;
  };
  const paso = async (descripcion, accion) => {
    console.log(`> ${descripcion}`);
    try {
      await accion();
      pasos.push({ descripcion, correcto: true });
    } catch (error) {
      for (const pagina of paginas) await pagina.capturar(`fallo_${pasos.length + 1}_${paginas.indexOf(pagina)}`, true).catch(() => {});
      pasos.push({ descripcion, correcto: false, detalle: error.message });
    }
  };
  const revisar = !grabar;
  try {
    const visitante = await abrir('visitante');
    await visitante.grabarPantalla();
    await visitante.visitar('/');
    await paso('Recorrido público', () => recorrer(visitante, 'visitante',
      ['/', '/servicios', '/nutricionistas', '/blog', '/nosotros', '/contacto', '/registro', '/iniciar-sesion'], revisar));
    await paso('Visitante: menú, detalle, aviso, registro con servicio conservado y cierre de sesión',
      () => reservarComoVisitante(visitante, leerSecreto('contrasena_demo')));

    await paso('Visitante: menú móvil y foco por teclado', () => revisarMenuMovilYTeclado(visitante));

    const paciente = await abrir('paciente');
    await paciente.grabarPantalla();
    await paso('Paciente: inicio de sesión', () => paciente.iniciarSesion('paciente.001@nutrivida.demo', leerSecreto('contrasena_demo')));
    await paso('Paciente: recorrido', () => recorrer(paciente, 'paciente',
      ['/mis-citas', '/mis-pagos', '/mis-citas/nueva', '/ficha-clinica', '/seguimiento', '/planes-alimentarios', '/perfil'], revisar));
    await paso('Paciente: persistencia tras recargar', async () => {
      await paciente.visitar('/mis-citas');
      await paciente.esperar('document.querySelectorAll(".cita-tarjeta").length > 0', 'citas tras recargar');
    });

    const nutricionista = await abrir('nutricionista');
    await nutricionista.grabarPantalla();
    await paso('Nutricionista: inicio de sesión', () => nutricionista.iniciarSesion('carolina.fuentes@nutrivida.demo', leerSecreto('contrasena_demo')));
    await paso('Nutricionista: recorrido', () => recorrer(nutricionista, 'nutricionista', ['/agenda', '/pacientes', '/perfil'], revisar));
    let prefijo = null;
    await paso('Nutricionista: atención, medición, plan y bloqueo de agenda', async () => {
      prefijo = await operarNutricionista(nutricionista);
    });
    await paso('Flujo completo: reserva con revisión, confirmación, pago simulado y comprobante', () => recorrerCita(paciente, nutricionista));
    await paso('Reprogramación y cancelación con modal', () => reprogramarYCancelar(paciente, nutricionista));
    await paso('Paciente: acceso a información ajena rechazado', () => revisarAccesos(paciente, prefijo));

    const administrador = await abrir('administrador');
    await administrador.grabarPantalla();
    await paso('Administrador: inicio de sesión', () => administrador.iniciarSesion('admin@nutrivida.test', leerSecreto('administrador')));
    await paso('Administrador: recorrido', () => recorrer(administrador, 'administrador', ['/administracion', '/reportes', '/perfil'], revisar));
    await paso('Administrador: crear, editar y desactivar un servicio; revisar pestañas', () => operarAdministrador(administrador));
    await paso('Administrador: acceso a ruta de paciente rechazado', async () => {
      await administrador.navegar('/mis-citas');
      await administrador.esperar('!document.querySelector(".cita-tarjeta")', 'sin citas de paciente');
      await administrador.capturar('seguridad_ruta_de_paciente_como_administrador');
    });
    if (ampliado) {
      const contrasena = leerSecreto('contrasena_demo');
      let solicitud = null;
      await paso('Sesión: recarga, renovación y revocación', async () => {
        accesos.push(await ampliada.revisarSesion(await abrir('sesion'), contrasena));
      });
      await paso('Visitante: formulario de contacto y copia del correo del pie', async () => {
        solicitud = await ampliada.revisarContactoYCorreo(await abrir('contacto'));
        writeFileSync(join(salida, 'pie_profesional_correo_copiado.png'), Buffer.from(solicitud.captura, 'base64'));
      });
      await paso('Administrador: gestionar la solicitud de contacto', () => ampliada.gestionarSolicitud(administrador, solicitud.nombre));
      await paso('Administrador: crear, editar, cambiar rol, desactivar y activar una cuenta', () => ampliada.gestionarUsuarios(administrador, contrasena));
      await paso('Administrador: asignar y retirar un nutricionista', () => ampliada.gestionarAsignacion(administrador));
      await paso('Administrador: filtros de reportes', () => ampliada.filtrarReportes(administrador, enDias));
      await paso('Paciente: filtros por fecha de sus citas', () => ampliada.filtrarPorFechas(paciente, '/mis-citas', 'paciente', enDias));
      await paso('Nutricionista: filtros por fecha de la agenda', () => ampliada.filtrarPorFechas(nutricionista, '/agenda', 'nutricionista', enDias));
      await paso('Nutricionista: rechazar una solicitud', () => ampliada.rechazarSolicitud(paciente, nutricionista, reservar, buscarPaginando));
      await paso('Preparación: citas confirmadas ya vencidas del nutricionista', async () => {
        const total = ampliada.prepararCitasVencidas(process.env.NUTRIVIDA_PG_PROYECTO ?? '', 'carolina.fuentes@nutrivida.demo');
        if (total < 2) throw new Error(`Solo hay ${total} citas confirmadas vencidas`);
      });
      await paso('Nutricionista: registrar atención realizada e inasistencia', () => ampliada.cerrarCitasPasadas(nutricionista));
    }
  } finally {
    await chrome.cerrar();
  }
  writeFileSync(join(salida, grabar ? 'resultado_grabacion.json' : 'resultado_recorrido.json'),
    JSON.stringify({ fecha: new Date().toISOString(), pasos, medidas: resultados, contrastes, accesos, auditorias, estadosAuditados, hallazgos }, null, 2));
  const fallidos = pasos.filter((p) => !p.correcto);
  const disenoConProblemas = resultados.filter((r) => r.desborde > 1 || !r.firmaVisible || !r.firmaDerecha);
  console.log(`Pasos correctos: ${pasos.length - fallidos.length}/${pasos.length}`);
  for (const p of fallidos) console.log(`  FALLA ${p.descripcion}: ${p.detalle}`);
  console.log(`Mediciones de diseño: ${resultados.length}; con problemas: ${disenoConProblemas.length}`);
  for (const r of disenoConProblemas.slice(0, 20)) console.log(`  ${r.sesion} ${r.ruta} ${r.ancho}px desborde=${r.desborde} visible=${r.firmaVisible} derecha=${r.firmaDerecha}`);
  const sinContraste = contrastes.flatMap((c) => c.fallos.map((f) => `  ${c.sesion} ${c.ruta} ${f.razon}:1 (mínimo ${f.minimo}) ${f.clase} «${f.texto}»`));
  console.log(`Textos medidos: ${contrastes.reduce((n, c) => n + c.medidos, 0)}; sin medir por fondo con imagen: ${contrastes.reduce((n, c) => n + c.sinMedir, 0)}; bajo el mínimo: ${sinContraste.length}`);
  for (const linea of [...new Set(sinContraste)].slice(0, 40)) console.log(linea);
  if (ampliado) {
    const lineas = auditorias.flatMap((a) => [...a.estructura, ...a.nombres, ...a.axe.map((v) => `axe ${v}`), ...a.teclado.sinFoco.map((n) => `sin foco visible: ${n}`),
      ...(a.ampliacion.desborde > 1 ? [`desborde al 200 %: ${a.ampliacion.desborde}px`] : []), ...(a.ampliacion.firmaVisible ? [] : ['firma no visible al 200 %']),
      ...a.pieTapado.map((n) => `firma sobre el pie: ${n}`)].map((n) => `  ${a.sesion} ${a.ruta} ${n}`));
    const conObservaciones = estadosAuditados.filter((e) => e.axe.length || e.focoFuera);
    console.log(`Estados internos auditados: ${estadosAuditados.length}; modales: ${estadosAuditados.filter((e) => e.modal).length}; con observaciones: ${conObservaciones.length}`);
    conObservaciones.forEach((e) => console.log(`  ${e.captura} foco_fuera=${e.focoFuera} ${e.axe.join(' ; ')}`));
    console.log(`Vistas auditadas: ${auditorias.length}; controles alcanzados con Tab: ${auditorias.reduce((n, a) => n + a.teclado.alcanzados, 0)}; observaciones: ${lineas.length}`);
    for (const linea of lineas.slice(0, 80)) console.log(linea);
  }
  if (ampliado) {
    const medidas = auditorias.flatMap((a) => Object.entries(a.contrasteImagenes).flatMap(([ancho, lista]) => lista.map((m) => ({ sesion: a.sesion, ruta: a.ruta, ancho, ...m }))));
    const medidos = medidas.filter((m) => m.medido);
    const bajoMinimo = medidos.filter((m) => m.p5 < m.minimoRequerido);
    console.log(`Contraste sobre imágenes: textos ${medidas.length}; medidos por píxeles ${medidos.length}; no medibles ${medidas.length - medidos.length}; con 5 % de píxeles bajo el mínimo: ${bajoMinimo.length}; con algún píxel bajo el mínimo: ${medidos.filter((m) => m.minima < m.minimoRequerido).length}`);
    for (const m of bajoMinimo.slice(0, 40)) console.log(`  ${m.sesion} ${m.ruta} ${m.ancho}px p5=${m.p5.toFixed(2)} mín=${m.minima.toFixed(2)} (se pide ${m.minimoRequerido}) ${m.clase} «${m.texto}»`);
  }
  console.log(`Hallazgos de red y consola: ${hallazgos.length}`);
  for (const linea of new Set(hallazgos.map((h) => `  ${h.sesion} ${h.tipo} ${h.detalle}`))) console.log(linea);
}

main().catch((error) => {
  console.error(error.message);
  process.exitCode = 1;
});
