import { execFileSync } from 'node:child_process';
import { readFileSync } from 'node:fs';

const fuenteDeAxe = process.env.NUTRIVIDA_AXE ? readFileSync(process.env.NUTRIVIDA_AXE, 'utf8') : null;
const NIVELES_DE_AXE = ['wcag2a', 'wcag2aa', 'wcag21a', 'wcag21aa', 'best-practice'];

const pausa = (ms) => new Promise((resolver) => setTimeout(resolver, ms));

const REVISAR_ESTRUCTURA = `(() => {
  const problemas = [];
  if (!document.documentElement.lang) problemas.push('documento sin idioma');
  if (document.querySelectorAll('main').length !== 1) problemas.push('regiones main: ' + document.querySelectorAll('main').length);
  const principales = [...document.querySelectorAll('h1')].filter((e) => e.offsetParent !== null);
  if (principales.length !== 1) problemas.push('encabezados de primer nivel: ' + principales.length);
  for (const imagen of document.querySelectorAll('img:not([alt])')) problemas.push('imagen sin texto alternativo: ' + imagen.getAttribute('src'));
  const identificadores = [...document.querySelectorAll('[id]')].map((e) => e.id);
  for (const repetido of new Set(identificadores.filter((id, i) => identificadores.indexOf(id) !== i))) problemas.push('identificador repetido: ' + repetido);
  let anterior = 1;
  for (const titulo of [...document.querySelectorAll('h1, h2, h3, h4, h5, h6')].filter((e) => e.offsetParent !== null)) {
    const nivel = Number(titulo.tagName[1]);
    if (nivel > anterior + 1) problemas.push('salto de encabezado h' + anterior + ' a h' + nivel + ': ' + titulo.textContent.trim().slice(0, 40));
    anterior = nivel;
  }
  return problemas;
})()`;

const ROLES_CON_NOMBRE = new Set(['button', 'link', 'textbox', 'combobox', 'checkbox', 'radio', 'tab', 'searchbox', 'spinbutton', 'menuitem']);

const DESCRIBIR_FOCO = `(() => {
  const e = document.activeElement;
  if (!e || e === document.body) return null;
  if (!e.dataset.recorridoFoco) e.dataset.recorridoFoco = String(Math.random());
  const estilo = getComputedStyle(e);
  const visible = (estilo.outlineStyle !== 'none' && parseFloat(estilo.outlineWidth) > 0) || estilo.boxShadow !== 'none'
    || e.matches('input[type=date], input[type=datetime-local], input[type=time]');
  return { marca: e.dataset.recorridoFoco, visible, nombre: (e.tagName + ' ' + (e.getAttribute('aria-label') ?? e.textContent ?? e.id)).trim().slice(0, 60) };
})()`;

const FIRMA_SOBRE_EL_PIE = `(() => {
  window.scrollTo(0, document.documentElement.scrollHeight);
  const firma = document.querySelector('[data-firma-programa]')?.getBoundingClientRect();
  if (!firma) return ['sin firma'];
  return [...document.querySelectorAll('footer a, footer button')].filter((e) => {
    const c = e.getBoundingClientRect();
    return c.width > 0 && c.left < firma.right && c.right > firma.left && c.top < firma.bottom && c.bottom > firma.top;
  }).map((e) => e.textContent.trim() || e.getAttribute('aria-label'));
})()`;

async function nombresAusentes(pagina) {
  const { nodes } = await pagina.enviar('Accessibility.getFullAXTree', {});
  return nodes.filter((n) => !n.ignored && ROLES_CON_NOMBRE.has(n.role?.value) && !String(n.name?.value ?? '').trim())
    .map((n) => `control sin nombre accesible: ${n.role.value}`);
}

