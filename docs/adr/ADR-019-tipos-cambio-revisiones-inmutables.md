# ADR-019 — Tipos de cambio diarios, revisiones inmutables y trazabilidad

## Decisión de promoción DB-003 · 25/11/2026

Miguel Díaz, Líder Técnico, aprobó expresamente PROM-D01–D06 y autorizó el corte en el repositorio y su ensayo en infraestructura temporal.

| Decisión | Alcance aprobado |
|---|---|
| PROM-D01 | Cierre técnico definitivo de P1.1–P1.4 con 210 casos aprobados en Java 21. |
| PROM-D02 | Promover V1–V6 a `src/main/resources/db/migration/` con SHA-256 intactos. |
| PROM-D03 | `commercecore_migrator` aplica y valida antes del arranque. Quarkus usa exclusivamente `commercecore_runtime`, con migración y validación al arranque desactivadas. |
| PROM-D04 | Preservar V1–V13 y la base local existente. El traslado de datos y cualquier operación sobre bases persistentes conservan un permiso independiente. |
| PROM-D05 | V1–V6 se establece como línea base definitiva. Los siguientes cambios de esquema comienzan en V7. |
| PROM-D06 | P2–P5 de EP-09 quedan pospuestos. HU-007 es la siguiente prioridad con autorización de implementación propia. |

