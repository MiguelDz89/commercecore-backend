# CODEX-DESIGN-EP09-002 — Diseño propuesto de precios y tipos de cambio

**Fecha:** 22/11/2026. **Estado:** propuesta para revisión del Líder Técnico; no autoriza implementación. Fuente funcional: [EP09-001](CommerceCore_Acta_Refinamiento_EP09_001.md), HU-020, definiciones 01–31 y PT-01–05. Conserva el cierre histórico de D/E/F y sus límites; pruebas anteriores no acreditan decisiones posteriores. Esta inspección no ejecutó pruebas ni accedió a una base.

> **Actualización posterior EP09-003:** D1–D6 aprueban conceptualmente alternativa B, preservación de V7 sin tipo de hasta ocho decimales, alta manual de nuevas tasas tipadas con hasta seis decimales y prohibición de copiar legado sin tipo como tasa tipada ordinaria. Fecha, idempotencia y evidencia de revisión se resuelven según [diseño EP09-003](CommerceCore_Diseno_Tecnico_EP09_003.md). Las opciones y preguntas de este documento son antecedentes; no vuelven a abrir esas decisiones. ADR, modelo físico, contratos y migración siguen propuestos para revisión. P1 no autorizado.

> **Actualización EP09-004:** OBS-011–019 están aprobadas. OBS-013 modifica PT-03: nuevas tasas tipadas se normalizan a seis decimales HALF_UP, sin modificar V7. OBS-011 fija FK compuesta diferible y primera revisión atómica; OBS-015 reserva idempotencia para P2 e historia de conversiones para P3. OBS-018 fija aviso al ingresar al módulo operativo. Este documento conserva alternativas y preguntas anteriores como antecedentes; prevalece el [diseño consolidado](CommerceCore_Diseno_Tecnico_EP09_003.md). Ningún hito está autorizado.

## Punto de partida y evidencia

- V5 define escalones y bandera de precio configurado; `PriceSchedule` ordena umbrales, usa `compareTo`, admite lista vacía, precios no crecientes y mínimo dos en escritura. `quote` devuelve precio unitario, no total. `money` rechaza NULL y más de dos decimales.
- V6 configura fraccionamiento y unidad; V11 mueve su configuración empresarial a Catalog. El servicio comprueba ambas habilitaciones bajo bloqueo. CC-PROC-001 y cambio excepcional de unidad siguen sujetos a controles aprobados.
- V7 guarda TC por tenant/par/fecha con `NUMERIC(18,8)`, sin tipo ni vínculo desde costo a `exchange_rate_id`; guarda importe, moneda, fecha operación, fecha y valor de tasa y actor. El CHECK admite `rate_date <= operation_date`. V8 introduce VARIABLE/VARIANT y restricciones por tenant; V9/V10 estado y publicación; V11–V13 configuración y permisos. No modificar V5–V13.
- `JdbcExchangeRateStore.onOrBefore` selecciona fecha anterior o igual y `put` actualiza la misma fila en conflicto. `ProductPriceAdministrationService.acquisition` la aplica a costo extranjero y conserva copia del valor, no ID; usa HALF_UP. `ExchangeRateAdministration.get` sí filtra por fecha exacta tras la búsqueda. El uso anterior en conversiones contradice PT-05.
- `CommercialMoney.validateRate` acepta hasta ocho decimales. `ProductPriceResource` acepta versión/costo/moneda/fecha sin tipo de tasa; su respuesta de adquisición no incluye ID ni tipo. `PurchaseExchangeRateResource` expone GET/PUT por moneda de origen y fecha sin tipo; PUT hace upsert. `QuoteResponse` devuelve cantidad y precio unitario, sin total/unidad/moneda. Cambios contractuales requieren revisión OpenAPI y compatibilidad.
- `PriceAuditRecorder` y `JdbcPriceAuditRecorder` registran snapshots; ventas/costos usan transacción, versión y bloqueo Catalog. Autorización y recurso se verifican antes del bloqueo y autorización después. La coordinación transversal de revocación/suspensión hasta commit sigue en H/I. OBS-003 exige proyección publicada separada en G; F no la acredita.
- V7 ya inserta PURCHASE_EXCHANGE_RATE_READ/UPDATE en catálogo de permisos. `CommercialProfile` es un enum histórico con perfiles comerciales; su existencia no acredita las cuatro plantillas funcionales, concesiones ni delegación de EP02-002. No conceder automáticamente por TENANT_ADMIN ni recrear permisos duplicados.

## Alternativas de evolución del esquema

Ambas opciones requieren nueva migración, sin editar V7 ni clasificar automáticamente históricos. La selección requiere aprobación arquitectónica.