export async function auditarEstado(pagina, captura) {
  const axe = await analizarConAxe(pagina);
  const hayModal = await pagina.evaluar('Boolean(document.querySelector("[role=dialog]"))');
  if (!hayModal) return { captura, axe, modal: false, focoFuera: 0 };
  let focoFuera = 0;
  for (let paso = 0; paso < 8; paso += 1) {
    await pagina.tecla('Tab', 9);
    if (!await pagina.evaluar('Boolean(document.querySelector("[role=dialog]")?.contains(document.activeElement))')) focoFuera += 1;
  }
  return { captura, axe, modal: true, focoFuera };
}

async function analizarConAxe(pagina) {
  if (!fuenteDeAxe) return [];
  await pagina.evaluar(`${fuenteDeAxe};true`);
  return pagina.evaluar(`axe.run(document, { runOnly: ${JSON.stringify(NIVELES_DE_AXE)} }).then((informe) => informe.violations.map((v) =>
    v.id + ' (' + v.impact + ', ' + v.nodes.length + '): ' + v.nodes.slice(0, 2).map((n) => n.target.join(' ')).join(' | ')))`);
}

async function recorrerConTeclado(pagina) {
  await pagina.evaluar('window.scrollTo(0, 0); document.activeElement?.blur(); document.querySelectorAll("[data-recorrido-foco]").forEach((e) => delete e.dataset.recorridoFoco); true');
  const vistos = new Set();
  const sinFoco = new Set();
  let repeticiones = 0;
  for (let i = 0; i < 160 && repeticiones < 3; i += 1) {
    for (const type of ['keyDown', 'keyUp']) await pagina.enviar('Input.dispatchKeyEvent', { type, key: 'Tab', code: 'Tab', windowsVirtualKeyCode: 9 });
    await pausa(60);
    const foco = await pagina.evaluar(DESCRIBIR_FOCO);
    if (!foco) continue;
    if (vistos.has(foco.marca)) { repeticiones += 1; continue; }
    repeticiones = 0;
    vistos.add(foco.marca);
    if (!foco.visible) sinFoco.add(foco.nombre);
  }
  return { alcanzados: vistos.size, sinFoco: [...sinFoco] };
}

const BUSCAR_TEXTOS_SOBRE_IMAGEN = `(() => {
  const lienzo = document.createElement('canvas').getContext('2d', { willReadFrequently: true });
  const color = (valor) => {
    lienzo.clearRect(0, 0, 1, 1);
    lienzo.fillStyle = valor;
    lienzo.fillRect(0, 0, 1, 1);
    const [r, g, b, a] = lienzo.getImageData(0, 0, 1, 1).data;
    return [r, g, b, a / 255];
  };
  document.querySelectorAll('[data-cv-n]').forEach((e) => e.removeAttribute('data-cv-n'));
  const candidatos = [];
  for (const elemento of document.querySelectorAll('body *')) {
    if (![...elemento.childNodes].some((n) => n.nodeType === 3 && n.textContent.trim().length > 1)) continue;
    const estilo = getComputedStyle(elemento);
    const caja = elemento.getBoundingClientRect();
    if (caja.width < 2 || caja.height < 2 || estilo.visibility === 'hidden' || elemento.closest('[aria-hidden=true], :disabled, .visually-hidden, .leaflet-container, option, [hidden]')) continue;
    let imagen = false;
    let opacidad = 1;
    for (let actual = elemento; actual; actual = actual.parentElement) {
      const propio = getComputedStyle(actual);
      opacidad *= Number(propio.opacity);
      if (propio.backgroundImage !== 'none') imagen = true;
      if (!imagen && color(propio.backgroundColor)[3] >= 1) break;
    }
    if (!imagen || opacidad === 0) continue;
    const tinta = color(estilo.color);
    tinta[3] *= opacidad;
    const tamano = parseFloat(estilo.fontSize);
    candidatos.push({ n: candidatos.length, texto: elemento.textContent.trim().slice(0, 50), clase: String(elemento.className).slice(0, 60), tinta,
      minimo: tamano >= 24 || (tamano >= 18.66 && Number(estilo.fontWeight) >= 700) ? 3 : 4.5 });
    elemento.setAttribute('data-cv-n', String(candidatos.length - 1));
  }
  return candidatos;
})()`;

