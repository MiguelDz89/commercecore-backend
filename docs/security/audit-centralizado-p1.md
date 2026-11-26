# Audit centralizado — Diseño P1 de CODEX-DESIGN-DB-002

> **Corte P1.3.** El Líder Técnico confirmó el cierre técnico favorable de P1.2 y la resolución de QA-P1-001. Los estados anteriores de bloqueo y cierre propuesto se conservan como evidencia histórica. P1.3 reutiliza `AuditEventWriter` para `EXCHANGE_RATE_CREATED` y `EXCHANGE_RATE_CORRECTED` de `TYPED_EXCHANGE_RATE`. El contexto HUMAN/TENANT declara el permiso efectivo `PURCHASE_EXCHANGE_RATE_UPDATE` con módulo `catalog`. La entidad es el día; los snapshots registran llave comercial, revisión, número, versión, valor normalizado, actor e instante de revisión. El escritor mantiene el instante de evento, IP confiable o NULL y correlación de la operación. La creación admite `before_data` NULL. La corrección registra ambos snapshots. Cualquier fallo de escritura o confirmación revierte el evento y el cambio de negocio. [Contrato y evidencia](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md#p13--contrato-interno-de-tasas-tipadas).

## QA-P1-001-D01 — Resolución y verificación R1

QA-P1-001-D01 aprobada por el Líder Técnico. V2 candidata agrega `public.identity_lock_accounts(UUID, UUID)` y JDBC consume esa función en la conexión JTA existente. La ACL mantiene fuera de alcance el bloqueo directo y el UPDATE de cuentas para `commercecore_runtime`. No se altera el contrato ni los permisos de Audit. El actor sigue resuelto por OIDC, el destino validado por Identity y el orden transversal de bloqueos se conserva. [Catálogo de privilegios y función](postgresql-roles-privilegios-triggers.md#qa-p1-001-d01--función-identity-de-candidata-v2).

El método despliega dependencia coordinada con V2 candidata. El SQL activo anterior carece de esa función. Activar solo el Java no es compatible. La observación QA-P1-002 conserva su significado y abarca esa dependencia. QA-P1-003 mantiene el pendiente de proxies confiables. QA-P1-004 mantiene consulta, retención, archivado, recuperación, importación histórica y resultados no exitosos. HU-002 y HU-019 conservan alcance parcial y aceptación independiente pendiente. [Preflight y hashes](../refinamiento/CommerceCore_Flyway_Candidata_SHA256.md).

### Evidencia ejecutada R1

PostgreSQL 18.7, Flyway 12.0.0, Testcontainers 2.0.5 y Keycloak 26.7.4 en instancias locales temporales. Quarkus usó `commercecore_runtime`. Los fixtures administrativos se limitaron a aprovisionamiento, inspección, actualización simultánea de estado y fallo SQL controlado. Comando de cierre del 24/11/2026, 14:24:14 PET:

```powershell
$env:DOCKER_HOST='npipe:////./pipe/dockerDesktopLinuxEngine'
mvn -o '-Dtest=P1BaselineMigrationTest,P1CentralAuditHttpTest,ProductStatusAdministrationPersistenceTest#publishesUnpublishesAndRepublishesAnIndividualProductWithAudit+rollsBackIndividualPublicationWhenAuditInsertFails+publishesUnpublishesAndRepublishesBatchesWithCommonAuditCorrelation+rollsBackPublicationBatchWhenTheSecondAuditFails+rollsBackTheWholeBatchIfTheSecondAuditInsertFails+serializesPriceAndCostWritesWithStatusChangesWithoutOverwritingCommercialData+publicationBatchUsesCurrentSettingsInBothLockOrders,TenantTest,TenantRoleTest,TenantAuthorizationServiceTest,PlatformAuthorizationPolicyTest' test
```

| Prueba | Aprobadas | Fallos / errores / omitidas | Evidencia |
|---|---:|---|---|
| `P1BaselineMigrationTest` | 13 | 0 / 0 / 0 | Instalación, validate y segunda ejecución sin pendientes en ambas secuencias. 448 descriptores históricos comparados y 61 adiciones esperadas. Solo PG-F10 se agrega al delta R1. Catálogo de 25 permisos, RBAC, protecciones de `rate_revision` y `audit_event` intactos. |
| `P1CentralAuditHttpTest` | 6 | 0 / 0 / 0 | Alta 201 con OIDC, 403 ante actor sin permiso o destino ausente y 409 por slug duplicado. Verificación de cuentas tras espera, fallo real del último evento de Audit y alta exitosa al retirar el fallo. Flujos de roles y membresías, cinco recorders y contrato de Audit. |
| `ProductStatusAdministrationPersistenceTest` focalizada | 7 | 0 / 0 / 0 | Publicación individual y masiva, correlación, rollback de publicación y estado, concurrencia de precios/costos y settings. |
| Unitarias Tenant/Identity | 6 | 0 / 0 / 0 | Dominio, rol protegido, autorización empresarial y autoridad de plataforma. |
| **Total** | **32** | **0 / 0 / 0** | **BUILD SUCCESS**. |

**Privilegios y contrato.** Runtime ejecutó la función con UUID invertidos, duplicados, ausentes y NULL según el comportamiento original de SQL IN. El tipo rechazó UUID mal formado. La función devolvió únicamente UUID. Las filas conservaron todos sus datos. El bloqueo directo, UPDATE, DELETE, TRUNCATE, ALTER/DROP y SET ROLE fueron denegados (42501). Catálogos confirmaron la ausencia de UPDATE por columnas, CREATE en esquemas de resolución, EXECUTE para PUBLIC y opción de conceder EXECUTE para runtime. Un rol sin concesión explícita recibió 42501. Se comprobó el propietario NOLOGIN, SECURITY DEFINER y search_path efectivos.

**Concurrencia.** Con transacciones independientes, `pg_blocking_pids` mostró la segunda llamada esperando tras retornar la primera. Se comprobó liberación al COMMIT y al ROLLBACK. Al retener el UUID mayor, la llamada con los parámetros invertidos ya tenía bloqueado el UUID menor y una tercera cuenta seguía disponible. En HTTP, `pg_locks` y `pg_blocking_pids` mostraron al alta esperando una desactivación de la cuenta destino. Tras el COMMIT del fixture, Identity devolvió 403 y no creó empresa. Las esperas tuvieron plazos finitos. H/I conservan sus pendientes.

**Onboarding y rollback.** El alta creó empresa, settings y una membresía activa con TENANT_ADMIN, cuyos tres permisos se conservaron sin asignación comercial implícita. Se persistieron cuatro auditorías sin duplicados, incluido `TENANT_CREATED`, con actor global real, tenant, módulo `onboarding`, autoridad PLATFORM, fechaHora y correlación común. Un CHECK temporal rechazó justo `TENANT_CREATED`, después de los otros eventos y escrituras. Se comprobaron sin cambios los conteos de empresa, settings, roles, permisos, membresías, asignaciones y Audit, y las cuentas preexistentes. La misma solicitud devolvió 201 tras retirar el CHECK.

**Definition of Done satisfecho para QA-P1-001.** Cierre técnico P1.2 propuesto. Se confirma candidata aislada, solo V2 modificada entre 32 SQL y `git diff --check` satisfactorio. P1.3 requiere autorización, P1.4 y aceptación independiente quedan pendientes. [Comparación SHA-256](../refinamiento/CommerceCore_Flyway_Candidata_SHA256.md).

## P1.2 — Contrato Java y seguimiento

`AuditEventWriter` y `JdbcAuditEventWriter` son el contrato y la implementación común. El escritor exige transacción JTA activa, se incorpora a la transacción del llamador y emite el único INSERT de aplicación para `audit_event`. Preasigna `audit_id`, usa el reloj UTC del servidor para `occurred_at`, persiste exclusivamente `SUCCESS` y comprueba una fila por evento. Una lista de eventos usa la misma sentencia preparada y conexión JTA. Un error se propaga para revertir la operación completa.

| Entrada al escritor | Módulo | Autoridad efectiva y ámbito | Semántica conservada |
|---|---|---|---|
| `JdbcTenantAuditRecorder` desde membresías y roles | `identity` | `TENANT_PERMISSION` con `USER_MANAGE`, `OWN_MEMBERSHIP` al aceptar invitación, o `PLATFORM` para designación/retiro. Recurso TENANT en los tres casos. | Actor real, IDs relacionados, acciones y listas ordenadas de permisos antes/después. |
| Mismo recorder desde `OnboardingAuditService` e `IdentityOnboardingService` | `onboarding` | `PLATFORM`, actor global real y recurso TENANT. | Alta, roles, membresía inicial y asignaciones del mismo negocio con una correlación. |
| `JdbcCategoryAuditRecorder` | `catalog` | `TENANT_PERMISSION`, `CATEGORY_MANAGE`, TENANT. | Acciones y snapshots de categorías, con correlación generada. |
| `JdbcProductAuditRecorder` | `catalog` | Permiso efectivo de creación, edición, cambio de estado o acción de publicación, TENANT. | Motivos, versiones, historia y correlación de lote. |
| `JdbcPriceAuditRecorder` | `catalog` | Permiso efectivo de venta, costo o tasa legada, TENANT. | Snapshots comerciales y correlación. Mantiene `ProductCommercialHistoryQuery` mediante SELECT EXISTS acotado a cuatro columnas aprobadas. |
| `JdbcCatalogSettingsAuditRecorder` | `catalog` | Permiso efectivo de actualización de settings, TENANT. El negocio conserva la condición de administrador activo. | Límites, versión, motivo y correlación del recibo. |
| Fixture explícito del contrato | `platform` | `SYSTEM` sin cuenta y GLOBAL sin tenant. | Comprueba el contrato SQL sin introducir un productor nuevo en producción. |

`actor_context` tiene `schemaVersion=1`, `actorKind`, `scope`, `authority` y `permission` cuando aplica. Los módulos son valores controlados por el backend. El ámbito depende del recurso, no del tipo de operador. Los llamadores conservan actores resueltos por OIDC/Identity y permisos de sus operaciones. La correlación usa el UUID de un recibo generado en backend o uno generado y compartido en la transacción para los eventos sin recibo. No toma cabeceras del cliente. Las proyecciones de dominio evitan claims y tokens. El escritor redacta campos sensibles reconocibles y patrones de autorización en texto persistido. Las descripciones de texto libre siguen requiriendo no introducir material sensible arbitrario.

`commercecore.audit.direct-peer` es opt-in y su default es `false`. Cuando la topología confirma que el peer es el cliente, se toma la dirección de la conexión Vert.x y se valida como literal IPv4/IPv6 sin resolver DNS. Los headers de forwarding quedan fuera de la resolución. Contexto interno, entrada inválida y topología sin confirmar dan NULL. El perfil de prueba activa el peer directo de loopback. La configuración productiva sigue intacta.

### Observaciones de seguimiento

| ID | Observación y límite |
|---|---|
| QA-P1-001 | El SQL de `JdbcIdentityOnboardingStore.lockAndVerifyAccounts` bloquea filas de `user_account` con `SELECT user_id FROM user_account WHERE user_id IN (?,?) ORDER BY user_id FOR UPDATE`. V1 candidato concede SELECT e INSERT, sin UPDATE. Se requiere decisión específica sobre la capacidad mínima de bloqueo antes de acreditar onboarding completo con runtime. |
| QA-P1-002 | Nuevo escritor y esquema activo V1–V13 son incompatibles por campos y constraints. La promoción de esquema y Java se coordina en gate posterior. |
| QA-P1-003 | Topología Cloudflare/proxies confiables y política de IP desplegada pendientes de decisión operativa. |
| QA-P1-004 | Importación legada con metadatos ausentes, consulta general, retención operativa, archivado, recuperación y eventos REJECTED/FAILED siguen pendientes. HU-019 permanece abierta. |

### Grants efectivos esperados de P1.2

V5 candidato permite INSERT de Audit y SELECT únicamente sobre `tenant_id`, `entity_type`, `entity_id` y `action`. El escritor no usa RETURNING, claves generadas JDBC ni otras lecturas. Las pruebas provisionan propietario NOLOGIN, migrador separado y `commercecore_runtime` sin elevación. La conexión de fixture se limita a sembrar y examinar la base temporal y provocar fallos SQL controlados. No interviene en las operaciones de negocio.

### Evidencia y Definition of Done

Corte 24/11/2026. PostgreSQL 18.7, Flyway 12.0.0, Testcontainers 2.0.5 y Keycloak 26.7.4 temporales. El recurso de prueba aplica V1–V6 con `commercecore_migrator` y `SET ROLE commercecore_owner`. Después Quarkus arranca con `commercecore_runtime` y Flyway automático desactivado mediante perfil de prueba. Se confirmó `current_user`, la denegación SELECT de snapshots (42501) y la consulta comercial tenant-scoped sin grants adicionales. Las credenciales efímeras se generan en la prueba.

```powershell
$env:DOCKER_HOST='npipe:////./pipe/dockerDesktopLinuxEngine'
mvn -o '-Dtest=P1CentralAuditHttpTest,ProductStatusAdministrationPersistenceTest#publishesUnpublishesAndRepublishesAnIndividualProductWithAudit+rollsBackIndividualPublicationWhenAuditInsertFails+publishesUnpublishesAndRepublishesBatchesWithCommonAuditCorrelation+rollsBackPublicationBatchWhenTheSecondAuditFails+rollsBackTheWholeBatchIfTheSecondAuditInsertFails+serializesPriceAndCostWritesWithStatusChangesWithoutOverwritingCommercialData+publicationBatchUsesCurrentSettingsInBothLockOrders' test
```

Resultado de cierre a las 14:03:53 PET: **11 aprobadas, 0 fallos, 0 errores y 0 omitidas** (4 HTTP/contrato y 7 de regresión Catalog). La reproducción `P1BaselineMigrationTest` se reejecutó en el primer corte con **10 aprobadas**, comparando histórico V1–V13 y candidata V1–V6 en PostgreSQL independientes. Se conservaron sus aserciones. El primer corte combinado tuvo un error de arranque Quarkus por intentar sobrescribir propiedades de build desde el lifecycle de prueba. Se movió el control a un perfil y la selección de scripts quedó en Flyway explícito. Dos pruebas de concurrencia del reintento observaron el backend de fixture. La repetición final usó el backend real de la transacción y ambas pasaron.

`mvn -o '-Dtest=TenantTest,TenantRoleTest,TenantAuthorizationServiceTest,PlatformAuthorizationPolicyTest' test` reejecutó **6 pruebas unitarias** de Tenant e Identity, todas aprobadas. Los cambios comprenden seis clases centrales de Audit, los cinco recorders, el evento compartido de Tenant y dos servicios de Identity para atribución explícita. La infraestructura de prueba incluye una suite HTTP con su fixture de IP, el perfil de Quarkus, el recurso PostgreSQL y el acceso separado de inspección. La suite de estado/publicación existente conserva sus aserciones y utiliza el perfil candidato. Se actualizaron ADR-019, este diseño, catálogo PostgreSQL, plan, trazabilidad, maestro y matriz de HU.

| Criterio | Resultado |
|---|---|
| Contrato y cinco recorders | Escrituras verificadas con operador empresarial real, operador de plataforma autorizado sobre empresa y evento GLOBAL/SYSTEM de fixture. Categorías, productos, venta, costos, settings y acciones Identity acreditados. Auditoría de onboarding implementada, con su flujo integral pendiente por QA-P1-001. |
| Contexto, IP y secretos | Correlaciones de recibos/lotes preservadas. IPv4 del peer HTTP, IPv6 de fixture, ausencia, cabeceras manipuladas y literales inválidos comprobados. FechaHora acotada al evento y sanitización de JWT y credenciales de prueba verificadas. |
| Transacción obligatoria y rollback | Denegación sin transacción e inconsistencia de actor/ámbito. Constraints de fallo real en `audit_event` verificaron rollback de publicación individual, del segundo evento de un lote de publicación y del segundo evento de un lote de estado, incluidas versiones, estados, publicación e historia. Se verificaron las publicaciones exitosas y la correlación común. |
| Privilegios de Identity | El diagnóstico de onboarding comprobó 42501 sobre el bloqueo de cuenta con runtime real y HTTP 500 para alta autorizada. No quedaron empresa ni evento TENANT_CREATED. Es evidencia del bloqueador, no un escenario de alta aprobado. |
| Integridad y activación | Los 32 hashes de migraciones activas, copias históricas y scripts candidatos coincidieron con el preflight. `git diff --check` satisfactorio. Candidata aislada y bases persistentes intactas. |

**Gate P1.2 pendiente por QA-P1-001.** La verificación acumulada distingue el escritor y sus flujos probados de la regresión de onboarding pendiente. Se recomienda aprobar una capacidad de bloqueo acotada en Identity que preserve el orden existente y evite conceder UPDATE general a runtime. Después corresponde repetir la regresión de alta y sus auditorías asociadas en candidata. P1.3 requiere autorización separada. P1.4, promoción y aceptación independiente permanecen pendientes.

> **P1.1.** El V5 candidato materializa el contrato SQL para eventos nuevos exitosos, con contexto, ámbito, correlación y guardas. [Ver contratos y evidencia SQL P1.1](../refinamiento/CommerceCore_P1_1_Linea_Base_Verificacion.md#privilegios-e-integración-posterior). La propagación Java y la adaptación de recorders corresponden a P1.2. La importación de eventos legados con metadatos ausentes espera política aprobada.

OBS-EP09-021 y OBS-EP09-025 incorporan a P1 infraestructura centralizada, persistencia real, protección histórica, atomicidad y propagación de contexto. `audit_event` será la única tabla general. Este diseño desarrolla EP-08/HU-019, R1-06 y los límites de ADR-017. Revisiones de TC e historial de conversión son evidencia de dominio. Se propone probar P1 con alta y corrección internas de tasas. Los nombres nuevos, nulos permitidos y política de exposición requieren revisión física final.

## E3 — Contrato físico y lógico

| Campo | V1–V13 | Propuesta para P1 y obligatoriedad |
|---|---|---|
| ID del evento | `audit_id UUID` PK, default UUID generado | Reusar. Identidad técnica del evento, independiente de la entidad y la correlación. |
| Empresa | `tenant_id UUID NOT NULL` FK tenant | Reusar FK y admitir NULL solo para evento verdaderamente global o sin contexto empresarial válido. Exigir tenant real en evento empresarial, incluso si lo ejecuta un actor autorizado de plataforma. Derivar ámbito de la operación resuelta, no inferirlo de un UUID del cliente. |
| Actor real | `actor_user_id UUID` nullable, FK global | Obligatorio para operación humana autenticada, incluido operador de plataforma. NULL para sistema o actor no verificado en rechazo. Contrato distingue ambos en el contexto. No crear usuario ficticio ni ligar a membresía. |
| Autorización | Sin columna canónica | `actor_context JSONB`, propuesta. Obligatorio en eventos nuevos del escritor central. Esquema versionado y acotado con clase de actor, alcance y permiso/decisión pertinentes o motivo de ausencia. La identidad permanece en `actor_user_id`. No guardar token, lista completa de claims ni permisos innecesarios. NULL permitido para evidencia importada cuyo contexto no consta, con política explícita de importación. |
| FechaHora | `occurred_at TIMESTAMPTZ NOT NULL DEFAULT now()` | Reusar. Instante efectivo asignado por fuente confiable en backend. Acordar si la hora es la del evento o inicio de transacción para escrituras de lote. Proveer fecha original al importar y conservar el default donde corresponda. |
| IP | Sin columna | `source_ip INET` nullable, IPv4/IPv6 sin puerto y sin prefijo de red distinto de dirección individual. Ausente si no se obtuvo de fuente confiable o si la tarea interna carece de conexión. |
| Módulo | Sin columna | `source_module VARCHAR(32)` propuesto. Obligatorio al producir eventos nuevos y validado por catálogo de backend coherente con ADR-017. `onboarding` para su caso de uso orquestador, `identity`, `tenant` o `catalog` según operación. No tomarlo del cliente ni deducirlo retrospectivamente sin evidencia. Determinar convención para legacy sin dato. |
| Acción, entidad e ID | `action VARCHAR(100)`, `entity_type VARCHAR(100)`, `entity_id UUID`, NOT NULL | Reusar los tres para modificaciones confirmadas. Si se decide que la misma tabla contiene intentos con entidad o ID desconocidos, aprobar nullabilidad condicional para ese tipo de evento. No crear IDs ficticios. Las acciones y entidades se emiten por catálogo del backend. |
| Antes/después | `before_data`, `after_data` JSONB nullable | Reusar, con lista de campos permitidos por acción. Alta puede carecer de antes. Corrección de tasa conserva par, día, IDs de revisiones anterior/nueva, valor y versión donde corresponda. Sin columnas paralelas de revisión general. Eliminar campos sensibles ajenos al propósito. |
| Correlación | `correlation_id VARCHAR(100)` nullable | Reusar tipo compatible. Obligatoria para modificaciones nuevas, generada o validada por backend y propagada a todas las escrituras de la operación/lote. Nula para evidencia legada ausente. No es única ni actúa como idempotencia. |
| Resultado | Sin columna | `outcome VARCHAR(24)` propuesto con valores controlados. Exigir un resultado explícito en eventos nuevos, inicialmente éxito confirmado para el escritor de negocio. Separar rechazo de seguridad y error técnico. Para histórico, conservar desconocido cuando no exista evidencia. Tipos y restricciones finales pendientes. |

Conservar `ix_audit_tenant_entity` e `ix_audit_tenant_time`. Un índice parcial de eventos globales o uno por correlación requerirá consultas aprobadas y justificación. No crear una superficie nueva de consulta en P1. El escritor central valida invariantes del contrato nuevo. La política física para distinguir filas importadas y nuevas, representar metadatos desconocidos y reforzar esos invariantes mediante checks debe aprobarse antes de aplicar la línea base. Un registro global queda fuera de toda consulta empresarial. `AUDIT_READ` conserva aislamiento por tenant y no habilita indiscriminadamente costos, IP ni otros campos restringidos.

## Integración Java propuesta y evidencia estática

Audit posee un escritor común con transacción obligatoria existente, adaptador JDBC único y contrato de evento más contexto inmutable. Backend resuelve identidad, autorización, tenant y módulo desde el caso de uso y propaga IP/correlación confiables desde el borde. Los contratos de emisión tipados siguen siendo puntos de integración. Cada adaptador prepara snapshots permitidos y delega el INSERT al escritor común. Si falla validación, serialización, SQL o commit, propagar el fallo y revertir toda la transacción de negocio. Mantener captura sincrónica y evitar transacción independiente para éxitos. Los eventos de rechazo técnico o de seguridad siguen un canal separado del flujo de éxito. Su alcance de persistencia y retención se aprueba antes de incorporarlos. No habilitar lecturas arbitrarias entre módulos.

| Consumidor actual | Evidencia funcional | Adaptación propuesta |
|---|---|---|
| `JdbcTenantAuditRecorder.record` y `OnboardingAuditService` | Recorder con `MANDATORY` y correlación opcional. Identidad y onboarding reutilizan `TenantAuditEvent`, incluidos miembros, roles y snapshots de permisos. | Conservar acciones, referencias, cambios de permisos y correlación recibida. Elegir módulo por operación verificada, pues el recorder es compartido. |
| `JdbcCategoryAuditRecorder.record` | `MANDATORY`, escribe antes/después sin correlación en INSERT. | Pasar contexto y correlación desde administración de categorías. |
| `JdbcProductAuditRecorder.record`, `recordStatusChanges`, `recordPublicationChange` | `MANDATORY`, inserta snapshots y correlación cuando disponible, incluidos lotes y razón. | Conservar correlación común y una evidencia por entidad. Revisar eficiencia por lote sin confirmar parcialmente. |
| `JdbcPriceAuditRecorder.sale`, `cost`, `exchangeRate` | `MANDATORY`, INSERT sin correlación. También implementa `ProductCommercialHistoryQuery` con lectura por tenant, producto y acciones comerciales. | Centralizar escritura y añadir contexto/correlación. Mantener lectura limitada del caso de uso y su semántica histórica, sin convertirla en consulta general ni mezclar costos privados. |
| `JdbcCatalogSettingsAuditRecorder.recordUpdate` | `MANDATORY`, snapshots, motivo y correlación. | Conservar serialización, actor y motivo. Delegar INSERT al escritor central. |
| Alta y corrección internas P1 propuestas | No se localizaron operaciones de tasa tipada. `ExchangeRateAdministration` actual usa V7 y permisos funcionales existentes. | Usar Catalog y Audit dentro de la misma transacción, sin exponer endpoints nuevos. Una corrección fallida por CAS o Audit no confirma revisión, cambio de puntero ni éxito auditado. P2 reutiliza el contrato interno aprobado. |

## IP, protección y ciclo de vida

- En conexión directa usar la dirección del peer solo si representa al cliente según la topología aprobada. Tras proxy, confiar únicamente en saltos autenticados o explícitamente permitidos y cabeceras normalizadas por ese borde. Ignorar las cabeceras reenviadas desde orígenes no confiables y tratar cadenas o direcciones inválidas como ausencia. No se localizó política `quarkus.http.proxy` en la configuración versionada revisada. No se inspeccionó infraestructura desplegada.
- Bajo Cloudflare, validar control del origen y la cadena completa, incluida la variación de semántica en Workers. La presencia de `CF-Connecting-IP` o `X-Forwarded-For` no autentica por sí sola al emisor. Definir listas/red, proxy intermedio, comportamiento IPv4/IPv6 y acceso directo antes de habilitar la ingesta. [Referencia Cloudflare](https://developers.cloudflare.com/fundamentals/reference/http-headers/).
- Runtime inserta y solo lee lo justificado por contratos existentes. Revocar UPDATE, DELETE y TRUNCATE y añadir guardas complementarias. El propietario y las cuentas privilegiadas están fuera de esa frontera de integridad, bajo procedimientos operativos. [Catálogo PostgreSQL](postgresql-roles-privilegios-triggers.md).
- Retención HU-019 mínima de cinco años y ventana inicial de consulta frecuente de un año configurable. Preservar archivado íntegro y recuperación autorizada. La duración mínima no autoriza borrado automático. Decidir posteriormente acceso a evidencia sensible/IP, archivo, restauración y registro de acceso, sin conceder privilegios de mantenimiento a runtime.

## Verificación prevista

PostgreSQL temporal con transacciones de aplicación y runtime real. Verificar eventos correctos para los cinco adaptadores, actores empresariales/de plataforma/sistema, ausencia legítima de tenant/IP, propagación de correlación, snapshots permitidos y rechazo de contexto incompleto. Simular error real del INSERT y commit fallido, comprobar que no queda estado parcial ni éxito. Probar denegación de privilegios y activación independiente de guardas, además de lecturas acotadas y conservación de evidencias importadas. Validar política proxy con conexión directa, borde confiable y cabeceras no confiables en infraestructura temporal, con Keycloak cuando corresponda. Pruebas previstas, sin ejecución en DB-002.