| Factor | A · Adaptar tabla existente | B · Registro compatible con versiones inmutables |
|---|---|---|
| Estructura | Ampliar `purchase_exchange_rate` con tipo nullable para legado y metadatos de procedencia; revisar constraint antigua de unicidad. Para nuevas tasas imponer tipo/precisión y asegurar snapshots inmutables en conversiones. | Mantener V7 histórica y agregar estructura de tasas tipadas/versionadas y clave de vigencia; cada corrección genera versión inmutable y la clave tenant/par/fecha/tipo apunta a la vigente. Legado queda sin tipo. |
| Integridad e índices | Índice único parcial para filas tipadas por tenant/par/fecha/tipo; reglas separadas para legado y claves compuestas tenant. La tabla mutable exige impedir que ID por sí solo represente valor aplicado cuando se corrige. | Índice único sobre clave vigente, FK tenant a versión exacta y restricciones de coherencia. Mayor aislamiento del histórico y valor aplicado, con más entidades y reglas de vigencia. |
| Concurrencia | Bloqueo empresarial existente más unicidad; copia `INSERT` condicional, nunca upsert sobre destino; corrección debe coordinar versión. | Igual bloqueo y unicidad; actualizar puntero de vigencia con control optimista y conservar versión previa. Dos copias colisionan en clave vigente; reintento idempotente solo con misma solicitud y resultado. |
| Compatibilidad | Menos tablas pero alterar unicidad rompe supuesto de consumidores V7; las filas sin tipo no deben satisfacer consulta tipada. | Permite lectura histórica separada; coexistencia requiere adaptador explícito y evitar dos fuentes vigentes. Clientes antiguos sin tipo no deben convertirse silenciosamente. |
| Rollback operativo | Revertir aplicación solo si despliegue previo puede leer esquema expandido sin escribir datos incompatibles; restaurar constraints antiguas puede fallar con tres tipos. Requiere plan de recuperación y reconciliación. | Retorno a versión anterior puede ocultar tasas tipadas y reactivar lógica PT-05 anterior; no es seguro aceptar conversiones antiguas. Deshabilitar escrituras de conversión durante contingencia, respaldar y reconciliar. No borrar tasas ni conversión confirmadas. |

**Decisión posterior D1/D2:** B queda aprobada conceptualmente. V7 sin tipo se conserva íntegra, incluso con ocho decimales; no se copia como tasa tipada ordinaria ni se clasifica automáticamente. Nuevas tasas tipadas se registran manualmente, hasta seis decimales. El diseño físico y ADR requieren revisión; no existe autorización de implementación.

## Conversión y evidencia inmutable

Propuesta conceptual: una conversión autorizada registra `tenantId`, producto, versión comercial, `rateRevisionId` y/o ID de registro seleccionado, fecha de operación, fecha de tasa, tipo, par y monedas, valor exacto aplicado, importe original, importe convertido, actor, instante y correlación de auditoría. La FK incluye tenant y apunta a una revisión inmutable; snapshot de valor/par/tipo/fechas evita reinterpretación. Contratos, auditoría y restricciones deben comprobar que instantánea y revisión coinciden. Para costo en moneda comercial, ID/tipo/tasa son ausentes y no se realiza conversión.

V7 no guarda ID en costos históricos. No reconstruir vínculos por par/fecha/valor como hechos: las tasas fueron mutables y pudieron cambiar, por lo que una coincidencia actual no demuestra qué fila/revisión se aplicó. Preservar exactamente los snapshots y etiquetar vínculo/tipo desconocido; cualquier asociación histórica solo tras evidencia verificable y decisión explícita. La corrección de una tasa crea nueva revisión o snapshot equivalente sin recalcular costos anteriores.

En una sola transacción: validar estructura, autenticación, permisos y pertenencia antes del bloqueo; adquirir bloqueo Catalog, revalidar, leer configuración y versión, localizar la tasa exacta de operación y tipo bajo la estrategia aprobada, calcular con BigDecimal/HALF_UP, escritura optimista y auditoría. Error o fallo de auditoría revierte todo. No debilitar QA-E-001 ni inventar coordinación H/I.

## PT-05 — flujo propuesto y zona horaria