const PREPARAR_MEDICION = (n) => `(() => {
  let estilo = document.getElementById('cv-oculto');
  if (!estilo) {
    estilo = document.head.appendChild(document.createElement('style'));
    estilo.id = 'cv-oculto';
    estilo.textContent = 'html{scroll-behavior:auto!important}[data-cv-oculto]{color:transparent!important;-webkit-text-fill-color:transparent!important;text-shadow:none!important;caret-color:transparent!important}';
  }
  document.querySelectorAll('[data-cv-oculto]').forEach((e) => e.removeAttribute('data-cv-oculto'));
  const elemento = document.querySelector('[data-cv-n="${n}"]');
  if (!elemento) return null;
  elemento.scrollIntoView({ block: 'center', inline: 'nearest', behavior: 'instant' });
  elemento.setAttribute('data-cv-oculto', '');
  const cajas = [];
  for (const nodo of elemento.childNodes) {
    if (nodo.nodeType !== 3 || !nodo.textContent.trim()) continue;
    const rango = document.createRange();
    rango.selectNodeContents(nodo);
    for (const r of rango.getClientRects()) {
      const x = Math.max(0, Math.floor(r.left)); const y = Math.max(0, Math.floor(r.top));
      const w = Math.min(window.innerWidth, Math.ceil(r.right)) - x; const h = Math.min(window.innerHeight, Math.ceil(r.bottom)) - y;
      if (w > 1 && h > 1) cajas.push({ x, y, w, h });
    }
  }
  return cajas;
})()`;

const CALCULAR_RAZONES = (datos, cajas, clip, tinta) => `new Promise((resolver) => {
  const imagen = new Image();
  imagen.onload = () => {
    const lienzo = document.createElement('canvas');
    lienzo.width = imagen.width; lienzo.height = imagen.height;
    const contexto = lienzo.getContext('2d', { willReadFrequently: true });
    contexto.drawImage(imagen, 0, 0);
    const tinta = ${JSON.stringify(tinta)};
    const lum = (r, g, b) => [r, g, b].map((c) => { const k = c / 255; return k <= 0.03928 ? k / 12.92 : ((k + 0.055) / 1.055) ** 2.4; }).reduce((s, c, i) => s + c * [0.2126, 0.7152, 0.0722][i], 0);
    const razones = [];
    for (const caja of ${JSON.stringify(cajas)}) {
      const { data } = contexto.getImageData(caja.x - ${clip.x}, caja.y - ${clip.y}, caja.w, caja.h);
      for (let i = 0; i < data.length; i += 4) {
        const t = [0, 1, 2].map((k) => tinta[k] * tinta[3] + data[i + k] * (1 - tinta[3]));
        const a = lum(t[0], t[1], t[2]); const b = lum(data[i], data[i + 1], data[i + 2]);
        razones.push((Math.max(a, b) + 0.05) / (Math.min(a, b) + 0.05));
      }
    }
    razones.sort((x, y) => x - y);
    resolver({ minima: razones[0], p5: razones[Math.floor(razones.length * 0.05)], mediana: razones[Math.floor(razones.length / 2)], pixeles: razones.length });
  };
  imagen.onerror = () => resolver(null);
  imagen.src = 'data:image/png;base64,${datos}';
})`;

