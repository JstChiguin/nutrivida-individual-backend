# NutriVida · Backend (desarrollo individual)

**Versión 3.0.0** · by Chiguin · Actualizado el 27-12-2026

Tres microservicios Spring Boot (autenticación, clínico y agenda) y un módulo común para **Clínica NutriVida**, una clínica ficticia. Persisten en PostgreSQL.

**Interfaz:** [nutrivida-individual-frontend](https://github.com/JstChiguin/nutrivida-individual-frontend) · **Demostración:** https://nutrivida.chiguin.com (no usa este backend; emula sus contratos en el navegador).

## Origen y autoría

NutriVida nació como un **proyecto académico colaborativo**. El código de esa etapa es de autoría compartida por el equipo original y su historial está en [JstChiguin/NutriVida_Grupal](https://github.com/JstChiguin/NutriVida_Grupal). Este repositorio contiene la **continuación individual** y parte de un historial nuevo, que no atribuye el código originalmente compartido a una sola persona.

Aportes de la continuación individual: migración de MongoDB a PostgreSQL con Flyway e identidades de mínimo privilegio, endurecimiento de autenticación y límites de intentos, tokens RS256, modalidad demostrativa aislada por esquema, pruebas y documentación.

No se incluye licencia de distribución: todos los derechos permanecen reservados y el código compartido conserva a sus autores.

## Reconocimientos

- **Proyecto académico grupal** (asignatura Desarrollo Fullstack II, Duoc UC): trabajo colaborativo de Arlette, Victoria y Chiguin.
- **Orientación académica:** el profesor de la asignatura.
- **Continuación individual:** desarrollada por Chiguin a partir de ese proyecto. Los aportes de esta etapa no atribuyen a una sola persona el código compartido.

## Tecnologías

Java 21, Spring Boot 4, Spring Security, JWT, BCrypt, PostgreSQL, Flyway, OpenAPI/Swagger, Maven, JUnit, Docker y GitHub Actions. La carpeta `mongodb/` es antecedente de la etapa académica.

## Probar

Requiere JDK 21, Maven y un PostgreSQL desechable en `localhost:55432`. Sin él, las pruebas de integración se omiten.

```bash
export NUTRIVIDA_PG_CONTRASENA_PRUEBAS=<contraseña del PostgreSQL desechable>
mvn -B verify
```

## Ejecutar con Docker

`despliegue/postgresql/` contiene el Compose y los guiones que generan secretos locales (`preparar-secretos.mjs`, `iniciar.mjs`).

## Documentación

- [Requisitos y manual](docs/REQUISITOS_Y_MANUAL.md)
- [Referencia de API](docs/API_REFERENCIA.md)
- [Arquitectura y modelo](docs/POSTGRESQL_ARQUITECTURA_Y_MODELO.md)
- [Diagramas](docs/DIAGRAMAS.md)
- [Diccionario de datos](docs/DICCIONARIO_DE_DATOS.md)

## Alcance

Datos ficticios. No está auditado, certificado ni preparado para datos de pacientes reales.