1. Fecha de operación explícita para costo extranjero; si se ofrecen fechas por defecto, usar zona empresarial configurada solo donde contrato y reglas lo permitan, sin reemplazar fecha elegida. La zona empresarial gobierna advertencia de inicio de día, no reinterpreta fechas históricas. Validar zona y comportamiento en medianoche/DST; mecanismo/persistencia y fallback de zona requieren aprobación.
2. Consulta autorizada y tenant-scoped de tasa vigente exacta para fecha/par/tipo. Si falta, rechazar conversión con error sanitizado y ofrecer consulta del último registro estrictamente anterior del mismo tenant/par/tipo. Legado sin tipo no se ofrece como tipado sin evidencia.
3. La persona autorizada decide. NO no escribe; registro manual puede crear tasa de fecha y permitir reintento. SÍ solicita copia de un origen identificado y revisión/valor esperado: bajo bloqueo y unicidad, crear destino con mismo valor exacto, fechas, actor y referencia a origen; no alterar origen, saltar días intermedios ni sobrescribir destino existente. Distintos intentos concurrentes no deben sustituir valor; semántica de idempotencia, clave y respuesta de conflicto a aprobar.
4. Ante tasa corregida o destino creado entre consulta y confirmación, rechazar o responder idempotentemente según identidad de solicitud y datos idénticos; nunca hacer upsert destructivo. La conversión selecciona ID/revisión vigente exacta de fecha, tipo y par. Consultas y operaciones sin conversión no se bloquean.

## Contratos propuestos, no implementados

La ruta actual `/api/v1/tenants/{tenantId}/exchange-rates/{sourceCurrency}/{date}` no lleva tipo y su PUT reemplaza; el diseño debe versionar o acordar evolución. Propuesta sujeta a revisión: GET de tasa exacta y GET de último anterior con `source`, `target`, `date`, `type`; POST de registro manual con tipo, fecha y valor; POST de copia con `sourceRateRevisionId`, fecha destino e identificador de idempotencia. Respuesta incluye ID/revisión, par, fecha, tipo, valor y procedencia autorizada. La corrección usa versión esperada; no se expone información de otro tenant.

Propuesta de `PUT .../products/{id}/prices/cost`: preservar versión y ampliar solicitud extranjera con tipo explícito y referencia/revisión de tasa de fecha; respuesta autorizada incluye evidencia exacta. Costos en moneda local no requieren tipo ni tasa. Acordar si referencia se exige o se resuelve por clave y cómo clientes heredados migran; no inferir compra por defecto. Definir códigos Problem Details y desafíos consistentes con API vigente; no fijar status de nuevos conflictos sin aprobación. Contrato de quote debe incorporar total, unidad y moneda sin exponer costos, manteniendo compatibilidad o versión. OpenAPI debe describir seis decimales para nuevas tasas y precisión histórica sin reducción.

## Matriz requisito → componente → diferencia → propuesta → riesgo → prueba prevista

| Requisito | Existente y diferencia | Propuesta y riesgo | Prueba futura |
|---|---|---|---|
| 01–04, 28 | V5/PriceSchedule; quote solo unitario, no total; nullable lista no se escribe vía `SaleRequest` | contrato explícito NULL/cero y cálculo total HALF_UP; riesgo incompatibilidad de clientes | NULL/cero, importe inválido, total/redondeo y OpenAPI |
| 05–12 | PriceSchedule valida orden y mínimo; store actual reemplaza escalones | retiro de lista y escalones en una transacción con auditoría/historia; riesgo pérdida de histórico | equivalencia 5/5.000, precios iguales/crecientes, rollback de retiro y variantes |
| 13–17 | V6/V11, CatalogSettingsQuery y CC-PROC-001 | mantener doble habilitación/bloqueo; revisar historial de unidad; riesgo carrera configuración/escalones | cuatro combinaciones, decimales, unidad con historial y ambos órdenes de bloqueo |
| 18–23/PT-01–05 | V7, `onOrBefore`, `Acquisition`, upsert y ocho decimales | tasas tipadas versionadas, búsqueda exacta, copia auditada y snapshot; riesgo legado sin tipo, precisión y despliegue incompatible | migración y exactitud histórica, fechas/tipos/tenant, copia simultánea, corrección y rollback |
| 24–26/PT-04 | permisos de V5/V7, `CommercialProfile` y servicios | RBAC explícito, margen derivado/versionado y DTO por permiso; riesgo exposición o grants implícitos | cuatro plantillas, delegación/revocación, márgenes negativos/NULL/cero y ausencia de campos privados |
| 27 | V10/F guarda indicadores, sin evidencia de snapshot público independiente | coordinar con G/OBS-003; costo/escalones privados no generan publicación; riesgo fuga o publicación automática | editar precio sin alterar versión pública; republicación con permiso; costos privados |
| 29–30 | audit recorder, Catalog lock, versión optimista | evidencia inmutable de tasa, auditoría y escritura en transacción; riesgo corrección concurrente o rollback parcial | conflicto versión, corrección TC, fallo auditoría y rollback completo |

