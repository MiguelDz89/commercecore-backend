# Catálogo propuesto de roles, privilegios, funciones y triggers PostgreSQL

## HU-010.1 · controles verificados en la candidata aislada

Este inventario corresponde a `src/test/resources/db/hu010-candidate/V9__typed_catalog_attributes.sql`. El arranque ordinario sigue en V1–V8. El propietario es `commercecore_owner`; el migrador asume el propietario para Flyway. `commercecore_runtime` y PUBLIC carecen de permisos sobre las tablas y funciones nuevas. `hu010_fixture_writer` existe solo en PostgreSQL desechable y recibe EXECUTE sobre las cinco firmas operativas probadas, sin DML directo ni membresía de propietario.

| Función o control | Firma y comprobación |
|---|---|
| `hu010_create_definition` | `(uuid,uuid,text,text,text,text,text,integer,boolean,boolean)`. SECURITY DEFINER, alta bajo lock y restricciones de identidad. |
| `hu010_edit_definition` | `(uuid,uuid,bigint,text,text,text,integer,boolean,boolean,text)`. SECURITY DEFINER, CAS, unidad con historia y baja protegida. |
| `hu010_write_option` | `(uuid,uuid,bigint,uuid,text,integer,text,boolean)`. SECURITY DEFINER, CAS de definición y conservación de opciones usadas. |
| `hu010_write_association` | `(uuid,uuid,bigint,uuid,boolean)`. SECURITY DEFINER, CAS de definición y vigencia histórica. |
| `hu010_write_value` | `(uuid,uuid,bigint,uuid,text,uuid[])`. SECURITY DEFINER, CAS de producto, entrada numérica exacta y renovación/retirada atómica. |
| Auxiliares y triggers | `hu010_parse_integer(text)`, `hu010_parse_decimal(text)`, `hu010_parse_date(text)`, `hu010_lock_catalog(uuid)`, `hu010_nonempty_multi()`. Sin EXECUTE a runtime/PUBLIC. Los triggers diferibles `hu010_multi_value_shape` y `hu010_multi_member_shape` comprueban cardinalidad al confirmar. |
| Staging | `hu010_stage.approved_batch` se aprovisiona solo en fixtures autorizados. V9 verifica propietario y privilegios efectivos, incluido UPDATE por columna, antes de consumirlo. |