La ubicación activa de Flyway contiene V1–V6. El operador usa el arranque coordinado del JAR con `DatabaseStartup`. Un fallo en migrate o validate impide lanzar Quarkus. V1–V13 permanece íntegra en la ubicación histórica para su reproducción independiente. [Arranque](../../README.md#arranque-coordinado-del-jar) · [Manifiesto](../refinamiento/CommerceCore_Flyway_Candidata_SHA256.md).

> **CODEX-IMPL-P1-002-R1.** Aprobada QA-P1-001-D01. La candidata V2 incorpora una función Identity `SECURITY DEFINER` para bloquear las cuentas requeridas por onboarding, sin UPDATE directo para el runtime. El JDBC consume el nuevo contrato en la transacción existente. La promoción del SQL y Java compatibles requiere activación coordinada. [Evidencia R1](../security/audit-centralizado-p1.md#qa-p1-001-d01--resolución-y-verificación-r1).

**Estado vigente al 24/11/2026: DISEÑO FÍSICO P1 APROBADO.** CODEX-IMPL-P1-001 registra la aprobación del Líder Técnico de D1–D6, R1-01–07, OBS-EP09-011–025, Flyway A y DB-002-D01–D06 como conjunto. Aprueba la organización en seis migraciones, el modelo y controles físicos P1, roles separados, Audit en `audit_event`, la transición legada controlada y los servicios internos Java/JDBC de alta y corrección como diseño. La autorización de implementación de este corte se limita a P1.1 en ubicaciones de prueba e infraestructura temporal. [Manifiesto y evidencia P1.1](../refinamiento/CommerceCore_P1_1_Linea_Base_Verificacion.md).

CODEX-IMPL-P1-003 incorpora el cierre técnico favorable de P1.2 y la resolución de QA-P1-001 confirmados por el Líder Técnico. P1.3 añade el alta manual y la corrección tipadas mediante servicios internos de Catalog, con autorización vigente, bloqueo, CAS y Audit en una sola JTA. P1.4, la aceptación independiente, la activación definitiva, el tratamiento operativo de datos locales y los contratos P2/P3 mantienen gates propios. Los estados de revisión, bloqueo y autorización que siguen corresponden a cortes históricos. [Contrato y evidencia de P1.3](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md#p13--contrato-interno-de-tasas-tipadas).

> **CODEX-QA-P1-004-B.** P1.4 emitió dictamen condicionado. La evidencia independiente de la candidata es favorable. QA-P1-002 se reproduce con Java actual y esquema histórico, y se conserva el requisito de validar la promoción coordinada en Java 21. El diseño físico aprobado permanece vigente. La aceptación por el Líder Técnico y la activación conservan gates separados; P2–P5 quedan pospuestos. [Informe de QA](../refinamiento/CommerceCore_QA_P1_4_Verificacion_Independiente.md#codex-qa-p1-004-b--24112026).

> **Vigencia DB-002 (24/11/2026).** La [consolidación DB-002](#consolidación-db-002) incorpora OBS-EP09-020–025 y Flyway A. Las referencias anteriores a estrategia aditiva y alcance reducido de Audit quedan como antecedentes.

**Estado: PROPUESTO PARA REVISIÓN.** D1–D6 están aprobadas conceptualmente; el diseño físico, los contratos y el plan de migración requieren revisión final. Fecha documental: 22/11/2026. Fuente funcional: [EP09-001](../refinamiento/CommerceCore_Acta_Refinamiento_EP09_001.md); diseño físico propuesto: [EP09-003](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md).

**Actualización 23/11/2026:** D1–D6 y OBS-EP09-011–019 aprobadas. Diseño físico consolidado preparado para revisión final; implementación pendiente. Esta actualización no aprueba definitivamente el ADR ni autoriza P1–P5.

## Contexto y decisión

V7 conserva una tasa mutable por empresa, par y fecha, sin tipo, con hasta ocho decimales. La conversión existente puede usar fecha anterior. HU-020 y PT-05 exigen compra, venta y promedio independientes, fecha exacta y evidencia inmutable. Se aprueba D1, alternativa B: identidad diaria por tenant/fecha/par/tipo con revisión vigente controlada y revisiones inmutables. La alternativa A, adaptar la tabla mutable V7, se descarta como dirección por su complejidad para preservar una referencia histórica inequívoca y la convivencia de tipos; fue evaluada en [EP09-002](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_002.md). El esquema físico específico sigue propuesto.

- D2: V7 permanece sin clasificación ni redondeo. Tasas históricas de hasta ocho decimales se conservan; no se copian como tipadas ordinarias. Tasas tipadas iniciales se registran manualmente con autorización y máximo seis decimales.
- D3: contratos de tasa y conversión identifican tipo explícitamente; clientes sin tipo no reciben un default. Compatibilidad y transición requieren revisión.
- D4: identidad única por tenant/fecha/par/tipo. Copia con identidad de solicitud; reintento idéntico recupera resultado original; contenido distinto o escritura competidora no sobrescribe.
- D5: la zona IANA empresarial determina fecha del aviso de inicio de día; una fecha de operación explícita prevalece y fechas históricas no se reinterpretan. Manejo de zona ausente y mecanismo del aviso se diseñan antes de implementar.
- D6: toda nueva conversión conserva referencia de revisión y snapshot exacto con tenant, fechas, par, tipo, importe original/convertido, actor y correlación. Correcciones crean revisión y no alteran conversiones anteriores. Historia de costos no depende solo de fila mutable. G conserva separación de publicación; I aprovisiona permisos explícitos y auditables. G e I no forman parte de P1.

## Consecuencias y garantías a diseñar

Catalog es dueño de las estructuras propuestas bajo ADR-017; Tenant aporta zona y configuración mediante contratos, Identity autoriza por tenant y Audit conserva eventos. Claves compuestas y la pertenencia de revisión a identidad diaria impiden cruces de empresa o punteros a otra identidad; inserción inicial y cambios de puntero deben ser atómicos. El diseño debe evitar ciclos de FK que permitan filas incompletas confirmadas. Revisiones e historial de conversión se protegen frente a update/delete por aplicación y controles de base propuestos, sujetos a revisión.

Los índices tenant/par/tipo/fecha permiten consulta exacta e histórico anterior; unicidad y control optimista, junto con el bloqueo empresarial de Catalog y la revalidación previa/posterior, evitan sobrescrituras. Las cargas y retención requieren medición; particionamiento no se decide aquí. Toda escritura y auditoría relevante comparte transacción; la coordinación transversal hasta commit permanece en H/I.

La migración será aditiva desde la última versión existente; no modifica V7, no clasifica ni infiere IDs de costos históricos. Durante contingencia no debe habilitarse una aplicación anterior que convierta mediante tasa previa. La recuperación requiere detener conversiones inseguras, preservar datos confirmados, respaldar y reconciliar; no se promete reversión de datos sin pérdida.

Compras, ventas y contabilidad podrán consumir contratos explícitos y referencias inmutables después de su propio diseño, sin acceso directo a tablas internas ni implementación anticipada. Riesgos: despliegue mixto, zonas inválidas, duplicidad concurrente, integridad de referencias y privacidad. P1–P5 requieren autorización y gate independientes. Preguntas residuales: FK circular y primer puntero, política de acceso histórico, semántica de error y transición de clientes, visibilidad auditada y mecanismo de aviso. No se declara el ADR aprobado ni se han ejecutado pruebas.

## Resoluciones arquitectónicas posteriores

OBS-EP09-011 aprueba identidad y primera revisión atómicas con identificadores preasignados, puntero obligatorio y FK compuesta diferible comprobada al COMMIT; un fallo revierte ambas. OBS-012 exige procedencia tenant-scoped con identidad/revisión, fechas, tipo, par, valor, actor y auditoría; una FK garantiza identidad, mientras fecha anterior, par/tipo, valor y autorización requieren invariantes y validación transaccional. No se copia V7 sin tipo.

OBS-013 modifica posteriormente PT-03: nuevas tasas tipadas se normalizan en backend mediante HALF_UP a `NUMERIC(18,6)`; se informa el valor registrado. Valores históricos V7 de siete/ocho decimales permanecen intactos. La conversión monetaria sigue a dos decimales HALF_UP. Una tasa positiva que redondea a cero o excede el rango representable no satisface la restricción positiva/de rango y requiere manejo explícito en el contrato.

OBS-014 dispone revisiones confirmadas append-only: Java no expone update/delete, PostgreSQL las protege de operaciones ordinarias mediante privilegios y triggers apropiados; la corrección inserta revisión y mueve solo el puntero vigente con control optimista. Prohibida cascada que destruya evidencia. Alcance de roles de mantenimiento, propietario y migrador debe revisarse para no atribuir protección absoluta a un superusuario de base.

OBS-015 limita P1 a identidad, revisiones, FK, índices, primera revisión, inmutabilidad y migración; idempotencia corresponde a P2 e historia de conversiones a P3, salvo dependencia elevada a aprobación. OBS-016 exige retirar `onOrBefore` de la conversión: búsqueda exacta para operar y anterior solo para ofrecer copia. P1 no acredita PT-05; retiro definitivo tras migrar consumidores y verificar ausencia de uso en P2/P3.

OBS-017 exige contratos explícitos, sin escritura heredada no tipada; rutas/códigos/payloads son ilustrativos hasta revisión de P2/P3. OBS-018 fija aviso al ingresar al módulo operativo, sin scheduler inicial; zona inválida exige advertencia sin suponer Lima o servidor y no bloquea operaciones con fecha explícita y TC exacto válido ni funciones sin conversión. El aviso no crea filas vacías. OBS-019 establece precedencia: decisiones funcionales y modificaciones ratificadas, decisiones arquitectónicas aprobadas, ADR/diseños físicos aprobados, autorización por incremento, y documentación histórica como evidencia. Instrucciones antiguas del maestro no autorizan P1–P5.

Véase [diseño consolidado y matrices](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md). Las garantías anteriores se documentan para revisión final; no implican implementación ni aprobación física.

## Consolidación R1 — 24/11/2026

R1-01 a R1-07 fueron aprobadas conceptualmente por el Líder Técnico el 24/11/2026. Esta ratificación no aprueba el diseño físico final ni autoriza P1. El diccionario, las alternativas y sus límites se mantienen como propuesta en EP09-003.

| Decisión | Resolución conceptual | Alcance y estado |
|---|---|---|
| R1-01 | `current_revision_id` obligatorio; FK compuesta tenant/día/revisión, diferible inicialmente; identidad y primera revisión atómicas, sin punteros cruzados; conservar historia. | P1; detalle de constraints y validación PostgreSQL pendientes. |
| R1-02 | Procedencia compuesta tenant-scoped con día y revisión de origen; mismo tenant/par/tipo y fecha estrictamente anterior; copiar valor exacto; sin alterar copias por correcciones posteriores y sin copiar V7 sin tipo. | Integridad de referencia en P1; flujo de copia P2. |
| R1-03 | La revisión incluye dos campos nullable de procedencia, ambos presentes o ambos ausentes, y restricciones estructurales. | Solo estructura en P1; sin workflow, `copy_request`, idempotencia, endpoint de copia ni historia de conversiones. |
| R1-04 | CAS con `expectedVersion`; bloqueo Catalog cuando corresponda; revisión, puntero y auditoría en una transacción; CAS fallido revierte y no emite auditoría exitosa. | P1/P2 según operación. Orden de bloqueos debe validarse después; H/I siguen separados. |
| R1-05 | Separar runtime, migrador, propietario NOLOGIN preferente y administración de infraestructura; runtime no es dueño de historia ni modifica sus protecciones. Append-only combina privilegios y triggers complementarios. | Diseño de roles/triggers documentado en [catálogo PostgreSQL](../security/postgresql-roles-privilegios-triggers.md); no implementado ni garantía frente a owner/superuser. |
| R1-06 | Auditoría lógica incluye tenant, actor real, contexto de autorización, instante, IP, módulo, acción, entidad, revisiones, valores pertinentes, correlation ID y resultado. Falla de auditoría revierte negocio. | P1 registra solo lo necesario para alta/corrección de tasa; contrato general y ampliación de Audit requieren diseño por hitos. No ampliar globalmente `audit_event` en P1. |
| R1-07 | Alta duplicada no sobrescribe; corrección obsoleta conflictúa; copia repetida idéntica recupera resultado previa autorización vigente; clave reutilizada con contenido distinto conflictúa; destino ocupado no se sobrescribe; conversión exige tasa exacta. | Alta/corrección P2; idempotencia de copia P2; conversión P3. Códigos HTTP se contrastan antes de P2. |

Los nombres de constraint, rol, función y trigger del catálogo son identificadores documentales, no nombres físicos aprobados. `correlationId` correlaciona eventos y no sustituye una clave de idempotencia. Los eventos exitosos confirmados se distinguen de rechazos y errores técnicos. La IP requiere una política confiable de proxy; no se confía automáticamente en `X-Forwarded-For`. El diseño no declara garantías implementadas. ADR-019 permanece **PROPUESTO PARA REVISIÓN FÍSICA FINAL**; P1 no autorizado y estrategia Flyway pendiente.

## Consolidación DB-002

| Decisión aprobada | Consecuencia de diseño |
|---|---|
| OBS-EP09-020 | Roles técnicos y mínimo privilegio PostgreSQL entran en P1 con QA temporal. Los códigos RBAC y su asignación empresarial son controles separados. Sin ampliar TENANT_ADMIN. I conserva el aprovisionamiento definitivo. |
| OBS-EP09-021 · modificación expresa | P1 incluye implementación de Audit común, persistencia efectiva, protección de eventos, contexto y atomicidad. Se propone demostrarlo con alta y corrección internas en P1, reutilizadas por P2. No amplía permisos de lectura ni anticipa copia, idempotencia o historial de conversión. |
| OBS-EP09-022 | Tipos, nullabilidad y controles de `rate_day` y `rate_revision` en [EP09-003](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md#diseño-físico-p1--obs-ep09-022023). FK circular compuesta inicialmente diferible, tasa positiva sin NaN y HALF_UP antes del bind. |
| OBS-EP09-023 | Alta revisión 1 y versión 0. Corrección optimista consecutiva y auditada. Recuperar un valor histórico genera nueva revisión. Propuesta de controles complementarios a FK para impedir salto, retorno y extras confirmados. |
| OBS-EP09-024 | [Inventario estático integral](../security/postgresql-roles-privilegios-triggers.md#inventario-estático-de-v1v13), con revisión PG-T1–PG-T5, mecanismos de avance, guardas de revisiones y protección de Audit. |
| OBS-EP09-025 | `audit_event` es la única tabla general. Se conservan actor global y campos reutilizables. FechaHora `TIMESTAMPTZ`, IP `INET`, módulo de catálogo backend, contexto y resultado. Audit de éxito confirma junto al negocio o lo revierte. [Diseño centralizado](../security/audit-centralizado-p1.md). |

Flyway A aprueba la reconstrucción y consolidación como **dirección para la nueva línea base**. Es compatible con alternativa B de datos tipados de este ADR. Preservar V7 sin clasificar ni redondear y mantener los consumidores y snapshots legados hasta una transición aprobada. El [diseño de reconstrucción](../refinamiento/CommerceCore_Diseno_Reconstruccion_Flyway_DB_002.md) propone secuenciar por dependencias, acreditar equivalencia con V1–V13 y separar instalación nueva, reproducción histórica y traslado de datos locales. La confirmación del Líder Técnico sobre la ausencia de liberación no prueba el estado de una base ni autoriza eliminación de datos.

**Estado vigente.** ADR-019 pendiente de aprobación física final. Nueva línea base propuesta y ejecución de reconstrucción/P1 no autorizada. Las cuestiones físicas y operativas pendientes constan en la propuesta. G, H, I y las funcionalidades P2/P3 tienen sus propios gates.