export async function medirSobreImagenes(pagina) {
  const candidatos = await pagina.evaluar(BUSCAR_TEXTOS_SOBRE_IMAGEN);
  const resultados = [];
  for (const candidato of candidatos) {
    const cajas = await pagina.evaluar(PREPARAR_MEDICION(candidato.n));
    if (!cajas?.length) { resultados.push({ texto: candidato.texto, clase: candidato.clase, medido: false }); continue; }
    await pausa(120);
    const x = Math.min(...cajas.map((c) => c.x)); const y = Math.min(...cajas.map((c) => c.y));
    const clip = { x, y, width: Math.max(...cajas.map((c) => c.x + c.w)) - x, height: Math.max(...cajas.map((c) => c.y + c.h)) - y, scale: 1 };
    const { data } = await pagina.enviar('Page.captureScreenshot', { format: 'png', clip });
    const razones = await pagina.evaluar(CALCULAR_RAZONES(data, cajas, { x, y }, candidato.tinta));
    resultados.push({ texto: candidato.texto, clase: candidato.clase, medido: Boolean(razones), minimoRequerido: candidato.minimo, ...razones });
  }
  await pagina.evaluar('document.querySelectorAll("[data-cv-oculto]").forEach((e) => e.removeAttribute("data-cv-oculto")); true');
  return resultados;
}

export async function auditarVista(pagina) {
  await pagina.dimensionar(1280);
  await pagina.reposar();
  const estructura = await pagina.evaluar(REVISAR_ESTRUCTURA);
  const nombres = await nombresAusentes(pagina);
  const axe = await analizarConAxe(pagina);
  const contrasteImagenes = { 1280: await medirSobreImagenes(pagina) };
  await pagina.evaluar('window.scrollTo(0, 0); true');
  const teclado = await recorrerConTeclado(pagina);
  await pagina.enviar('Emulation.setDeviceMetricsOverride', { width: 640, height: 400, deviceScaleFactor: 2, mobile: false });
  await pausa(300);
  const ampliacion = await pagina.evaluar(`(() => {
    const firma = document.querySelector('[data-firma-programa]')?.getBoundingClientRect();
    return { desborde: document.documentElement.scrollWidth - document.documentElement.clientWidth,
      firmaVisible: Boolean(firma && firma.right <= window.innerWidth && firma.bottom <= window.innerHeight) };
  })()`);
  await pagina.dimensionar(390);
  await pausa(250);
  contrasteImagenes[390] = await medirSobreImagenes(pagina);
  await pagina.evaluar('window.scrollTo(0, 0); true');
  const pieTapado = await pagina.evaluar(FIRMA_SOBRE_EL_PIE);
  await pagina.dimensionar(1280);
  await pausa(150);
  pieTapado.push(...await pagina.evaluar(FIRMA_SOBRE_EL_PIE));
  await pagina.evaluar('window.scrollTo(0, 0); true');
  return { estructura, nombres, axe, teclado, ampliacion, pieTapado, contrasteImagenes };
}

const elegir = async (pagina, selector, valor) => {
  await pagina.esperar(`Boolean(document.querySelector(${JSON.stringify(selector)}))`, selector);
  await pagina.evaluar(`(() => {
    const campo = document.querySelector(${JSON.stringify(selector)});
    Object.getOwnPropertyDescriptor(Object.getPrototypeOf(campo), 'value').set.call(campo, ${JSON.stringify(valor)});
    campo.dispatchEvent(new Event('input', { bubbles: true }));
    campo.dispatchEvent(new Event('change', { bubbles: true }));
    return true;
  })()`);
  await pagina.reposar();
};

const marcaEnLetras = () => String(Date.now()).replace(/\d/g, (digito) => 'abcdefghij'[digito]);

const exigir = (condicion, descripcion) => {
  if (!condicion) throw new Error(descripcion);
};