Las cinco rutinas fijan `search_path=pg_catalog,pg_temp` y califican los objetos. La evidencia QA incluye denegación de DML/EXECUTE a runtime, permisos temporales por firma, espera CAS observada y rechazo de ACL de staging por columna. Los permisos de aplicación, las guardas ACTIVE y Audit funcional tienen gates posteriores. [Evidencia y límites HU-010.1](../refinamiento/CommerceCore_Diseno_Tecnico_HU010.md#codex-impl-ep03-003--cierre-técnico-hu-0101).

> **DB-003.** `DatabaseStartup` provisiona owner NOLOGIN, migrador y runtime con las ACL ya acreditadas. El migrador asume el owner para aplicar y validar la línea base activa. El JAR recibe la cuenta runtime y el arranque ordinario tiene migrate y validate desactivados. Se conserva la ACL de PG-F10 y la lectura acotada de Audit. [Arranque coordinado](../../README.md#arranque-coordinado-del-jar).

## QA-P1-001-D01 — Función Identity de candidata V2

**PG-F10** documenta `public.identity_lock_accounts(UUID, UUID) RETURNS TABLE (user_id UUID)`. V2 candidata la crea y fija sus permisos en la misma migración. Flyway ejecuta como `commercecore_owner` (NOLOGIN). La función usa `SECURITY DEFINER`, `search_path = pg_catalog, pg_temp` y consulta calificada de `public.user_account`. Solo devuelve UUID encontrados. Solicitudes con un UUID repetido seleccionan la fila una vez. Una cuenta ausente no produce fila. Los argumentos UUID son tipados y no controlan nombres ni SQL. El caso de uso sigue a cargo de validar al actor, el destino y el estado de ambas cuentas.

El consumidor es `JdbcIdentityOnboardingStore.lockAndVerifyAccounts`. Preserva la semántica `FOR UPDATE OF account`, en orden ascendente de UUID, y la conexión JTA del llamador retiene el bloqueo al retornar. Ante dos altas simultáneas sobre las mismas cuentas el segundo backend espera, incluso con argumentos invertidos. El bloqueo termina al confirmar o revertir la transacción. La secuencia de onboarding conserva bloqueo de cuentas antes del bloqueo empresarial y revalidaciones posteriores.

| Capacidad | Runtime | Propietario / migrador | PUBLIC y rol sin concesión |
|---|---|---|---|
| Ejecutar PG-F10 | EXECUTE directo, sin opción de conceder | Propietario por titularidad. Migrador asume al propietario en migración autorizada | ACL PUBLIC revocada |
| Bloqueo SQL directo, UPDATE general o por columnas, DELETE y TRUNCATE en `user_account` | Sin acceso. SELECT e INSERT preexistentes se conservan | Capacidad de propietario solo en proceso autorizado | Sin nueva capacidad |
| Alterar/reemplazar/eliminar PG-F10 o crear en `public`/`pg_catalog` | Sin acceso | DDL por propietario según proceso aprobado | Sin nueva capacidad |
| Asumir propietario o migrador | Sin membresía directa o transitiva capaz de elevarlo | Membresía específica de migración al propietario | Sin cambio |

Un runtime comprometido podría generar contención sobre cuentas existentes. La función no sustituye autorización funcional ni protege frente a un propietario privilegiado. La cualificación de tabla impide resolver objetos temporales homónimos. H/I siguen pendientes. La candidata conserva seis migraciones y agrega una función persistente sin tablas ni triggers adicionales. Las pruebas de ACL, orden, aislamiento de filas y liberación están en `P1BaselineMigrationTest`. La revalidación concurrente de cuenta y rollback de Audit están en `P1CentralAuditHttpTest`. [Evidencia R1](audit-centralizado-p1.md#qa-p1-001-d01--resolución-y-verificación-r1).

> **Implementación candidata P1.1.** El V2 candidato conserva los ocho triggers y seis funciones de V4. V5/V6 implementan PG-T1, T2, T4, T6, T7, T8 y T9. Cuatro funciones adicionales, con `reject_history_mutation` compartida por las guardas de historia. PG-T3 y PG-T5 no se crean como triggers. La [matriz temporal de ownership y grants](../refinamiento/CommerceCore_P1_1_Linea_Base_Verificacion.md#privilegios-e-integración-posterior) refleja el bootstrap con administración efímera, migrador y runtime separados.

**P1.2.** Para Audit se conservan INSERT y SELECT de cuatro columnas para historial comercial. El escritor preasigna UUID y no utiliza RETURNING. QA-P1-001 registra por separado el bloqueo de onboarding sobre `user_account` mediante `SELECT … FOR UPDATE`, que el JDBC de Identity necesita para serializar cuentas. El rol candidato carece de UPDATE. Cualquier decisión sobre una capacidad de bloqueo adicional requiere aprobación expresa. [Observaciones y evidencia P1.2](audit-centralizado-p1.md).

> **Vigencia DB-002.** El [inventario integral y el diseño de controles actualizado](#inventario-estático-de-v1v13) incorporan OBS-EP09-020–025. Los catálogos iniciales de R1-05 se conservan como antecedente. P1 incorpora Audit centralizado y los controles técnicos de la nueva línea base, sujetos a aprobación física y autorización de ejecución.

**Estado: propuesta documental para revisión arquitectónica; no implementado.**
**Ámbito:** EP-09/HU-020 y controles necesarios de sus evidencias; no constituye
una política global aprobada para `audit_event`. Basado en R1-05 aprobado
conceptualmente el 24/11/2026 y en las restricciones existentes documentadas en
[V4 RBAC](v4-integridad-rbac.md). Los identificadores `PG-R*`, `PG-F*` y
`PG-T*` son referencias documentales, no nombres SQL reservados.

## Principios y límites

- Separar identidad runtime, migrador Flyway, propietario de esquema y
  administración privilegiada de infraestructura. Preferir propietario
  `NOLOGIN`; ningún secreto o credencial se documenta aquí.
- Runtime no es propietario de `rate_day`, `rate_revision` ni de la evidencia
  histórica; no recibe DDL, `CREATE` en esquema, `TRUNCATE`, administración de
  triggers ni capacidad para asumir el propietario.
- Los permisos son mínimos y explícitos. Revisar permisos efectivos heredados,
  membresías de rol y cualquier capacidad `SET ROLE`; no basta inspeccionar
  grants directos.
- Revisiones append-only se protegen por privilegios y triggers complementarios.
  Esto cubre operaciones ordinarias de runtime, no a un owner/superuser capaz de
  alterar el esquema, cambiar propiedad, modificar funciones o deshabilitar
  triggers.
- Toda función privilegiada se revisa por propietario, `EXECUTE`, SQL dinámico,
  calificación de objetos y `search_path`. Una función `SECURITY DEFINER` debe
  fijar una ruta segura, usar referencias calificadas cuando proceda y no ser
  ejecutable por `PUBLIC` sin necesidad comprobada.
- La política de privilegios de V4 protege objetos RBAC concretos y no demuestra
  que esos roles estén configurados para EP-09. Revisar el despliegue real antes
  de implementar; este documento no afirma grants efectivos.

## Roles lógicos propuestos

| Ref. | Responsabilidad | LOGIN/propiedad propuesta | Permitido | Prohibido / controles | Hito |
|---|---|---|---|---|---|
| PG-R1 Runtime CommerceCore | Operaciones de aplicación autorizadas | LOGIN separado; no propietario de esquema ni tablas históricas | Leer tasas; insertar revisiones autorizadas; crear identidad; actualizar columnas permitidas del puntero/versión bajo CAS; insertar auditoría necesaria | UPDATE/DELETE/TRUNCATE en revisiones; DDL; deshabilitar triggers; asumir owner/migrador; grants comerciales implícitos | P1 y posteriores |
| PG-R2 Migrador Flyway | Aplicar migraciones previamente aprobadas | LOGIN operacional separado; no compartido con runtime | DDL/DML estrictamente requerido por migraciones, bajo procedimiento y ventana controlados | Uso por tráfico de aplicación; credenciales compartidas con runtime | P1 |
| PG-R3 Propietario de esquema/objetos | Propiedad y mantenimiento estructural | Preferentemente `NOLOGIN`; no cuenta de aplicación | Poseer objetos y funciones; permisos administrativos otorgados a migrador solo para despliegue | Uso ordinario de negocio; credencial disponible al runtime | P1 |
| PG-R4 Administración privilegiada de infraestructura | Recuperación y administración de PostgreSQL | Identidad administrativa fuera del runtime | Operaciones privilegiadas bajo control operativo, aprobación y registro | Uso rutinario; suponer que constraints/triggers la limitan | Operacional |

La matriz real debe listar por objeto los grants directos, grants heredados,
membresías transitivas, `SET ROLE`, ownership y capacidades de bypass. Gestionar
credenciales mediante el mecanismo operativo aprobado; nunca incluir valores en
documentación ni logs. Cambios de roles efectivos, usuarios y grants requieren
autorización independiente y no están cubiertos por esta consolidación.

## Matriz de privilegios propuesta

| Objeto | Runtime | Migrador | Owner | Observaciones |
|---|---|---|---|---|
| `rate_day` | SELECT/INSERT y UPDATE limitado a puntero vigente, versión y metadatos aprobados | DDL temporal de migración y grants | Control total de propietario | PostgreSQL concede UPDATE por columnas; verificar que no permita cambiar tenant/fecha/par/tipo. El FK diferible valida pertenencia al COMMIT. |
| `rate_revision` | SELECT e INSERT bajo servicio autorizado | DDL temporal; inserción solo si el plan de migración lo requiere | Control administrativo | Runtime sin UPDATE, DELETE o TRUNCATE. No cascade delete desde identidad. Trigger es defensa adicional. |
| estructuras de idempotencia | Ninguna en P1; permisos mínimos en P2 tras aprobar | DDL en P2 | Control administrativo | `copy_request` queda en P2; no anticipar. |
| historial de conversión | Ninguna en P1/P2; acceso mínimo de conversión en P3 | DDL en P3 | Control administrativo | `cost_conversion_history` queda en P3; no anticipar. |
| auditoría existente | Sin ampliación global autorizada por R1-05 | Migración solo para cambios futuros aprobados | Administración según política Audit | R1-06 exige evento de negocio atómico; no autoriza alterar automáticamente esquema, retención o lectura global de `audit_event`. |

La actualización del puntero debe tener una operación autorizada que compruebe
`expectedVersion` y aumente versión una sola vez. El rol runtime no debe poder
ejecutar un UPDATE general que altere identidad de negocio o contenido de una
revisión. Las restricciones SQL no sustituyen autorización de aplicación ni
revalidación de tenant.

## Catálogo documental de triggers y funciones propuestos

Los nombres siguientes son alias documentales y no nombres físicos aprobados.
No hay migración ni objetos creados por este documento. R1-05 aprueba la
condición de documentar protección exhaustiva, no cada implementación SQL.

| Ref. | Nombre propuesto | Tabla / evento / momento / granularidad | Función propuesta | Invariante y requisito | Hito | Excepciones y limitaciones | Pruebas previstas |
|---|---|---|---|---|---|---|---|
| PG-T1 | `protect_rate_revision_append_only` | `rate_revision`, BEFORE UPDATE OR DELETE, ROW | PG-F1 | Bloquear mutación ordinaria tras confirmación; R1-05/OBS-014 | P1 | Owner/superuser puede alterar o deshabilitar mecanismo. No se requiere mutar revisiones para corrección. | UPDATE/DELETE runtime rechazados; INSERT permitido; revisión previa intacta tras corrección. |
| PG-T2 | `protect_rate_revision_truncate` | `rate_revision`, BEFORE TRUNCATE, STATEMENT | PG-F2 o privilegio que deniegue acción | Evitar vaciado de historia; R1-05/OBS-014 | P1 | Permisos que niegan TRUNCATE son primera barrera; revisar ownership y rutas de mantenimiento. | TRUNCATE runtime rechazado; datos conservados. |
| PG-T3 | `validate_current_rate_revision` | `rate_day`, constraint trigger diferible al COMMIT, granularidad requerida por diseño | PG-F3, si las FK no expresan toda integridad requerida | Complementar primera revisión/relación vigente; R1-01 | P1 solo si se demuestra necesario | No duplicar checks que FK compuestas diferibles ya garantizan. Especificar visibilidad, NEW/OLD y aislamiento. | Commit válido, ausencia de revisión rechazada, referencia cruzada rechazada, rollback. |
| PG-T4 | `protect_rate_day_identity` | `rate_day`, BEFORE UPDATE, ROW | PG-F4 | Impedir alteración ordinaria de tenant/fecha/par/tipo; R1-05 | P1 | Permitir únicamente columnas aprobadas del puntero/versión; no confundir con autorización de negocio. | Cambio de identidad rechazado; puntero/CAS permitido por ruta autorizada. |
| PG-T5 | `validate_rate_revision_provenance` | `rate_revision`, validación de INSERT/constraint diferible según necesidad, ROW | PG-F5 | Coherencia de origen, ambos nulos o ambos completos; R1-02/03 | Estructura P1; semántica de copia P2 | FK garantiza identidad tenant-scoped; fecha anterior, tipo/par, valor, autorización y política V7 pueden requerir lógica transaccional. | Pares nullables, origen de otro tenant, tipo/par o fecha inválidos. |

Antes de diseñar `SECURITY DEFINER`: determinar si es imprescindible. Si lo es,
revisar dueño no-login, `search_path` fijado (sin esquema escribible no
confiable), nombres calificados, parámetros, `EXECUTE` revocado a `PUBLIC`,
grants efectivos, privilegios dentro de función y exposición de errores. No
dejar que runtime elija objetos mediante nombres no confiables. Revisar
disparadores deshabilitados, replicación/bypass, restauraciones y comandos de
mantenimiento; no declarar protección absoluta frente a roles privilegiados.

## Auditoría R1-06 y contexto

Contrato lógico aprobado: tenant, actor real, contexto de autorización, instante,
IP, módulo origen, acción, entidad/identificador, revisión anterior/nueva,
valores pertinentes, correlation ID y resultado. El vínculo del actor permanece
global a `user_account`; no forzar membresía tenant para actores de plataforma.
La actuación de plataforma no concede permiso empresarial. El evento de éxito
de tasa y cambio de puntero comparte transacción; fallo de auditoría revierte.

`TIMESTAMPTZ`, `INET` y catálogo backend de módulos son propuestas físicas. La
IP solo puede derivarse de la conexión o de cabeceras de proxy cuya cadena sea
explícitamente confiable y validada; no confiar en `X-Forwarded-For` por defecto.
Cloudflare u otro proxy requiere una política de origen/red documentada. Si IP
no está disponible, registrarla como ausente conforme al contrato, sin
fabricarla. Restringir el acceso a IP y snapshots por privacidad/retención. No
incluir JWT, tokens, credenciales ni secretos en before/after.

Correlation ID agrupa operaciones/eventos observables; no asegura repetición
idempotente. Las respuestas repetidas de copia se resuelven con la clave de
solicitud de P2, después de revalidar autorización. Distinguir auditoría de
operación confirmada, rechazo de seguridad y fallo técnico, sin marcar un
rollback como modificación exitosa.

## Separación de hitos

| Alcance | Controles documentales | No incluido |
|---|---|---|
| P1 | Tablas de identidad/revisión, constraints, privilegios necesarios de runtime, append-only y evento de creación/corrección; migración aditiva cuando se autorice | Workflow de copia, idempotencia, conversiones, cambio global de Audit, aprovisionamiento I, coordinación H |
| P2 | Registro/consulta/corrección/copia, autorización vigente, clave idempotente y auditoría de operación | Historia de costo extranjero P3; ningún permiso concedido implícitamente |
| P3 | Conversión exacta e historial de evidencia, snapshot, actor y auditoría atómica | Compras/ventas futuras, publicación G |
| Audit transversal | Política independiente para eventos de plataforma/tenant, retención, archivado y consulta | No expandir en P1 sin decisión y alcance explícitos |
| H/I | Suspensión, revocación y coordinación transversal hasta commit | Permanecen independientes; no se resuelven con el bloqueo Catalog ni por esta propuesta |

## Gate

La existencia de [V4](v4-integridad-rbac.md) evidencia precedentes de controles
de integridad RBAC, pero no implementa este catálogo EP-09 ni demuestra grants
runtime efectivos. Deben revisarse físicamente propietario, membresías, función,
triggers y permisos antes de implementar. No se ejecutaron inspecciones de
PostgreSQL en esta tarea. ADR-019 requiere aprobación física final; Flyway está
pendiente de decisión y P1 no está autorizado.

## Inventario estático de V1–V13

La revisión de [V4](../../src/main/resources/db/migration/V4__enforce_rbac_integrity.sql) identifica **8 triggers definidos por el proyecto, 6 funciones persistentes y ningún procedimiento**. V4 también contiene un bloque `DO` de preflight (líneas 3–25) que bloquea tres tablas y lee permisos/roles antes de instalar controles. No persiste como rutina. V1–V3 y V5–V13 no contienen funciones, procedimientos ni triggers definidos por el proyecto. PostgreSQL genera mecanismos internos para FK. La ausencia de DDL de triggers en Tenant, Onboarding, Catalog o Audit no implica ausencia de checks, FK, índices, autorización ni auditoría Java. Las otras estructuras existentes (atributos, BOM, media, vehículos e importación) se inventarían en la [matriz del modelo relacional](../refinamiento/CommerceCore_Diseno_Reconstruccion_Flyway_DB_002.md).

### Triggers existentes

Todos provienen de V4. RI designa `RbacV4IntegrityTest` y RM `RbacV4MigrationTest`. Los casos indicados se localizaron estáticamente. `NO ACTION` y las demás acciones FK permanecen según su script; la tabla describe los triggers explícitos.

| Trigger y línea V4 | Tabla, evento, orden y nivel | Función y efecto SQL | Requisito, dependencia y riesgos | Pruebas existentes / previstas | Clasificación |
|---|---|---|---|---|---|
| `rbac_permission_role_lock`, 99 | `role_permission`, BEFORE INSERT/UPDATE/DELETE ROW | `rbac_lock_permission_role`, actualiza `app_role.name=name` en padres OLD/NEW ordenados | Serializa escritores RBAC, dispara guardia inmediata de padre y encola validación diferida. No reescribe el enlace desde el padre. Bloqueo por fila, trabajo por enlace y posible ciclo al modificar varios roles en orden distinto. Único SECURITY DEFINER. | RI escritores concurrentes, stale snapshot y runtime sin bypass. Prever lotes multirol y orden Identity/Catalog. | CONSERVAR |
| `rbac_role_guard`, 104 | `app_role`, BEFORE UPDATE/DELETE ROW, incluida actualización indirecta | `rbac_guard_role`, rechaza cambios de código, nombre o identidad del rol protegido, borrado y promoción de rol ordinario | Defensa de TENANT_ADMIN sobre OLD/NEW. Sin escrituras ni recursión propia. Coste por fila e interacción con cascadas legítimas de rol ordinario. | RI cambios protegidos y cascada ordinaria. Prever rename/movimiento y borrado masivo mixto. | CONSERVAR |
| `rbac_catalog_guard`, 106 | `permission`, BEFORE UPDATE/DELETE ROW | `rbac_guard_catalog`, protege los tres códigos base frente a borrado/renombre | Garantía de catálogo aun sin enlaces; FK solo cubre filas referenciadas. Sin escrituras adicionales, coste por fila. | RI protección del catálogo. Prever sentencias múltiples y runtime sin escritura al catálogo. | CONSERVAR |
| `rbac_no_truncate_role`, 108 | `app_role`, BEFORE TRUNCATE STATEMENT | `rbac_reject_truncate`, lanza 23514 antes de vaciar | Preserva roles, incluso mediante cascada de TRUNCATE. Sin recursión ni DML, la sentencia puede requerir bloqueo exclusivo. | RI detecta denegación de TRUNCATE. Prever prueba independiente del grant por tabla. | CONSERVAR |
| `rbac_no_truncate_role_permission`, 109 | `role_permission`, BEFORE TRUNCATE STATEMENT | `rbac_reject_truncate` | Preserva enlaces que el TRUNCATE no valida con triggers de fila. Mismos límites de propietario y bloqueo. | RI / prever TRUNCATE directo y multitabla. | CONSERVAR |
| `rbac_no_truncate_permission`, 110 | `permission`, BEFORE TRUNCATE STATEMENT | `rbac_reject_truncate` | Preserva catálogo requerido. Mismos límites y bloqueo. | RI / prever TRUNCATE directo y multitabla. | CONSERVAR |
| `rbac_role_integrity`, 111 | `app_role`, AFTER INSERT/UPDATE ROW, diferible inicialmente | `rbac_validate_affected_roles` → `rbac_check_role`, lee rol y permisos | Impide confirmar rol protegido incompleto o asignar administrativos a rol ordinario. Valida incluso alta sin filas hijas. En altas masivas puede acumular verificaciones repetidas. Sin DML propio. | RI creación en varias sentencias y commit inválido. RM upgrade y datos inválidos. Prever cambios de diferimiento y lote. | CONSERVAR |
| `rbac_permissions_integrity`, 113 | `role_permission`, AFTER INSERT/UPDATE/DELETE ROW, diferible inicialmente | `rbac_validate_affected_roles` → `rbac_check_role` para OLD/NEW | Valida el conjunto final tras cambio o traslado de enlaces. Complementa validación del padre y bloqueo previo. Coste de consultas repetidas por fila. No añade escrituras. | RI rollback cruzado, carreras y cascada ordinaria. Prever cualquier deduplicación solo tras demostrar equivalencia. | CONSERVAR |

### Funciones y preflight existentes

| Objeto V4 | Ruta de ejecución y SQL relevante | Propiedad / privilegios y riesgo | Evidencia y decisión |
|---|---|---|---|
| `rbac_lock_permission_role()`, 33–48 | Ordena por tenant/rol los padres distintos de OLD/NEW y hace UPDATE calificado de `public.app_role`. | SECURITY DEFINER, `search_path=pg_catalog,public,pg_temp`, EXECUTE revocado a PUBLIC en V4. Revisar dueño, ruta y escrituras de esquema en línea base. Materializa versión de fila, por lo que pueden surgir `40001` y `40P01`; reintento futuro abarca la transacción completa con límite. | RI escritores independientes y runtime. CONSERVAR semántica. |
| `rbac_guard_role()`, 50–63 | Predicados OLD/NEW y `RAISE EXCEPTION` 23514. | SECURITY INVOKER por omisión, sin DML ni lectura externa. Se invoca en la fase inmediata del padre. | RI protegido y ordinario. CONSERVAR. |
| `rbac_guard_catalog()`, 65–72 | Protege por predicado los tres códigos, `RAISE EXCEPTION` 23514. | INVOKER, sin DML ni lectura externa. | RI protección de catálogo. CONSERVAR. |
| `rbac_reject_truncate()`, 74–77 | Lanza 23514 usando `TG_TABLE_NAME`. | INVOKER. Compartida por tres triggers. Se debe comprobar el control TRUNCATE además de la denegación de permisos. | RI y pruebas de fase de sentencia previstas. CONSERVAR en RBAC. |
| `rbac_check_role(uuid,uuid)`, 79–90 | SELECT rol, cuenta enlaces y tres códigos aprobados con `FILTER`. No hay validación si el rol ya no existe. | INVOKER. Lecturas sin calificar de `app_role`/`role_permission` con ruta fijada. Revisar calificación y privilegios efectivos de lectura. Coste por rol afectado y por cada evento diferido. | RM/RI por sus invocadores. CONSERVAR semántica. |
| `rbac_validate_affected_roles()`, 92–97 | Llama el validador para OLD/NEW según `TG_OP`. | INVOKER y ruta fijada. Puede validar dos veces la misma identidad en UPDATE. Ninguna escritura o recursión propia. | RI y RM. CONSERVAR. Optimizar solo tras evidenciar impacto y paridad. |
| `DO` y `LOCK TABLE`, 3–25 | Preflight anónimo. Comprueba catálogo, nombres y conjuntos de permisos y detiene la instalación si hay incompatibilidad. | Solo migrador, en la transacción aprobada de instalación. Puede bloquear escrituras durante evaluación de datos. No es un procedimiento persistente. | RM upgrade válido/rollback inválido. CONSOLIDAR como gate de carga legada, conservando la semántica en instalación limpia donde aplique. |

V4 ordena padres dentro de cada mutación, pero una transacción masiva aún puede adquirir múltiples roles en orden incompatible. La actualización del padre no vuelve a modificar `role_permission`, de modo que el grafo observado no es recursivo. No se infiere ausencia de deadlock ni de bloqueo con SQL externo. Verificar sobre PostgreSQL temporal. [Reglas de disparo de PostgreSQL](https://www.postgresql.org/docs/18/sql-createtrigger.html).

## E5 — Redundancia y mecanismos recomendados para la nueva línea base

Todos los nombres de esta sección son propuestos. La ubicación de migración será B5/B6 o la que se apruebe. El diseño de avance y la prueba de suficiencia están en [EP09-003](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md#avance-monotónico-e-integridad-al-commit).

| Control | Clasificación y mecanismo concreto | Función/efecto, orden y seguridad | Prueba prevista y límite |
|---|---|---|---|
| PG-T1 `protect_rate_revision_append_only` | IMPLEMENTAR NUEVO. `rate_revision`, BEFORE UPDATE/DELETE ROW, más ausencia de ambos grants. | PG-F1, rechazo incondicional, invoker. Sin DML o dependencia circular. | INSERT válido. UPDATE/DELETE bloqueados por privilegio y por trigger en un rol de prueba temporal que sí pueda invocar el evento. Coste por fila, sin excepción operativa ordinaria. |
| PG-T2 `protect_rate_revision_truncate` | IMPLEMENTAR NUEVO. BEFORE TRUNCATE STATEMENT y ausencia del grant. | PG-F2, rechazo incondicional. Candidato a compartir función genérica con protección Audit. Mantener el mensaje compatible de RBAC si se conserva su función. | TRUNCATE directo/multitabla con y sin grant temporal. El trigger de fila no cubre TRUNCATE. |
| PG-T3 `validate_current_rate_revision` | REEMPLAZAR POR CONSTRAINT para existencia, pertenencia y obligatoriedad. FK compuesta diferible y NOT NULL. | Suprimir función duplicada PG-F3 para esa verificación. El chequeo de número inicial queda en PG-T6 por su distinto invariante. | Commit válido, faltante y puntero ajeno al día/tenant. |
| PG-T4 `protect_rate_day_transition` | CONSOLIDAR protección de identidad y transición de versión. BEFORE INSERT/UPDATE ROW en `rate_day`, junto con UPDATE por columnas. | PG-F4 invoker. INSERT exige versión 0. UPDATE compara identidad anterior/nueva y exige +1, puntero nuevo y que revisiones anterior/nueva correspondan a los números de la transición. Lectura indexada, sin DML. | Alta inválida, cambio de identidad, salto, retroceso, reutilización de revisión histórica, incremento aislado y cambio legítimo. |
| PG-T5 `validate_rate_revision_provenance` | REEMPLAZAR POR CONSTRAINT en P1. FK compuesta y CHECK de pareja nullable. | PG-F5/validación de par/tipo/fecha/valor se evalúa en el caso de uso transaccional P2. Ningún trigger de copia en P1. | Nulabilidad parcial y origen de otra empresa rechazados en P1. Reglas de copia, valor exacto y concurrencia en P2. |
| PG-T6 `validate_rate_day_initial_revision` | IMPLEMENTAR NUEVO. `rate_day`, AFTER INSERT constraint trigger ROW inicialmente diferible. | PG-F6 invoker verifica número 1 en la revisión referida por el puntero original del evento de alta. Lee por PK. Evalúa junto a FK al confirmar. | No permitir alta apuntando a revisión 2 aunque todas las filas existan. Probar variación de orden/diferimiento. |
| PG-T7 `validate_rate_revision_reached` | IMPLEMENTAR NUEVO. `rate_revision`, AFTER INSERT constraint trigger ROW inicialmente diferible. | PG-F7 invoker lee día por PK y exige cobertura por versión final. Complementa PG-T4/6 y el UNIQUE por número. No actualiza padre ni adquiere otro bloqueo de Catalog. | Revisión extra desacoplada, secuencia válida, CAS concurrente, fallo de Audit y rollback en commit. Medir cola de triggers en lotes. |
| PG-T8 `protect_audit_event_mutation` | IMPLEMENTAR NUEVO. `audit_event`, BEFORE UPDATE/DELETE ROW más ausencia de grants. | Reutiliza comportamiento genérico de PG-F1, con mensaje adecuado. Sin DML ni recursión. | Escritura de éxito y denegación separada de ambos controles. El procedimiento futuro de archivo requiere diseño y permiso específico. |
| PG-T9 `protect_audit_event_truncate` | IMPLEMENTAR NUEVO. `audit_event`, BEFORE TRUNCATE STATEMENT y ausencia del grant. | PG-F2, mismo rechazo general que para revisión. | Vaciar directo o indirecto rechazado. Preservar ruta futura de archivado autorizado sin acceso runtime. |

Los guards nuevos son invoker por propuesta, con nombres de objetos calificados, `search_path` controlado y funciones sin privilegios innecesarios. Si se crea una función elevada, evaluar su necesidad, propietario, EXECUTE efectivo y posibilidad de reutilización impropia. No proponer borrado de objetos V4 por similitud: el catálogo, roles, enlaces y el instante de validación protegen casos distintos. Los triggers inmediatos y diferibles no deben depender de un orden alfabético accidental ni escribirse mutuamente. Probar combinación con FK, cambios de diferimiento, volumen y aislamiento. Los rechazos por grants, triggers y constraints son tres evidencias distintas.

## E6 — Matriz vigente para revisión de privilegios y ownership

| Identidad técnica | Login, ownership y membresías | Privilegios concretos propuestos | Control operativo |
|---|---|---|---|
| Runtime Quarkus | LOGIN separado. Sin ownership, membresía heredada o `SET ROLE` a migrador/owner. | `USAGE` en esquema y DML por tabla para consumidores constatados. INSERT/SELECT en tasas, UPDATE de día solo a puntero/versión. Audit INSERT y SELECT justificado por consultas actuales. Usar acceso por columna o mecanismo más estrecho si preserva contratos. Sin UPDATE/DELETE/TRUNCATE en historia ni Audit, DDL, TRIGGER, cambio de esquema, BYPASSRLS ni capacidades de replicación o alteración de protecciones. | Credencial limitada a la aplicación y rotada según entorno. Probar papel efectivo, miembros transitivos, grants a PUBLIC, defaults y pooling. |
| Flyway | LOGIN separado. Ejecuta con capacidad de instalar bajo el dueño mediante membresía de alcance aprobado y elevación explícita. | DDL de línea base, catálogo de permisos y validaciones de instalación. Los privilegios del dueño implican acceso elevado durante migración. | Credencial separada, ventana autorizada y sin reutilización en runtime. Determinar si el proveedor admite el modelo de rol, límites y rollback. |
| Propietario | Preferencia NOLOGIN. Dueño de esquema, tablas, índices, funciones y triggers. Sin pertenencia disponible a runtime. | Puede cambiar DDL, grants y protecciones. Control de `PUBLIC` y permisos por defecto. | Acceso por proceso de despliegue o contingencia controlada. No confiar en guardas como barrera frente a owner. |
| Administración privilegiada | LOGIN o identidad de infraestructura según proveedor. No prestar acceso a runtime. | Operación excepcional y restauración. Capacidad de bypass según rol real. | Acceso auditado, identidad separada, ventana aprobada y control de copia/restauración. Archivar Audit por proceso futuro, sujeto a retención y verificación de integridad. |
| QA en DB efímera | Identidades separadas al simular runtime y probar triggers directamente. | Grants temporales mínimos del evento bajo prueba. Ninguna modificación de cuentas reales. | Acreditar control por privilegio y por trigger en conexiones separadas y descartar entorno tras captura aprobada de evidencia. |

Los privilegios PostgreSQL, códigos RBAC y sus asignaciones empresariales se prueban de forma separada. Los seeds se preservan, `TENANT_ADMIN` mantiene los tres permisos exactos de V4, y el aprovisionamiento funcional empresarial definitivo pertenece a I. El rol de runtime compartido requiere consultas acotadas y autorización de backend para preservar el aislamiento de lectura. H/I conservan la coordinación transversal hasta COMMIT. Las protecciones de P1 incluyen Audit. Archivo, recuperación, consultas nuevas, copia e historia de conversión conservan gates separados. No se crearon ni verificaron objetos reales.

## R1 HU-010.2 — privilegios de rutinas candidatas

En la candidata V10, `public.hu010_write_values(uuid,uuid,bigint,jsonb)` delega en `hu010_apply_value_changes` invoker. La auxiliar y `hu010_definition_for_write` permanecen privadas, sin EXECUTE a runtime, fixtures o PUBLIC; el escritor compatible individual delega y conserva un CAS atómico único por operación plural. Rutinas de edición de definición y escritura de opción/asociación permanecen acotadas. No se concede DML directo a tablas de historia/staging/archivo. El veredicto de privilegios se refiere a la candidata temporal de R1, no a producción ni a una promoción autorizada.

Los diagnósticos SQL CC101–CC106 llevan código estructurado en `DETAIL` sin payload; Java futuro validará y autorizará antes de SQL, traducirá sin consultar una transacción abortada y sanitizará respuestas. Restricciones identificadas conservan `23505/23503`, entradas `22xxx`, contención `55P03`; errores inesperados siguen técnicos. La matriz de evidencia y limitaciones R1 está en [trazabilidad](trazabilidad-refinamiento.md#hu-0102-r1--matriz-de-evidencia).
