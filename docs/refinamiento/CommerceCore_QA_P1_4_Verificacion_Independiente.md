# Verificación independiente P1.4

## CODEX-QA-P1-004-A · 24/11/2026

Revisión focalizada de los servicios internos P1.3 contra ADR-019 y [EP09-003](CommerceCore_Diseno_Tecnico_EP09_003.md#p13--contrato-interno-de-tasas-tipadas). Rama `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`, 138 entradas locales preexistentes.

### Pruebas y hallazgos

```powershell
$env:DOCKER_HOST='npipe:////./pipe/dockerDesktopLinuxEngine'
mvn -o '-Dtest=TypedExchangeRateTest,TypedExchangeRatePersistenceTest' test
```

| Suite | Aprobadas | Fallos | Errores | Omitidas |
|---|---:|---:|---:|---:|
| `TypedExchangeRateTest` | 3 | 0 | 0 | 0 |
| `TypedExchangeRatePersistenceTest` | 10 | 0 | 0 | 0 |
| **Total** | **13** | **0** | **0** | **0** |

Maven terminó con `BUILD SUCCESS` en 2 min 1 s. El fixture instaló V1–V6 en PostgreSQL 18.7 temporal con Testcontainers. El negocio usó `commercecore_runtime`. La revisión y la ejecución concluyeron sin defectos reproducidos.

- Autorización y bloqueo. `TypedExchangeRateAdministration.register` valida antes y después del advisory lock de Catalog. `correct` verifica pertenencia antes de esperar y revalida después del advisory lock y del `FOR UPDATE`. `JdbcTypedExchangeRateStore.lockCurrent` relee la revisión mediante otra sentencia en `READ COMMITTED`. El CAS incluye tenant, día y versión esperada.
- Precisión y atomicidad. `TypedExchangeRate.normalize` aplica `BigDecimal`, escala seis y `HALF_UP` antes del bind; valida cero y desbordamiento. El repositorio y el escritor central de Audit requieren la transacción JTA del servicio. Las excepciones se propagan.
- Fixtures. Las carreras ordinarias observaron bloqueos con `pg_locks` y `pg_blocking_pids`. El fixture de CAS forzó cero filas avanzando el puntero dentro de la misma transacción y conservó activas las guardas de V6. Los fallos de Audit, inmediato y diferido al COMMIT, reprodujeron `23514` y revirtieron las escrituras de alta y corrección. El bloqueo ordinario y sus restricciones permanecieron activos.

### Integridad y Java 21

Los 32 SHA-256 coincidieron con los manifiestos vigentes y entre entrada y salida. Son 13 SQL activos, 13 históricos y seis candidatos. V2 candidata coincide con el hash posterior a QA-P1-001-D01. `git diff --check` terminó con código 0. [Histórico](CommerceCore_P1_1_Linea_Base_Verificacion.md#manifiesto-histórico-sha-256) · [Candidata](CommerceCore_Flyway_Candidata_SHA256.md#comparación-de-salida-r1).

JDK 21 sin instalación local identificada en PATH, JAVA_HOME, ubicaciones habituales, registro Windows y Maven toolchains. JDK efectivo Temurin 25.0.5. El POM fija `release=21` y `javap` confirmó versión mayor 65 en el servicio compilado. Queda pendiente la ejecución bajo un runtime Java 21.

### Punto de continuación P1.4-B

**P1.4-A condicionado a la comprobación en runtime Java 21. P1.4-B pendiente.** Tras su autorización, comprobar rama, HEAD, estado Git y los 32 hashes. Si el corte coincide, conservar la evidencia de tasas de P1.4-A y continuar con las suites focalizadas de equivalencia Flyway y Audit/onboarding. Usar PostgreSQL y Keycloak temporales, runtime separado y candidata aislada.

```powershell
$env:DOCKER_HOST='npipe:////./pipe/dockerDesktopLinuxEngine'
mvn -v
mvn -o '-Dtest=P1BaselineMigrationTest,P1CentralAuditHttpTest' test
git diff --check
```

Cuando haya un JDK 21 disponible, seleccionarlo solo para el proceso de pruebas, confirmar su versión con `mvn -v` y ejecutar `mvn -o '-Dtest=TypedExchangeRateTest,TypedExchangeRatePersistenceTest' test` para resolver el pendiente de runtime Java 21. P1.4 integral queda pendiente.

## CODEX-QA-P1-004-B · 24/11/2026

Se reanudó en `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`, con 139 entradas locales preexistentes. Coinciden los 32 SHA-256 con los manifiestos y el corte A. Código, configuración y fixtures relevantes conservan su estado y datan de antes de las pruebas A. Se reutilizan las 13 pruebas de tasas de A (3 unitarias, 10 candidatas), incluidos CAS, autorización, concurrencia y rollback. El entorno sigue en Temurin 25.0.5; las instalaciones consultadas, registro y runtimes de IDE no aportaron JDK 21. Sigue pendiente el gate de ejecución en Java 21.

### Inventario de pruebas

| Ejecutor y entorno | Clases | Casos descubiertos | Selección |
|---|---:|---:|---|
| Surefire, unitarias | 14 | 32 | Dominio, autorización y bloqueos. Tres casos reutilizados de A. |
| Surefire, Flyway comparativo | 1 | 13 | `P1BaselineMigrationTest`; dos PostgreSQL temporales independientes. |
| Surefire, candidata V1–V6 | 3 | 50 | `TypedExchangeRatePersistenceTest` (10 reutilizadas), `P1CentralAuditHttpTest` y `ProductStatusAdministrationPersistenceTest`. El recurso de prueba instala candidata y entrega credenciales runtime a la aplicación. |
| Surefire, SQL histórico V1–V13 | 2 | 6 | `RbacV4MigrationTest` y `ProductPricingV5MigrationTest`, en PostgreSQL de Testcontainers. |
| Surefire, Java con esquema histórico | 9 | 106 | `GreetingResourceTest`, `TenantPersistenceTest`, `SignedJwtNegativeTest`, `OidcPlatformAuthorizationTest`, `AccountAuditPersistenceTest`, `MembershipAdministrationPersistenceTest`, `RbacV4IntegrityTest`, `TenantAdministrationLockTest` y `TenantAuthorizationPersistenceTest`. Quarkus usa perfil test y PostgreSQL de Dev Services. |
| Failsafe, JAR empaquetado sobre esquema histórico | 3 | 3 | `AdministrativeApiIT`, `GreetingResourceIT` y `SprintOnePackagedIT`. Perfil test. El flujo Sprint One configura PostgreSQL y Keycloak propios. |
| **Total** | **32** | **210** | **207 Surefire y 3 Failsafe, incluido el caso heredado de Greeting.** |

En Quarkus, el perfil `test` aplica Flyway V1–V13 por defecto. `prod` y `dev` tienen configuración separada. Se revisaron POM, recursos de cada suite y los perfiles antes de iniciar pruebas. El Java actual escribe el contrato Audit de la candidata y usa PG-F10 para bloquear cuentas en onboarding; la combinación con SQL histórico se mide como compatibilidad de transición.

### Ejecución

```powershell
$env:DOCKER_HOST='npipe:////./pipe/dockerDesktopLinuxEngine'
mvn -o '-Dtest=P1BaselineMigrationTest,P1CentralAuditHttpTest,ProductStatusAdministrationPersistenceTest' test
mvn -o '-Dtest=TenantPersistenceTest,GreetingResourceTest,SignedJwtNegativeTest,OidcPlatformAuthorizationTest,MembershipAdministrationPersistenceTest,AccountAuditPersistenceTest,RbacV4IntegrityTest,TenantAdministrationLockTest,TenantAuthorizationPersistenceTest,ProductPricingV5MigrationTest,RbacV4MigrationTest,TenantTest,PlatformAuthorizationPolicyTest,OidcCurrentActorTest,ProductStatusTest,PriceScheduleTest,TenantRoleTest,OrdinaryRolePolicyTest,ProductStatusChangeTest,ProductPublicationChangeTest,CatalogLockAuthorizationTest,AccountProvisioningServiceTest,TenantAuthorizationServiceTest,CommercialProfileTest' test
mvn -o '-DskipTests=true' package
mvn -o '-DskipITs=false' '-Dit.test=GreetingResourceIT,SprintOnePackagedIT,AdministrativeApiIT' failsafe:integration-test failsafe:verify
```

El corte candidato terminó con `BUILD SUCCESS` (53 aprobadas, 0 fallos, 0 errores, 0 omitidas). `P1BaselineMigrationTest` aprobó 13 casos en PostgreSQL 18.7. Verificó `validate` y equivalencia de ambos historiales, catálogo de 25 permisos, protección de TENANT_ADMIN, privilegios efectivos y seguridad de PG-F10, bloqueos de cuenta, integridad multiempresa, restricciones diferibles, inmutabilidad de `rate_revision` y `audit_event`, y conservación exacta de datos y estructuras legadas sintéticas. `P1CentralAuditHttpTest` aprobó seis casos con PostgreSQL y Keycloak 26.7.4 temporales, incluidos los cinco recorders, OIDC, revalidación después de esperar y rollback de onboarding. Catalog aprobó sus 34 casos de estado y publicación, incluidos límites, aislamiento y carreras.

| Grupo | Ejecutadas en B | Reutilizadas de A | Aprobadas acumuladas | Fallos | Errores | Omitidas |
|---|---:|---:|---:|---:|---:|---:|
| Unitarias | 29 | 3 | 32 | 0 | 0 | 0 |
| Flyway comparativo | 13 | 0 | 13 | 0 | 0 | 0 |
| Candidata V1–V6 | 40 | 10 | 50 | 0 | 0 | 0 |
| SQL histórico V1–V13 | 6 | 0 | 6 | 0 | 0 | 0 |
| Java con esquema histórico | 106 | 0 | 58 | 36 | 12 | 0 |
| Failsafe empaquetado | 3 | 0 | 2 | 1 | 0 | 0 |
| **Total** | **197** | **13** | **161** | **37** | **12** | **0** |

Los 197 casos de B quedaron registrados en `target/surefire-reports` y `target/failsafe-reports`. El empaquetado terminó con código 0. Failsafe usó el JAR en perfil test y V1–V13 en PostgreSQL temporal. Pasaron `GreetingResourceIT` y `AdministrativeApiIT`. `SprintOnePackagedIT#twoTenantsEndToEndAndDatabaseOutage` esperaba 201 y recibió 500 en el primer alta, en `create` (línea 147). Los pasos posteriores de ese escenario, incluidos ambos tenants y la caída de BD, quedaron sin acreditar por esa prueba.

### Hallazgo de compatibilidad

**P1 · QA-P1-002 reproducido.** Con Java actual y V1–V13, `AccountAuditPersistenceTest#auditStoresActorTenantAndRelatedEntityInCallerTransaction` y mutaciones de `MembershipAdministrationPersistenceTest` fallan al persistir Audit. PostgreSQL informa que `audit_event.actor_context` no existe. `JdbcAuditEventWriter` utiliza esa columna de V5 candidata, y el onboarding actual llama además a PG-F10, disponible en V2 candidata. El caso histórico `successfulAuditAndAccountRollBackTogetherWhenCallerFails` acepta cualquier `IllegalStateException`, por lo que su pase con el esquema histórico no acredita que se insertara Audit antes del fallo intencional. La evidencia de rollback de P1 se toma de los fixtures de fallo explícito sobre la candidata.

Detalle Surefire histórico. `AccountAuditPersistenceTest` registró dos errores y `MembershipAdministrationPersistenceTest` ocho, todos con la columna ausente. `OidcPlatformAuthorizationTest` registró 36 aserciones fallidas y dos errores. Los 36 casos recibieron HTTP 500 en una operación que esperaba 2xx o 403; muchos fallaron en el alta preparatoria, antes del escenario que pretendían cubrir (`statusFixture`, línea 1891, y `settingsFixture`, línea 620). Los dos casos de alta concurrente recibieron 500 en ambos intentos y la construcción de `Set.of` produjo «duplicate element: 500». El primer alta del JAR empaquetado también falla con V1–V13. La respuesta HTTP sanitizada solo acredita el punto de fallo; la dependencia de PG-F10 se verifica en `JdbcIdentityOnboardingStore.lockAndVerifyAccounts` y en el delta de ambos esquemas de `P1BaselineMigrationTest`.

**P3 · Diagnóstico de cierre Windows.** El lanzador informó `Process exited with non-zero status: 1` al terminar el primer proceso de Failsafe, después de aprobar los dos casos de humo. El runner continuó con el siguiente proceso. El aviso mantiene el alcance del [diagnóstico existente](../security/failsafe-windows.md) y es independiente del resultado funcional de onboarding.

### Definition of Done y promoción

**Dictamen independiente P1.4 · CONDICIONADO.** Equivalencia y controles SQL, auditoría transaccional, onboarding OIDC en candidata, aislamiento, concurrencia y tasas tienen evidencia favorable. La verificación acumulada queda registrada con los fallos históricos y empaquetados. Los 32 SHA-256 coincidieron de entrada a salida. `git diff --check` devolvió 0. El JDK efectivo sigue en 25 y el bytecode del servicio confirmó versión mayor 65. La candidata permanece aislada.

Para levantar las condiciones, confirmar ejecución con Java 21 y ensayar en infraestructura temporal el JAR con V1–V6 y `commercecore_runtime`, incluido el onboarding empaquetado y los escenarios funcionales que el esquema histórico impidió alcanzar. Promover solo tras la decisión del Líder Técnico sobre un corte coordinado de esquema, runtime y aplicación para QA-P1-002. Las versiones V1–V6 se reutilizan con distinto contenido, por lo que redirigir Flyway sobre un historial V1–V13 existente produciría diferencias de checksum. El ensayo debe acreditar la estrategia de preservación del historial antes de autorizar cualquier traslado de datos.

La aceptación arquitectónica y la promoción quedan pendientes. P2–P5 se posponen. El desarrollo de EP-03 y EP-04 conserva su propia autorización.

### Preparación acotada para EP-03 y EP-04

- **EP-03.** HU-007–010 refinadas. Primera candidata **HU-007 Gestión de categorías**, para cerrar campos, jerarquía, dependencias y el contraste entre `CATEGORY_MANAGE` actual y los permisos aprobados, aprovechando `CategoryResource`, `CategoryAdministrationService` y `JdbcCategoryStore`. Después HU-008 sobre `ProductResource` y `JdbcProductStore` para SKU y categoría; HU-010 para atributos tipados, permisos y herencia; HU-009 para consultas y gates de activación aprovechando los servicios de estado y publicación. La proyección pública mantiene su dependencia con G. [EP03-001/002](CommerceCore_Acta_Refinamiento_EP03_001.md).
- **EP-04.** HU-011–013 y HU-021 refinadas. Reutilizar estructuras de producto, atributos/variantes y tablas de BOM. Tras HU-010, adecuar combinaciones de HU-021 a OBS-006. Para compuestos, HU-011 en DRAFT precede al ciclo BOM de HU-012 y las modalidades HU-013; ambos deben estar integrados antes de habilitar la activación de HU-011. Mantener la protección de referencias publicadas y los permisos separados de OBS-007–010. [EP04-001/002](CommerceCore_Acta_Refinamiento_EP04_001.md).

## CODEX-QA-P1-004-R1 · Integración en Java 21

Preflight sobre `main` y HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`, con 139 entradas locales preexistentes. Los 32 SHA-256 coinciden con los manifiestos P1.1 y R1. Se encontró JetBrains OpenJDK 21.0.6 con `javac` en el JDK de Android Studio. `java -version` y `mvn -v` acreditaron la selección temporal del proceso. Maven 3.9.11.

Los tests funcionales usan V1–V6 en PostgreSQL desechable, con migración por `commercecore_migrator` y aplicación por `commercecore_runtime`. Las conexiones privilegiadas se reservan a la preparación, inyección de fallos y observación. Las pruebas de reproducción SQL conservan sus historiales. En el JAR se usan las mismas credenciales de runtime y se omiten de su configuración los datos de conexión del inspector. Los fixtures conservan Audit append-only hasta destruir su contenedor.

En `successfulAuditAndAccountRollBackTogetherWhenCallerFails`, la misma transacción de runtime constata exactamente una fila de Audit mediante columnas autorizadas y lanza el fallo intencional. La prueba verifica la identidad de la excepción y la ausencia final de la cuenta y del evento. La primera ejecución focalizada de Java 21 aprobó los seis casos de Audit. El caso de aprovisionamiento aislado de OIDC detectó una cuenta de fixture compartida con otras pruebas, con cinco membresías. Se asignó un principal OIDC exclusivo y se conservó la aserción de cero membresías.

La regresión se ejecutó en una copia temporal de `pom.xml` y `src`, con `JAVA_HOME` de Java 21 solo para ese proceso y Docker Desktop local. `mvn -o '-DskipITs=false' verify` ejecutó 207 casos Surefire, 206 aprobados, un fallo, cero errores y cero omisiones. El caso RBAC de borrado en cascada tenía `autoCommit=false` y cerraba la conexión de fixture sin confirmar el borrado. Se añadió el COMMIT explícito manteniendo la aserción de cero permisos. La repetición focalizada y el empaquetado usan `mvn -o '-Dtest=RbacV4IntegrityTest' '-DskipITs=false' verify` sobre la misma copia temporal con ese ajuste.

La repetición RBAC aprobó sus ocho casos. El primer arranque empaquetado rechazó `quarkus.datasource.devservices.enabled=false` porque el JAR se había construido sin fijar esa propiedad. Se detuvo ese intento y se reconstruyó la copia temporal con el mismo valor en build y ejecución. Dev Services de PostgreSQL se sustituye por el fixture explícito, con instalación y validación previas del migrador.

```powershell
mvn -o '-DskipTests=true' '-Dquarkus.datasource.devservices.enabled=false' package
mvn -o '-DskipITs=false' '-Dquarkus.datasource.devservices.enabled=false' failsafe:integration-test failsafe:verify
```

### Evidencia acumulada de R1

| Ejecutor | Casos únicos | Aprobados | Fallos | Errores | Omitidos |
|---|---:|---:|---:|---:|---:|
| Surefire, incluidos SQL histórico y equivalencia | 207 | 207 | 0 | 0 | 0 |
| Failsafe, JAR en Java 21 con V1–V6 | 3 | 3 | 0 | 0 | 0 |
| **Total consolidado** | **210** | **210** | **0** | **0** | **0** |

Los 207 casos incluyen la repetición RBAC que sustituyó el único fallo de fixture. Failsafe aprobó `GreetingResourceIT`, `AdministrativeApiIT` y `SprintOnePackagedIT`. El último acreditó dos altas HTTP 201, OIDC, aislamiento entre empresas, dos eventos `TENANT_CREATED/SUCCESS`, conexiones efectivas de `commercecore_runtime` en `pg_stat_activity`, HTTP 503 sin escrituras durante la caída y una escritura autorizada tras recuperar PostgreSQL. Se mantuvo el aviso de cierre de proceso en Windows ya documentado como P3; Failsafe terminó con código 0.

Una repetición focalizada del mismo JAR con `-Dit.test=SprintOnePackagedIT` aprobó también la comprobación de que el Problem Details de indisponibilidad omita ambas credenciales de prueba, runtime e inspector. Los totales contabilizan casos únicos.

Las 13 pruebas de equivalencia confirmaron preservación de ambas secuencias, privilegios efectivos y ejecución mínima de PG-F10. El owner se mantiene NOLOGIN, la instalación y validación usan `commercecore_migrator` con el rol de owner, y runtime recibe las capacidades aprobadas. Para Audit se acreditó INSERT con lectura acotada y denegación de mutaciones históricas. Los 32 SHA-256 coincidieron entre preflight, árbol de trabajo y copia temporal.

**Dictamen independiente favorable. Cierre técnico de P1.4 propuesto.** QA-P1-002 queda resuelta para el par Java actual y candidata, acreditado también en el JAR. La dependencia operativa persiste hasta el corte coordinado. `git diff --check` devolvió 0. Promoción y aceptación del Líder Técnico pendientes. HU-007 es la siguiente prioridad autorizable; P2–P5 siguen pospuestos.

Archivos de prueba modificados, además del informe, plan y trazabilidad:

- Recursos y fixtures: `P1AuditDatabaseResource.java`, `KeycloakRealmResource.java`, `SprintOneIntegrationResource.java`.
- Surefire: `GreetingResourceTest.java`, `OidcPlatformAuthorizationTest.java`, `SignedJwtNegativeTest.java`, `AccountAuditPersistenceTest.java`, `MembershipAdministrationPersistenceTest.java`, `RbacV4IntegrityTest.java`, `TenantAdministrationLockTest.java`, `TenantAuthorizationPersistenceTest.java`, `TenantPersistenceTest.java`.
- Failsafe: `GreetingResourceIT.java`, `AdministrativeApiIT.java`, `SprintOnePackagedIT.java`.

### Preparación de la promoción

1. El corte autorizado trasladará `V1__foundation.sql`, `V2__identity_rbac.sql`, `V3__catalog.sql`, `V4__catalog_support.sql`, `V5__audit.sql` y `V6__exchange_rates.sql` desde `src/test/resources/db/p1-candidate/` a la ubicación activa `src/main/resources/db/migration/` en el mismo corte que el JAR compatible. Preservar las copias V1–V13 con sus hashes en `src/test/resources/db/p1-history/`.
2. Aprovisionar por separado owner, migrador y runtime según el catálogo aprobado. El migrador aplica y valida la nueva línea base. El JAR del ensayo usa solo las credenciales JDBC de runtime con `migrate-at-start=false` y `validate-at-start=false`. Acordar antes del corte cómo ejecutar la validación de Flyway fuera de runtime, dado que el perfil productivo declara `validate-at-start=true` y las migraciones candidatas no conceden lectura del historial a runtime. Mantener la configuración OIDC del entorno.
3. Ensayar primero en una base vacía. V1–V6 reutiliza numeración con distinto contenido respecto de la serie histórica. Verificar el historial, ACL efectivas, Audit y arranque del JAR en la nueva base antes del corte.
4. Antes de cualquier operación persistente, inventariar historial y datos, obtener respaldo y probar su restauración en entorno separado. Mantener disponible el par aplicación/esquema anterior para recuperación. La transición de datos y la activación requieren autorización expresa.