export async function revisarSesion(pagina, contrasena) {
  const correo = 'paciente.002@nutrivida.demo';
  await pagina.iniciarSesion(correo, contrasena);
  await pagina.visitar('/mis-citas');
  await pagina.esperar('location.pathname === "/mis-citas"', 'la sesión se conserva al recargar');
  const renovacion = await pagina.evaluar(`(async () => {
    const respuesta = await fetch('/autenticacion/api/v1/autenticacion/refrescar', { method: 'POST', credentials: 'include', headers: { 'X-Nutrivida-Csrf': '1' } });
    return respuesta.status;
  })()`);
  exigir(renovacion === 200, `renovación de sesión: ${renovacion}`);
  await pagina.evaluar(`(() => {
    const sesion = JSON.parse(sessionStorage.getItem('nutrivida.sesion'));
    const clave = ['tokenAcceso', 'token', 'accessToken'].find((c) => sesion[c]);
    sesion[clave] = sesion[clave].slice(0, -6) + 'AAAAAA';
    sessionStorage.setItem('nutrivida.sesion', JSON.stringify(sesion));
    return true;
  })()`);
  await pagina.visitar('/mis-citas');
  await pagina.esperar('location.pathname === "/mis-citas" && document.querySelector("main")?.textContent.length > 40', 'token inválido renovado de forma automática');
  await pagina.capturar('sesion_renovada');
  const revocacion = await pagina.evaluar(`(async () => {
    const sesion = JSON.parse(sessionStorage.getItem('nutrivida.sesion'));
    const token = sesion.tokenAcceso ?? sesion.token ?? sesion.accessToken;
    const cabeceras = { Authorization: 'Bearer ' + token, 'X-Nutrivida-Csrf': '1' };
    const antes = (await fetch('/autenticacion/api/v1/autenticacion/yo', { headers: cabeceras })).status;
    const cierre = (await fetch('/autenticacion/api/v1/autenticacion/cerrar-sesion', { method: 'POST', credentials: 'include', headers: cabeceras })).status;
    const despues = (await fetch('/autenticacion/api/v1/autenticacion/yo', { headers: cabeceras })).status;
    const clinico = (await fetch('/clinico/api/v1/pacientes/yo', { headers: cabeceras })).status;
    const refresco = (await fetch('/autenticacion/api/v1/autenticacion/refrescar', { method: 'POST', credentials: 'include', headers: cabeceras })).status;
    return { antes, cierre, despues, clinico, refresco };
  })()`);
  exigir(revocacion.antes === 200 && revocacion.despues === 401 && revocacion.clinico === 401 && revocacion.refresco === 401,
    `revocación incompleta: ${JSON.stringify(revocacion)}`);
  return { renovacion, ...revocacion };
}

export async function revisarContactoYCorreo(visitante) {
  const nombre = `Consulta Ficticia ${marcaEnLetras()}`;
  await visitante.visitar('/contacto');
  await visitante.llenar('Nombre completo', nombre);
  await visitante.llenar('Correo electrónico', 'consulta.ficticia@nutrivida.demo');
  await visitante.llenar('Motivo de consulta', 'deportiva');
  await visitante.llenar('Mensaje', `Mensaje ficticio del recorrido automatizado: ${nombre}.`);
  await visitante.evaluar('document.querySelector("#privacidad").click(); true');
  await visitante.pulsar('Enviar Mensaje');
  await visitante.texto('¡Mensaje recibido con éxito!');
  await visitante.capturar('operacion_contacto_enviado', true);
  await visitante.evaluar('document.querySelector(".pie-profesional-copiar").click(); true');
  await visitante.texto('Correo copiado');
  exigir(await visitante.evaluar('navigator.clipboard.readText()') === 'contacto@chiguin.com', 'el portapapeles no contiene el correo');
  await visitante.evaluar('window.scrollTo(0, document.documentElement.scrollHeight); true');
  await pausa(300);
  const { data } = await visitante.enviar('Page.captureScreenshot', { format: 'png' });
  return { nombre, captura: data };
}

export async function gestionarSolicitud(administrador, nombre) {
  await administrador.visitar('/administracion');
  await administrador.pulsar('Solicitudes de contacto');
  const selector = `select[aria-label="Estado de la solicitud de ${nombre}"]`;
  await elegir(administrador, selector, 'EN_REVISION');
  await elegir(administrador, selector, 'RESUELTA');
  await administrador.visitar('/administracion');
  await administrador.pulsar('Solicitudes de contacto');
  await administrador.esperar(`document.querySelector(${JSON.stringify(selector)})?.value === 'RESUELTA'`, 'estado persistido');
  await administrador.capturar('administrador_solicitud_resuelta', true);
}

