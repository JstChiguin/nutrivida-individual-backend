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