## Verificación futura y migración conservadora

- Base temporal vacía: Flyway V1 hasta la nueva migración, restricciones, índices, servicios y OpenAPI; sin editar migraciones aplicadas.
- Actualización temporal desde V13: tasas sin tipo, valores de ocho decimales, fechas anteriores, conversiones con snapshots e IDs sin inferencia; comparar valores exactos antes/después, conservar auditorías y permisos. Probar datos que exceden seis decimales, sin clasificar ni redondear.
- Competencia entre copia/copia, copia/registro manual, corrección/conversión, configuración/lote y cambios simultáneos del producto con transacciones independientes, sincronización observable y timeouts. Una tasa vigente por clave, rollback integral y auditoría correlacionada.
- PostgreSQL y Keycloak temporales: tokens autorizados y denegados, cuatro plantillas solo tras aprovisionamiento autorizado, aislamiento, revocación y ausencia de campos privados. Fallo inducido de auditoría debe revertir tasa/costo. Ninguna prueba aquí fue ejecutada.
- Contratos HTTP/OpenAPI: clientes antiguos sin tipo, rutas, payloads, exactitud decimal y errores; pruebas de instalación y actualización, smoke del plan de contingencia sin habilitar conversiones inseguras. Regresión integral posterior permanece pendiente.

## Plan por hitos propuestos y Definition of Ready

Cada hito requiere autorización independiente del Líder Técnico antes de ejecutarse; responsable propuesto: backend, con QA independiente cuando corresponda. Pruebas focalizadas y `git diff --check`, evidencias y gate sin omisiones imprevistas son obligatorios.

| Hito | Dependencias | Entrega, criterios y punto de control |
|---|---|---|
| P1 · esquema conservador | Aprobación de alternativa, legado 8 decimales, integridad y plan de despliegue | Nueva migración, sin grants; instalación y V13→nuevo conservan valores/snapshots; pruebas de unicidad y rollback operativo documentado. Gate antes de P2. |
| P2 · tasas tipadas y PT-05 | P1 y decisiones de contratos/idempotencia/zona | Registro, consulta y copia explícita auditada, fecha exacta y concurrencia; pruebas con PostgreSQL temporal. Gate antes de P3. |
| P3 · conversión e historial | P2 y decisión de referencia inmutable/compatibilidad | Costo selecciona tipo y tasa exacta, persiste ID/snapshot, rollback y no recalcula históricos; REST/OpenAPI y Keycloak temporal. Gate antes de P4. |
| P4 · resto HU-020 | Decisiones sobre historial lista/escalones, margen, unidad y dependencia de G | Verificar y completar brechas autorizadas con pruebas focalizadas, privacidad y contratos; publicación independiente coordinada con G, no anticipar G. Gate antes de QA. |
| P5 · QA y cierre | P1–P4 autorizados y completados, dependencias resueltas | Matriz por requisito, concurrencia, aislamiento, migración, auditoría y compatibilidad; registrar pruebas, riesgos y aceptación independiente pendiente. |

**DoR actual: EN REVISIÓN, no listo para implementación.** D1–D6 están aprobadas conceptualmente; diseño físico, contratos y migración quedan para revisión según EP09-003. Los hitos no están autorizados automáticamente.

## Decisiones solicitadas al Líder Técnico

1. Revisar la aplicación física de B, índices tenant, integridad referencial, migración y despliegue/rollback sin restaurar lógica insegura. D1 ya seleccionó B.
2. Revisar preservación exacta de histórico V7 de siete/ocho decimales; D2 ya impide copiar legado sin tipo como tasa tipada ordinaria y aprueba alta manual tipada de hasta seis decimales.
3. Aprobar compatibilidad y evolución de API antigua sin tipo, versión de contratos y comportamiento de clientes. No aplicar tipo por defecto.
4. Aprobar clave y semántica de idempotencia en copias concurrentes, correcciones y referencias de origen/revisión, y códigos HTTP.
5. Aprobar zona empresarial para advertencia de inicio de día, fallback y operación con fecha proporcionada; mecanismo de disparo pendiente, sin asumir reloj del servidor.
6. Definir vínculo y consulta de evidencia histórica sin ID, y protección del acceso a auditoría de costos y márgenes.
7. Resolver dependencia de G/OBS-003 y representación del precio publicado; coordinar H/I para revocaciones y aprovisionamiento explícito. Confirmar alcance de margen versionable y retiro histórico de escalones.

No se han creado migraciones, modificado permisos ni implementado estas propuestas.