export async function gestionarUsuarios(administrador, contrasena) {
  const marca = Date.now();
  const correo = `cuenta.${marca}@nutrivida.demo`;
  const nombre = `Cuenta Ficticia ${marcaEnLetras()}`;
  const editado = `${nombre} Editada`;
  await administrador.visitar('/administracion');
  await administrador.llenar('Nombre completo', nombre);
  await administrador.llenar('Correo', correo);
  await administrador.llenar('Contraseña inicial', contrasena);
  await administrador.llenar('Rol', 'ADMINISTRADOR');
  await administrador.pulsar('Crear usuario');
  await administrador.texto('Usuario creado');
  await administrador.llenar('Buscar', correo);
  const fila = `[...document.querySelectorAll('tbody tr')].find((e) => e.textContent.includes('${correo}'))`;
  await administrador.esperar(`Boolean(${fila})`, 'cuenta creada');
  await administrador.pulsar('Editar cuenta', fila);
  await administrador.llenar('Nombre completo', editado, 'document.querySelector("form[aria-label^=Editar]")');
  await administrador.pulsar('Guardar cambios');
  await administrador.esperar(`(${fila})?.textContent.includes('Editada')`, 'nombre editado');
  await elegir(administrador, `select[aria-label="Rol de ${editado}"]`, 'NUTRICIONISTA');
  await administrador.pulsar('Sí, cambiar el rol');
  await administrador.esperar(`document.querySelector('select[aria-label="Rol de ${editado}"]')?.value === 'NUTRICIONISTA'`, 'rol cambiado');
  const ingresar = () => administrador.evaluar(`(async () => (await fetch('/autenticacion/api/v1/autenticacion/iniciar-sesion', {
    method: 'POST', credentials: 'omit', headers: { 'Content-Type': 'application/json', 'X-Nutrivida-Csrf': '1' },
    body: ${JSON.stringify(JSON.stringify({ correo, contrasena }))} })).status)()`);
  await administrador.pulsar('Desactivar', fila);
  await administrador.pulsar('Sí, desactivar la cuenta');
  await administrador.esperar(`(${fila})?.textContent.includes('Inactivo')`, 'cuenta inactiva');
  const inactiva = await ingresar();
  await administrador.pulsar('Activar', fila);
  await administrador.esperar(`!(${fila})?.textContent.includes('Inactivo')`, 'cuenta activa');
  const activa = await ingresar();
  exigir(inactiva === 403 && activa === 200, `acceso según estado: inactiva ${inactiva}, activa ${activa}`);
  await administrador.capturar('administrador_cuenta_gestionada', true);
  await administrador.pulsar('Desactivar', fila);
  await administrador.pulsar('Sí, desactivar la cuenta');
}

export async function gestionarAsignacion(administrador) {
  await administrador.visitar('/administracion');
  await administrador.pulsar('Asignaciones');
  await administrador.llenar('Buscar paciente', '');
  const primera = 'document.querySelector(".tarjeta-asignacion")';
  await administrador.esperar(`Boolean(${primera}?.querySelector("select")?.options.length > 1)`, 'profesionales disponibles');
  const nombre = await administrador.evaluar(`(() => { const s = ${primera}.querySelector('select'); return s.options[s.options.length - 1].textContent; })()`);
  await administrador.llenar('Asignar nutricionista', nombre, primera);
  await administrador.pulsar('Asignar nutricionista', primera);
  await administrador.texto('Nutricionista asignado');
  const boton = `[...${primera}.querySelectorAll('.boton-quitar-asignacion')].find((b) => b.getAttribute('aria-label').startsWith(${JSON.stringify(`Retirar a ${nombre}`)}))`;
  await administrador.esperar(`Boolean(${boton})`, 'asignación visible');
  await administrador.capturar('administrador_asignacion', true);
  await administrador.evaluar(`(${boton}).click(); true`);
  await administrador.pulsar('Sí, retirar');
  await administrador.texto('Asignación retirada');
}

