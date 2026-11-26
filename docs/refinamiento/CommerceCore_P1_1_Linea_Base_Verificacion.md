# CODEX-IMPL-P1-001 — Manifiesto histórico y verificación P1.1

> **DB-003.** Desde el 25/11/2026, V1–V6 ocupa la ubicación activa del [manifiesto de promoción](CommerceCore_Flyway_Candidata_SHA256.md). El manifiesto siguiente documenta las rutas originales de V1–V13. Sus copias verificadas permanecen en `src/test/resources/db/p1-history`.

> **Revisión R1.** QA-P1-001-D01 incorpora una única función a V2 candidata. Los resultados y el inventario siguientes pertenecen al corte P1.1 anterior. Véase el [manifiesto de la candidata](CommerceCore_Flyway_Candidata_SHA256.md) para la evolución de V2 y [Audit R1](../security/audit-centralizado-p1.md#qa-p1-001-d01--resolución-y-verificación-r1) para la regresión del nuevo contenido.

## Preflight y alcance

Corte de Git en `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`. Árbol inicialmente con Markdown, Java, pruebas y configuración modificados. V11–V13 y otros cambios estaban sin rastrear. Se preservó el contenido preexistente. Alcance autorizado: copias históricas, candidata de seis scripts, prueba focalizada e informes Markdown. Perfil solicitado `senior_developer`, configurado `gpt-6.2-sol`/High. Trabajo directo en la sesión, sin delegación.

Maven 3.9.11, Java Temurin 25.0.5, compilación `--release 21`, Quarkus 3.40.1.1, Flyway 12.0.0, Docker Desktop motor 29.9.3, Testcontainers 2.0.5. Preflight acreditó PostgreSQL 18.7 mediante `RbacV4MigrationTest#validHistoricalDatabaseUpgradesFromVersionThree`. Acceso inicial al socket de Docker denegado por el sandbox. La ejecución autorizada con el socket local de Docker Desktop permitió iniciar instancias desechables. Las pruebas usan URL JDBC derivada del contenedor y puertos asignados. No usan configuración de datasource de Quarkus. Las instancias A y B tienen IDs de contenedor y URLs diferentes, sin volúmenes de datos persistentes. `commercecore_dev` y Neon quedan fuera.

Ubicación activa declarada `db/migration` intacta. Las dos secuencias de P1.1 están en `src/test/resources/db` bajo ubicaciones distintas. El comparador selecciona cada una explícitamente. Se conservan pruebas históricas de targets 3→4, 4–10, 10→11, 12→13 y aserciones de `flyway_schema_history`. Ninguna se adapta para que trate la candidata como equivalente a la secuencia numérica antigua.

## Manifiesto histórico SHA-256

Ruta de origen `src/main/resources/db/migration`. Las rutas siguientes incluyen nombre original y ubicación exacta de conservación. Se copiaron bytes del árbol de trabajo, incluidos V11–V13 sin rastrear. Los hashes de origen y copia coincidieron para las 13 migraciones. El atributo `-text` protege el contenido archivado de conversiones de finales de línea por Git.

| Versión | Archivo original | Copia de conservación | SHA-256 (original y copia) | Dependencia | Evidencia relacionada |
|---:|---|---|---|---|---|
| 1 | `V1__create_commercecore_mvp.sql` | [copia](../../src/test/resources/db/p1-history/V1__create_commercecore_mvp.sql) | `d897975da52cc0a300f9e91c68259eb7c1eef1d02154ecc7022d3e3b159676b9` | — | TenantPersistenceTest / SprintOnePackagedIT |
| 2 | `V2__seed_permissions.sql` | [copia](../../src/test/resources/db/p1-history/V2__seed_permissions.sql) | `7feaea2279f978e1fa817b6ce8c6b08088e36985883ee3a6b8876705abdbaa14` | V1 catálogo | SprintOnePackagedIT / RbacV4MigrationTest |
| 3 | `V3__refine_commercecore_mvp.sql` | [copia](../../src/test/resources/db/p1-history/V3__refine_commercecore_mvp.sql) | `002c8decd4275dc8bf30704e96603d178517917c17284e5123fe25b27bbfef2d` | V1–V2 | TenantPersistenceTest / RbacV4MigrationTest |
| 4 | `V4__enforce_rbac_integrity.sql` | [copia](../../src/test/resources/db/p1-history/V4__enforce_rbac_integrity.sql) | `df39b98ddf15b8729d51bcc645176a0ce33f3ea6dab531d5e37482c0cae5d546` | V1–V3, catálogo protegido | RbacV4MigrationTest / RbacV4IntegrityTest |
| 5 | `V5__product_pricing.sql` | [copia](../../src/test/resources/db/p1-history/V5__product_pricing.sql) | `ebf77b17595b04209cccfbf53137805a5c233d5ecad8df675e53f2f31b4022e0` | V1–V4 | ProductPricingV5MigrationTest, incremento A |
| 6 | `V6__commercial_quantities_configuration.sql` | [copia](../../src/test/resources/db/p1-history/V6__commercial_quantities_configuration.sql) | `e3b7824b48a2d7feef7a138414f5a0db7b4d75dbdd344bc32c517c234b092bfe` | V5 y entidades de Tenant/Catalog | ProductPricingV5MigrationTest, B |
| 7 | `V7__purchase_exchange_rates.sql` | [copia](../../src/test/resources/db/p1-history/V7__purchase_exchange_rates.sql) | `00f470b9e5590e736e16b046c438895fe5cfc9c19a76c93d99afe3024a0e8a3d` | V5–V6 y cuentas | ProductPricingV5MigrationTest, C |
| 8 | `V8__product_variants.sql` | [copia](../../src/test/resources/db/p1-history/V8__product_variants.sql) | `c2708e0cfe8816491655c3af3b1d710e2d1c992e8c6bf3c06e87b188211320a8` | V1/V5–V7 | ProductPricingV5MigrationTest, D |
| 9 | `V9__product_lifecycle.sql` | [copia](../../src/test/resources/db/p1-history/V9__product_lifecycle.sql) | `dfb8f9777eedff8fb2562ffb2b21a5c232780be12a420b72e8d286975bcf2263` | V8 y catálogo | ProductPricingV5MigrationTest, E |
| 10 | `V10__product_publication.sql` | [copia](../../src/test/resources/db/p1-history/V10__product_publication.sql) | `131e10a56a527e393a50d23a13f0ffdb3a0f86750e96fd7db30d7b74502f3f8a` | V9 | ProductPricingV5MigrationTest, E/F |
| 11 | `V11__tenant_catalog_settings.sql` | [copia](../../src/test/resources/db/p1-history/V11__tenant_catalog_settings.sql) | `afef8885317c809d29ebc44a3011bfd0cd394829d89ad25b508d07b347f92f6e` | V6/V10 y Tenant | ProductPricingV5MigrationTest, F.1.1 |
| 12 | `V12__catalog_settings_permissions.sql` | [copia](../../src/test/resources/db/p1-history/V12__catalog_settings_permissions.sql) | `3de4edfca458209e79b46ad0fe0433c158e7575bcee0f40d7e438fb71e4bfb88` | V11 y catálogo | ProductPricingV5MigrationTest, F.1.2 |
| 13 | `V13__product_publication_permissions.sql` | [copia](../../src/test/resources/db/p1-history/V13__product_publication_permissions.sql) | `12ed9ebb852f8f77a9f4ace7a415aee8d3c3cfcd04c3ef6598c5b2e1bb6af3ed` | V12 y catálogo | ProductPricingV5MigrationTest, F.1.4 |

## Candidata y diferencias previstas

| Versión candidata | Contenido | Clasificación |
|---|---|---|
| V1 · Foundation | Tenant, cuentas, capacidades, zona vigente. | Objetos equivalentes. Uso de schema y propiedad del rol dedicados, diferencia técnica. |
| V2 · Identity/RBAC | Membresías, enlaces, catálogo completo, ocho triggers y seis funciones V4. | Equivalente en objetos y seeds. Grants técnicos nuevos, sin nuevas asignaciones empresariales. |
| V3 · Catalog | Categorías, productos, variantes, escalones, configuración y V7 legado. | Equivalente. No se repite el backfill V11 en vacío. |
| V4 · Catalog Support | Atributos, BOM, imágenes, vehículos e importaciones. | Equivalente. |
| V5 · Audit | Tabla única y mismos índices. Contexto, IP, módulo, resultado, obligatoriedad y guardas. | Cambios P1 aprobados. Convenciones físicas para eventos nuevos descritas abajo. |
| V6 · Exchange Rates | Identidades, revisiones, FK diferible, procedencia estructural y avance monotónico. | Cambios P1 aprobados. |
| Flyway history | Dos historiales independientes, 13 y 6 versiones, respectivamente. | Diferencia técnica intencional. |

El catálogo candidato agrega 7 triggers y 4 funciones persistentes. Las funciones nuevas son `reject_history_mutation` (compartida por PG-T1/2/8/9), `guard_rate_day_transition` (PG-T4), `check_initial_rate_revision` (PG-T6) y `check_rate_revision_reached` (PG-T7). PG-T3 y PG-T5 se cubren con FK/check o se reservan para lógica P2. Los nombres y cuerpos originales V4 se conservaron en V2. Para inventario por objeto y alcance ver [catálogo PostgreSQL](../security/postgresql-roles-privilegios-triggers.md).

## Privilegios e integración posterior

| Rol | Aprovisionamiento de prueba | Permisos previstos y contrastados por la suite |
|---|---|---|
| `commercecore_owner` | NOLOGIN. El administrador temporal le asigna el esquema. | Titular de relaciones y funciones de la candidata. Los triggers se prueban con capacidad DML independiente de runtime. |
| `commercecore_migrator` | LOGIN y NOINHERIT. Membresía explícita con capacidad de SET ROLE al propietario. | Instala con SET ROLE en conexiones Flyway. Sin CREATEROLE ni superusuario. |
| `commercecore_runtime` | LOGIN separado, sin membresía privilegiada. | Uso de schema y DML acotado a los consumidores. Tasa SELECT/INSERT y UPDATE de día limitado a puntero y versión. Audit INSERT y SELECT de cuatro columnas para consulta comercial existente. Sin UPDATE/DELETE/TRUNCATE de históricos ni DDL, SET ROLE privilegiado o cambio del modo de replicación. |
| `PUBLIC` | La candidata revoca CREATE en el esquema y EXECUTE de las funciones P1. | Conserva semántica y revocación del SECURITY DEFINER de V4. Administradores privilegiados mantienen sus capacidades. |

V5 aplica un contrato estricto de **eventos nuevos exitosos**. Las claves del contexto son `actorKind` (HUMAN con cuenta real o SYSTEM sin cuenta) y `scope` (TENANT con tenant real o GLOBAL sin tenant). Se exige correlación, módulo con formato de código y resultado SUCCESS. El catálogo de módulos y los campos adicionales de contexto son responsabilidad del escritor de P1.2. IP admite ausencia y, si existe, una dirección individual IPv4/IPv6. El contrato de importación de eventos anteriores con metadatos ausentes sigue pendiente de decisión, sin defaults ni vías de excepción. Los recorders Java actuales requieren adaptación en P1.2 antes de promover la candidata. P1.3 acreditará la atomicidad Java/JDBC del negocio; las pruebas de esta tarea solo acreditan SQL. Precedencia y política de legado para TC quedan en P2/P3. No se retiró `onOrBefore`.

## Estado de épicas e historias

[Inventario de 10 épicas y 34 HU](CommerceCore_Estado_Epicas_HU.md). Las evidencias se clasifican por refinamiento, diseño, implementación, verificación y aceptación independiente.

## Evidencia ejecutada y Definition of Done

Fecha 24/11/2026. Se configuró `DOCKER_HOST` al pipe local de Docker Desktop para las pruebas de cada fila.

| Comando | Resultado |
|---|---|
| `mvn -o '-Dtest=RbacV4MigrationTest#validHistoricalDatabaseUpgradesFromVersionThree' test` | Preflight, 1 aprobada. Validó contenedor PostgreSQL 18.7 y recorrido V3→V4. |
| `mvn -o '-Dtest=P1BaselineMigrationTest,RbacV4MigrationTest,ProductPricingV5MigrationTest' test` | Las 6 pruebas históricas pasaron, 2 RBAC y 4 precios/catálogo. El primer comparador candidato falló por contabilizar NOT NULL de PostgreSQL 18 dos veces. La ejecución conjunta no fue verde. |
| `mvn -o '-Dtest=P1BaselineMigrationTest' test` | Un reintento señaló las dos entradas `pg_constraint` que corresponden a triggers diferibles. Se incorporaron al delta esperado y se ejecutó otra vez la suite completa. Resultado final 10 aprobadas, 0 fallos, 0 errores y 0 omitidas, código 0. Fin 13:30:34 PET. |
| `Get-FileHash -Algorithm SHA256` y `git diff --check` | 13/13 archivos históricos idénticos y originales iguales al preflight. Diff satisfactorio, con avisos LF/CRLF. |

La comparación verificó **448 descriptores de la referencia**, con paridad salvo dos cambios deliberados de nulabilidad en `audit_event` (tenant y correlación), y **60 adiciones** del candidato. El comparador cubre tablas, columnas y tipos, NOT NULL, defaults y expresiones generadas, constraints y FK con acciones, índices con expresiones/predicados, cuerpos de funciones, y definición/activación de triggers. En PostgreSQL 18 se compara NOT NULL por columna y se conserva la verificación de triggers diferibles en sus dos entradas de catálogo. El catálogo de permisos coincide (25 códigos con descripción) y la candidata recién instalada carece de asignaciones empresariales. Las ACL y ownership de la candidata son un cambio técnico intencional, comprobado por separado.

| Criterio | Evidencia SQL candidata |
|---|---|
| Reproducibilidad | Referencia limpia V1–V13 y candidata limpia V1–V6 en dos PostgreSQL independientes. `validate` verde y segunda ejecución sin trabajo en ambas. |
| Garantías V1–V13 | Semántica V4 de TENANT_ADMIN y rechazo de enlace cruzado. Tasas de siete/ocho decimales, snapshot de adquisición, precios, escalones y settings preservados con datos sintéticos. |
| Integridad física | Alta atómica, rollback por ausencia de revisión, claves referenciales cruzadas, revisión inicial incorrecta, tipos, valor positivo sin NaN y FK de procedencia. Se probaron validaciones inmediata y diferida donde aplican. |
| Monotonicidad y concurrencia | Correcciones consecutivas, replay de un valor mediante nueva revisión, rechazo de salto, retroceso y revisión no alcanzada. Carreras de alta y corrección observadas con `pg_blocking_pids` y esperas acotadas. |
| Seguridad | Roles separados, ownership efectivo, `SET ROLE` del migrador, privilegios por columna, ausencia de escalamiento de runtime y guardas de mutación/truncado probadas también desde una conexión con DML. |
| Audit | Inserciones bajo contrato nuevo y protección SQL. La adaptación de recorders y su rollback funcional siguen en P1.2. La atomicidad de operaciones internas de tasa con Audit corresponde a P1.3. |

**Estado P1.1: técnicamente verificado para la candidata aislada.** Cero regresiones identificadas en los escenarios finales ejecutados. Aceptación independiente pendiente. P1.2 requiere autorización para adaptar el escritor y los recorders. La política de metadatos históricos ausentes es una decisión separada para promover la candidata con datos legados o trasladar bases locales. El contrato de eventos nuevos se verificó con datos sintéticos. Candidata sin activar, P1.2 sin autorización y P1.3/P1.4 pendientes.
