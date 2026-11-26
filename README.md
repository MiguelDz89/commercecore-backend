# commercecore-backend

## Configuración de CommerceCore

El proyecto usa Java 21 y Quarkus 3. Incluye REST con Jackson, Panache,
validación, el controlador JDBC de PostgreSQL, Flyway, OpenAPI, Health y OIDC.
Las pruebas disponen de Quarkus Test, REST Assured y Quarkus Test Security.

Inyecta las siguientes variables en el entorno del proceso. Obtén las
credenciales de un gestor de secretos o de una sesión local autorizada.

| Variable | Valor |
| --- | --- |
| `DB_JDBC_URL` | URL JDBC de PostgreSQL, por ejemplo `jdbc:postgresql://servidor:5432/commercecore?sslmode=verify-full` |
| `DB_PASSWORD` | Contraseña de `commercecore_runtime` |
| `DB_MIGRATOR_PASSWORD` | Contraseña de `commercecore_migrator` para el paso previo |
| `DB_BOOTSTRAP_USERNAME`, `DB_BOOTSTRAP_PASSWORD` | Administrador autorizado para el aprovisionamiento inicial |
| `QUARKUS_OIDC_AUTH_SERVER_URL` | URL del proveedor OIDC |
| `QUARKUS_OIDC_CLIENT_ID` | Identificador del cliente OIDC, cuando lo requiera el proveedor |
| `QUARKUS_OIDC_CREDENTIALS_SECRET` | Secreto del cliente, cuando lo requiera el proveedor |

Los endpoints protegidos requieren identidad y autorizaciones OIDC. Mantén la
configuración del cliente OIDC correspondiente al entorno.

Para conexiones remotas, configura el certificado raíz confiable del servidor
en el entorno PostgreSQL JDBC y usa verificación TLS apropiada.

La línea base activa V1–V6 está en `src/main/resources/db/migration`. Las
migraciones incrementales empiezan en V7. V1–V13 históricos se conservan en
`src/test/resources/db/p1-history` para reproducción independiente. Aplica
la nueva línea base inicialmente en una base vacía. La serie activa reutiliza
números de versión con checksums distintos de la serie histórica.

OpenAPI está disponible en `/q/openapi`; Swagger UI está disponible por defecto
en desarrollo y pruebas en `/q/swagger-ui`. Los checks están en `/q/health`,
`/q/health/live` y `/q/health/ready`.

Ejecuta Surefire y Failsafe con Java 21 y Docker local mediante
`mvnw.cmd clean verify "-DskipITs=false" "-Dquarkus.datasource.devservices.enabled=false"`
en Windows o el equivalente con `./mvnw` en Unix. El parámetro de Dev Services
de PostgreSQL se fija durante la compilación del JAR de prueba. Los fixtures
provisionan PostgreSQL y Keycloak temporales y aplican Flyway fuera de Quarkus.

El módulo Media
incorporará AWS SDK for Java v2 (`software.amazon.awssdk:s3`, que incluye el
presigner) y la importación Excel incorporará `org.apache.poi:poi-ooxml` cuando
se implementen esas funcionalidades.

This project uses Quarkus, the Supersonic Subatomic Java Framework.

If you want to learn more about Quarkus, please visit its website: <https://quarkus.io/>.

## Arranque coordinado del JAR

Construye con Java 21 mediante `mvnw.cmd -DskipTests package` (o
`./mvnw -DskipTests package` en Unix). Conserva la carpeta completa
`target/quarkus-app`.

```powershell
# Una vez, sobre una base vacía aprobada.
pwsh -File scripts/database-start.ps1 -Mode provision
# En cada arranque, con las credenciales de migrador y runtime disponibles.
pwsh -File scripts/database-start.ps1 -Mode start
```

`provision` crea los tres roles técnicos en una transacción. Requiere un
administrador autorizado y roles aún inexistentes en el clúster. El owner es
NOLOGIN y el migrador lo asume mediante `SET ROLE`. Si los roles ya existen,
verifica ownership y ACL según el catálogo antes de usar `start`.

`start` aplica y valida las migraciones empaquetadas con
`commercecore_migrator`. Si Flyway falla, devuelve un código distinto de cero
antes de iniciar Quarkus. El JAR usa `commercecore_runtime`, con migrate y
validate Flyway al arranque desactivados. El proceso del JAR recibe sus
credenciales de runtime. Usa el mismo comando en CI/CD y conserva el bundle
validado como unidad. `-PackageDir` permite indicar otra ubicación del bundle.

Para bases persistentes preexistentes, el corte y el traslado de datos requieren
autorización independiente, respaldo y restauración ensayados. Consulta el
[manifiesto y procedimiento de promoción](docs/refinamiento/CommerceCore_Flyway_Candidata_SHA256.md).

## Related Guides

- Flyway ([guide](https://quarkus.io/guides/flyway)): Handle your database schema migrations
- Hibernate Validator ([guide](https://quarkus.io/guides/validation)): Bean validation using Hibernate Validator and Jakarta Validation annotations
- JDBC Driver - PostgreSQL ([guide](https://quarkus.io/guides/datasource)): Connect to PostgreSQL via JDBC
- SmallRye OpenAPI ([guide](https://quarkus.io/guides/openapi-swaggerui)): Generate OpenAPI schemas and serve Swagger UI for REST API documentation
- REST Jackson ([guide](https://quarkus.io/guides/rest#json-serialisation)): Jackson serialization support for Quarkus REST. This extension is not compatible with the quarkus-resteasy extension, or any of the extensions that depend on it
- OpenID Connect ([guide](https://quarkus.io/guides/security-openid-connect)): Secure applications with OpenID Connect and OAuth 2.0 using bearer tokens and authorization code flow
- Hibernate ORM with Panache ([guide](https://quarkus.io/guides/hibernate-orm-panache)): Simplified JPA/Hibernate data access layer with active record and repository patterns
- SmallRye Health ([guide](https://quarkus.io/guides/smallrye-health)): Monitor service health

## Provided Code

### Hibernate ORM

Create your first JPA entity

[Related guide section...](https://quarkus.io/guides/hibernate-orm)


[Related Hibernate with Panache section...](https://quarkus.io/guides/hibernate-orm-panache)


### REST

Easily start your REST Web Services

[Related guide section...](https://quarkus.io/guides/getting-started-reactive#reactive-jax-rs-resources)

### SmallRye Health

Monitor your application's health using SmallRye Health

[Related guide section...](https://quarkus.io/guides/smallrye-health)