export async function filtrarPorFechas(pagina, ruta, nombre, enDias) {
  await pagina.visitar(ruta);
  const fechas = () => pagina.evaluar('[...document.querySelectorAll("main li")].flatMap((e) => e.textContent.match(/\\d{2}-\\d{2}-\\d{4}/g) ?? []).map((f) => f.split("-").reverse().join("-"))');
  const hoy = enDias(0);
  await pagina.pulsar('Anteriores');
  await pagina.reposar();
  const pasadas = await fechas();
  exigir(pasadas.every((fecha) => fecha < hoy), `${ruta}: el atajo Anteriores muestra fechas de hoy en adelante`);
  await pagina.pulsar('Próximos 7 días');
  await pagina.reposar();
  exigir((await fechas()).every((fecha) => fecha >= hoy && fecha <= enDias(6)), `${ruta}: el atajo semanal muestra otras fechas`);
  await pagina.pulsar('Todas las fechas');
  await pagina.llenar('Desde', enDias(-3650));
  await pagina.llenar('Hasta', enDias(-3640));
  await pagina.reposar();
  exigir((await fechas()).length === 0, `${ruta}: un rango sin citas sigue mostrando citas`);
  await pagina.llenar('Desde', enDias(10));
  await pagina.llenar('Hasta', enDias(1));
  await pagina.texto('La fecha final es anterior a la inicial');
  await pagina.capturar(`filtro_de_fechas_${nombre}`);
  await pagina.pulsar('Todas las fechas');
}

export async function filtrarReportes(administrador, enDias) {
  await administrador.visitar('/reportes');
  const contenido = () => administrador.evaluar('document.querySelector("main").innerText');
  const sinFiltro = await contenido();
  await administrador.llenar('Desde', enDias(-3650));
  await administrador.llenar('Hasta', enDias(-3640));
  await administrador.reposar();
  const vacio = await contenido();
  exigir(vacio !== sinFiltro, 'el filtro de fechas no cambió los reportes');
  await administrador.capturar('administrador_reportes_filtrados', true);
  await administrador.llenar('Desde', enDias(-90));
  await administrador.llenar('Hasta', enDias(0));
  await administrador.reposar();
  exigir(await contenido() !== vacio, 'el periodo con datos no cambió los reportes');
}

export async function rechazarSolicitud(paciente, nutricionista, reservar, buscar) {
  const motivo = `Rechazo automatizado ${Date.now()}`;
  await reservar(paciente, motivo, 130);
  await nutricionista.visitar('/agenda');
  const tarjeta = `[...document.querySelectorAll("li")].find((e) => e.textContent.includes(${JSON.stringify(motivo)}))`;
  await buscar(nutricionista, tarjeta, 'cita por rechazar');
  await nutricionista.pulsar('Rechazar cita', tarjeta);
  await nutricionista.llenar('Motivo del rechazo', 'Sin disponibilidad ficticia');
  await nutricionista.pulsar('Confirmar rechazo', tarjeta);
  await nutricionista.texto('Cita rechazada');
  await paciente.visitar('/mis-citas');
  await paciente.esperar(`[...document.querySelectorAll('.cita-tarjeta')].some((e) => e.textContent.includes('Rechazada'))`, 'rechazo visible para el paciente');
  await paciente.capturar('operacion_cita_rechazada', true);
}

