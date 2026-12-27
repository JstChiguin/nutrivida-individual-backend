# Seguridad

NutriVida es un proyecto de demostración con datos ficticios. No está auditado externamente ni preparado para datos reales.

Para informar un problema: contacto@chiguin.com.

## Cadenas ficticias que un escáner puede marcar

| Tipo | Dónde | Uso |
|---|---|---|
| Secreto JWT de prueba | Pruebas automatizadas | Solo firma tokens de las pruebas |
| Hash BCrypt fijo | `mongodb/02_semillas_ficticias.js` (etapa anterior) | Cuentas ficticias de la etapa MongoDB |
| URI con credenciales de ejemplo | Guiones y pruebas de inspección | Comprueban que no se impriman secretos |

Los secretos reales de una instalación local se generan en `secretos-postgresql/`, que está excluida de Git y de las imágenes.

## Incidencia abierta: GHSA-j78m-9g88-c867 (CVE-2026-142242)

Actualizado el 27-12-2026 · by Chiguin

| Aspecto | Detalle |
|---|---|
| Aviso | [GHSA-j78m-9g88-c867](https://github.com/advisories/GHSA-j78m-9g88-c867), severidad alta: agotamiento de memoria al descomprimir un JWE |
| Componente | `io.jsonwebtoken:jjwt-impl` hasta 0.13.0; en uso: 0.13.0, la última publicada, sin versión corregida |
| Condición del ataque | Un analizador que descifre JWE y un atacante que conozca la clave pública del destinatario |
| Exposición del backend | No se identificó una ruta explotable: los analizadores solo verifican firmas (`parseSignedClaims`) y no configuran claves de descifrado |
| Mitigación | `FormatoToken` rechaza, antes de analizar, todo lo que no sea un token de tres partes de hasta 8 192 caracteres (un JWE tiene cinco) |
| Verificación | `FormatosDeTokenPruebas`: JWE comprimido (RSA-OAEP y directo), sin firma, demasiado largo y token propio válido |
| Riesgo residual | La biblioteca vulnerable sigue presente. Agregar en el futuro descifrado de JWE reabriría la exposición. No se ejecutó una bomba de descompresión ni hubo auditoría externa |
| Seguimiento | La alerta de Dependabot permanece abierta. `.github/dependabot.yml` comprueba cada semana si hay versiones nuevas de `io.jsonwebtoken`. Revisar en cada entrega, y al menos mensualmente, si existe una versión posterior a 0.13.0; al publicarse, actualizar y repetir las pruebas |