export async function cerrarCitasPasadas(nutricionista) {
  await nutricionista.visitar('/agenda');
  await nutricionista.llenar('Estado', 'CONFIRMADA');
  await nutricionista.reposar();
  await nutricionista.pulsar('Registrar atención realizada');
  await nutricionista.pulsar('Sí, registrar atención');
  await nutricionista.texto('Atención registrada');
  await nutricionista.pulsar('Registrar inasistencia');
  await nutricionista.pulsar('Sí, registrar inasistencia');
  await nutricionista.texto('Inasistencia registrada');
  await nutricionista.capturar('operacion_atencion_e_inasistencia', true);
}

function consultarSql(proyecto, base, sentencia) {
  return execFileSync('docker', ['exec', `${proyecto}-postgresql-1`, 'psql', '-U', 'postgres', '-d', base, '-v', 'ON_ERROR_STOP=1', '-tA', '-c', sentencia], { encoding: 'utf8' }).trim();
}

export function prepararCitasVencidas(proyecto, correoNutricionista, cantidad = 2) {
  if (!/^nutrivida-pg-(prueba|piloto)[a-z0-9-]*$/.test(proyecto) || !/^[a-z0-9._-]+@nutrivida\.demo$/.test(correoNutricionista)) {
    throw new Error('La preparación de citas vencidas solo se admite en un proyecto de prueba local con datos ficticios');
  }
  const usuarioId = consultarSql(proyecto, 'nutrivida_autenticacion', `SELECT id FROM usuarios WHERE correo = '${correoNutricionista}'`);
  const nutricionistaId = consultarSql(proyecto, 'nutrivida_clinico', `SELECT id FROM nutricionistas WHERE usuario_id = '${usuarioId}'`);
  if (!usuarioId || !nutricionistaId) throw new Error('No se encontró el nutricionista de la demostración');
  const existentes = Number(consultarSql(proyecto, 'nutrivida_agenda',
    `SELECT count(*) FROM citas WHERE nutricionista_id = '${nutricionistaId}' AND estado = 'CONFIRMADA' AND fin < now()`));
  if (existentes >= cantidad) return existentes;
  const falta = cantidad - existentes;
  consultarSql(proyecto, 'nutrivida_agenda', `
    WITH base AS (
      SELECT c.*, row_number() OVER (ORDER BY c.inicio DESC) AS orden
      FROM citas c WHERE c.nutricionista_id = '${nutricionistaId}' AND c.estado = 'REALIZADA'
        AND NOT EXISTS (SELECT 1 FROM ocupaciones_agenda o WHERE o.nutricionista_id = c.nutricionista_id
          AND o.bloque_inicio = c.inicio - interval '60 days')
      LIMIT ${falta}
    ), nuevas AS (
      INSERT INTO citas (id, paciente_id, nombre_paciente, nutricionista_id, nombre_nutricionista, servicio_id, nombre_servicio,
        duracion_minutos, precio_referencial, inicio, fin, motivo_consulta, estado, creada_en, actualizada_en, version)
      SELECT substr(md5('vencida' || id || orden::text), 1, 24), paciente_id, nombre_paciente, nutricionista_id, nombre_nutricionista,
        servicio_id, nombre_servicio, duracion_minutos, precio_referencial, inicio - interval '60 days', fin - interval '60 days',
        motivo_consulta, 'CONFIRMADA', creada_en - interval '61 days', actualizada_en - interval '60 days', 0
      FROM base RETURNING id, nutricionista_id, inicio
    ), eventos AS (
      INSERT INTO cita_eventos (cita_id, posicion, evento, estado, fecha, usuario_id)
      SELECT id, 0, 'CONFIRMACION', 'CONFIRMADA', inicio - interval '2 days', '${usuarioId}' FROM nuevas RETURNING cita_id
    )
    INSERT INTO ocupaciones_agenda (nutricionista_id, bloque_inicio, cita_id) SELECT nutricionista_id, inicio, id FROM nuevas`);
  return Number(consultarSql(proyecto, 'nutrivida_agenda',
    `SELECT count(*) FROM citas WHERE nutricionista_id = '${nutricionistaId}' AND estado = 'CONFIRMADA' AND fin < now()`));
}
