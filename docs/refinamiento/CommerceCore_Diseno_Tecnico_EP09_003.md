# CODEX-DOC-EP09-003 — Diseño técnico para revisión

> **P1 aprobado físicamente por CODEX-IMPL-P1-001.** P1.1 verificó la candidata y el Líder Técnico confirmó el cierre técnico favorable de P1.2 con QA-P1-001 resuelta. CODEX-IMPL-P1-003 autoriza exclusivamente los [servicios internos de alta y corrección](#p13--contrato-interno-de-tasas-tipadas). P1.4, los contratos P2/P3, la activación coordinada y la importación legada mantienen gates propios. Las referencias posteriores a aprobación física o cierre P1.2 pendientes pertenecen a cortes históricos. [Evidencia de P1.1](CommerceCore_P1_1_Linea_Base_Verificacion.md).

> **Vigencia DB-002.** Para la secuencia Flyway y el alcance P1 prevalece [la consolidación al final del documento](#consolidación-db-002--obs-ep09-020025). Los cortes EP09-003–005 conservan el rastro de las propuestas aditivas y del alcance anterior de Audit.

**Estado: DOCUMENTACIÓN CONSOLIDADA PARA REVISIÓN ARQUITECTÓNICA FINAL. P1 NO AUTORIZADO. D1–D6 y OBS-EP09-011–019 aprobadas; diseño físico pendiente de aprobación final.** Fecha 22/11/2026. [Acta funcional](CommerceCore_Acta_Refinamiento_EP09_001.md): 31/31 y PT-01–05 aprobadas. D1–D6 aprobadas conceptualmente; [ADR-019](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md), diseño físico, migración y contratos propuestos requieren aprobación final. No se han ejecutado pruebas ni bases de datos.

## Modelo físico propuesto — pendiente de aprobación

Los nombres, tipos, restricciones y relaciones de esta sección son **propuestas**, no DDL aprobado. Catalog mantiene titularidad, según ADR-017/018. No se modifica V7.

| Entidad/campo propuesto | Restricciones e intención |
|---|---|
| `rate_day`: `tenant_id`, `rate_day_id`, `rate_date`, `source_currency`, `target_currency`, `rate_type`, `current_revision_id`, `version` | PK `(tenant_id, rate_day_id)`; FK tenant; UNIQUE `(tenant_id, rate_date, source_currency, target_currency, rate_type)`; monedas distintas; tipo compra/venta/promedio explícito; versión optimista. |
| `rate_revision`: `tenant_id`, `rate_day_id`, `revision_id`, `revision_number`, `value`, `actor_id`, `created_at`, `source_revision_id` | PK `(tenant_id, rate_day_id, revision_id)`; FK `(tenant_id, rate_day_id)` a identidad; UNIQUE `(tenant_id, rate_day_id, revision_number)`; valor positivo `NUMERIC(18,6)` normalizado previamente en backend con HALF_UP según OBS-013; actor autorizado. Sin UPDATE/DELETE de valor ni procedencia tras confirmar. |
| Puntero vigente | FK compuesta `(tenant_id, rate_day_id, current_revision_id)` a revisión: impide apuntar a otra empresa o identidad. No permitir identidad confirmada sin revisión vigente; estrategia de inicialización abajo. |
| Procedencia | Una copia guarda FK tenant-scoped a revisión tipada de origen y fechas/valor exacto; restricciones y validación verifican mismo tenant, par/tipo y fecha de origen anterior. Legado V7 sin tipo nunca es origen tipado ordinario. |
| `copy_request` — P2 | UNIQUE por tenant y clave de idempotencia; hash canónico del contenido no secreto y referencia al resultado. Repetición idéntica devuelve resultado original, incluso si luego cambia la revisión vigente. Contenido distinto con misma clave produce conflicto. Preservar identidad de actor y ámbito de autorización; retención y formato de clave pendientes de revisión. No crear esta estructura en P1 sin dependencia demostrada y aprobación previa. |
| `cost_conversion_history` — P3 | Identidad propia y FK compuesta tenant/día/revisión exacta; producto tenant-scoped, versión, fecha operación y tasa, par/tipo, valor exacto aplicado, moneda/importe origen, convertido, actor, instante y correlación. Snapshot inmutable y auditoría transaccional. La historia no se limita a la fila mutable `product`. No crear esta estructura en P1 sin dependencia demostrada y aprobación previa. |

```mermaid
erDiagram
 TENANT ||--o{ RATE_DAY : posee
 RATE_DAY ||--|{ RATE_REVISION : contiene
 RATE_DAY ||--|| RATE_REVISION : revision_vigente
 RATE_REVISION ||--o{ COST_CONVERSION_HISTORY : aplicada
 RATE_REVISION o|--o{ RATE_REVISION : origen_copia
 RATE_DAY ||--o{ COPY_REQUEST : destino
```

El diagrama es conceptual: las FK contienen tenant y la revisión vigente contiene también la identidad diaria. Propuesta de inicialización: FK diferible dentro de una transacción, insertar identidad con ID de revisión preasignado, insertar primera revisión y validar ambas referencias al commit. OBS-011 aprueba IDs preasignados, puntero obligatorio y FK compuesta diferible validada al COMMIT. El DDL concreto requiere revisión final y pruebas; una transacción fallida no debe dejar identidad sin revisión, una revisión huérfana o puntero cruzado. No se presupone que una FK simple baste para imponer existencia total.

Índices propuestos: unicidad de identidad para consulta exacta; `(tenant_id, source_currency, target_currency, rate_type, rate_date DESC)` para último anterior tipado; PK/FK de revisión para lectura y puntero; índice de historia por tenant/producto/fecha y referencia a revisión; clave única de idempotencia por tenant. El impacto en escritura y cardinalidad debe medirse. No indexar ni usar como tipadas las tasas V7 históricas sin clasificación.

## PT-05 y concurrencia

```mermaid
flowchart TD
 A[Operación autorizada con fecha, par y tipo] --> B{Existe tasa tipada exacta}
 B -- Sí --> C[Seleccionar revisión vigente y guardar snapshot con costo y auditoría]
 B -- No --> D[Rechazar conversión e informar ausencia]
 D --> E[Consultar último anterior tipado del mismo tenant, par y tipo]
 E --> F{Usuario autorizado acepta copia}
 F -- No --> G[No escribir; registro manual opcional y reintento]
 F -- Sí --> H[Confirmar origen, fecha destino y clave de solicitud]
 H --> I{Destino o solicitud existente}
 I -- Reintento idéntico --> J[Devolver resultado original sin sobrescribir]
 I -- Contenido distinto o competidor --> K[Conflicto sin sobrescribir]
 I -- Ausente --> L[Crear identidad, revisión y procedencia en transacción auditada]
 L --> M[Reintentar operación con fecha exacta]
```

El aviso de inicio de día usa zona IANA válida de la empresa. La fecha explícita de operación prevalece; ni servidor ni cambio de zona reinterpretan historias. El aviso se verifica al ingresar al módulo operativo, sin scheduler inicial. Si la zona falta o es inválida se advierte para regularización, sin asumir Lima ni zona del servidor; no se bloquean operaciones con fecha explícita y tasa exacta válida ni funciones sin conversión, y el aviso no crea filas vacías. Probar medianoche y cambios de horario IANA.

Antes y después del bloqueo empresarial existente se verifica autorización, cuenta, estado empresarial y pertenencia; se mantienen constraints tenant. Una conversión lee la revisión válida exacta bajo la misma transacción, persiste snapshot, versión de producto y auditoría. Corrección inserta revisión y mueve puntero con versión esperada, sin mutar revisión previa. Dos copias distintas hacia la misma identidad no sobrescriben; un reintento de la misma solicitud devuelve su resultado almacenado aun si la tasa fue corregida luego. Una escritura manual o corrección concurrente debe producir resultado serializable sin conversión silenciosa a otra tasa. El detalle de aislamiento, versión esperada y mensajes requiere aprobación. H/I conservan la coordinación transversal hasta commit.

## Migración futura conservadora

Última versión observada en el árbol: V13; la migración futura será aditiva desde la última disponible en el momento de implementarla, sin reservar número. Instalar desde cero con toda la secuencia histórica y actualizar una copia temporal desde el esquema vigente. Conservar V7 y sus valores de siete/ocho decimales, actores, IDs y auditorías sin clasificación, truncamiento ni redondeo. No inferir `rateRevisionId` en costos anteriores: V7 es mutable y la coincidencia por valor/fecha no prueba identidad; conservar snapshots anteriores y marcar origen/tipo como desconocido donde corresponda, sin inventar actor.

Nuevas tasas tipadas iniciales se registran manualmente por usuario autorizado, máximo seis decimales. V7 sin tipo no se copia a tasas tipadas ordinarias. Se habilitan P2 y P3 solo después de migración y controles de integridad, compatibilidad, autorización independiente y gate de pruebas; P3 exige P2 y selección explícita de revisión. No introducir dos fuentes vigentes para una misma operación.

Transición propuesta para despliegue: detener o aislar conversiones extranjeras incompatibles mientras convivan aplicaciones; instalar esquema aditivo, verificar integridad y activar consumidores nuevos con tipo. Los clientes antiguos sin tipo reciben error de incompatibilidad acordado, nunca tipo por defecto. Despliegue fallido: mantener conversión insegura bloqueada, preservar y respaldar escrituras confirmadas y auditorías, restaurar aplicación compatible solo tras verificar que no puede reutilizar tasa anterior; reconciliar o restaurar bajo procedimiento aprobado. No prometer rollback destructivo de datos nuevos ni modificar V7. Verificar instalación, actualización, siete/ocho decimales, ausencia de clasificación y preservación de valores con PostgreSQL temporal cuando P1 sea autorizado.

## Contratos API ilustrativos — propuesta pendiente de aprobación

Las rutas, códigos y cuerpos son ejemplos técnicos, no OpenAPI vigente. Todas las operaciones requieren autenticación, contexto tenant, permiso efectivo y Problem Details sanitizado. El par y tipo son explícitos; no se hereda tipo por defecto. Lectura de tasas requiere PURCHASE_EXCHANGE_RATE_READ y escritura/copia/corrección PURCHASE_EXCHANGE_RATE_UPDATE, además de validaciones empresariales vigentes.

| Operación propuesta | Solicitud y respuesta ilustrativa |
|---|---|
| Registro manual | `POST /tenants/{tenantId}/exchange-rates` con `{"date":"2026-11-25","source":"USD","target":"PEN","type":"BUY","rate":"3.500000"}`; devuelve identidad y revisión. Los tipos funcionales son BUY, SELL y AVERAGE; la representación decimal y ruta se revisan en el contrato. |
| Consulta exacta | GET con fecha, par y tipo; devuelve identidad, revisión vigente y valor. Si no existe, error acordado sin exponer otro tenant. |
| Último anterior | GET con fecha, par y tipo; devuelve revisión tipada anterior y fecha de origen o ausencia. V7 sin tipo no se presenta como una tasa tipada. |
| Copia | POST con `sourceRevisionId`, `destinationDate` y clave de idempotencia; devuelve ID/revisión destino y procedencia. Un reintento idéntico recupera resultado; cambio de cuerpo con misma clave o destino ocupado por otra solicitud produce conflicto. |
| Corrección | POST de nueva revisión con versión esperada y valor; conserva revisiones y conversiones previas. |
| Costo extranjero | Solicitud existente ampliada o versionada con fecha explícita, par, tipo y `rateRevisionId`; se valida que revisión vigente coincide con fecha de operación y tenant/par/tipo. Respuesta autorizada puede mostrar snapshot y correlación. La exigencia de revisión explícita frente a resolución por clave requiere decisión. |
| Conversión sin TC | Respuesta Problem Details con título y mensaje sanitizados, correlación y código propuesto `EXCHANGE_RATE_NOT_REGISTERED`; el código HTTP exacto se aprueba con contrato. NO de copia no crea registro. |
| Historia de conversión | GET autorizado por tenant/producto o referencia; lectura restringida de costo/auditoría según permisos aprobados, sin exponer a otros tenants. Paginación y permisos combinados requieren revisión. |

Las rutas vigentes y clientes sin tipo se inventarían y migran con versionado/negociación aprobada; no se infiere BUY. No se cambian DTO ni OpenAPI en esta tarea.

## Trazabilidad individual — matriz canónica de diseño

Abreviaturas: C Catalog, T Tenant, I Identity, A Audit; G catálogo público. «Hist.» denota evidencia anterior a las nuevas reglas; no acredita cumplimiento actual. P1–P5 son hitos propuestos, no autorizados. Las pruebas son previstas, no ejecutadas. Cada fila está documentada; implementación actual de la regla completa queda por verificar salvo evidencia parcial indicada.

| Requisito | Regla aprobada | Documento canónico | Componente | Evidencia y brecha | Solución documental / hito | Prueba prevista | Estado implementación | Estado aprobación |
|---|---|---|---|---|---|---|---|---|
| 01 | Precio por vendible, VARIABLE sin precio | EP09-001 | C | V8 restricción parcial | Conservar independencia / P4 | Cuatro tipos y precio propio | Parcial | Aprobado funcionalmente |
| 02 | NULL diferente de cero | EP09-001 | C/G | bandera V5; escritura lista NULL por verificar | Retiro explícito y proyección / P4 | NULL, cero y cotización | Pendiente | Aprobado funcionalmente |
| 03 | Precio final con impuestos | EP09-001 | C/G | Contrato comercial, cálculo fiscal no acreditado | Mantener precio final / P4 | Muestra sin cálculo IGV | Por verificar | Aprobado funcionalmente |
| 04 | Dos decimales HALF_UP | EP09-001 | C | PriceSchedule/HALF_UP parcial | Validar entradas/resultados / P4 | Precisión, negativos, redondeo | Parcial | Aprobado funcionalmente |
| 05 | Cero o múltiples escalones | EP09-001 | C | PriceSchedule lista vacía | Sin máximo comercial / P4 | Vacía y múltiples | Parcial | Aprobado funcionalmente |
| 06 | Mayor umbral a todas unidades | EP09-001 | C | PriceSchedule selecciona unitario | Total y contrato / P4 | Frontera y total | Parcial | Aprobado funcionalmente |
| 07 | Mínimo dos, fracción doble | EP09-001 | C/T | validateNewTiers y settings | Preservar / P4 | 2 y fracción habilitada | Parcial | Aprobado funcionalmente |
| 08 | Precios no crecientes, iguales válidos | EP09-001 | C | PriceSchedule compara | Preservar / P4 | Igual válido; incremento rechazado | Parcial | Aprobado funcionalmente |
| 09 | Umbrales numéricamente únicos | EP09-001 | C | compareTo | Preservar / P4 | 5/5.000 duplicado | Parcial | Aprobado funcionalmente |
| 10 | Total puede bajar | EP09-001 | C | selección de umbral | No compensar / P4 | Salto que reduce total | Por verificar | Aprobado funcionalmente |
| 11 | Sin lista, retirar escalones atómicamente | EP09-001 | C/A | SaleRequest sin retiro explícito | Transacción con historia / P4 | Fallo auditoría revierte | Pendiente | Aprobado funcionalmente |
| 12 | Escalones por SKU | EP09-001 | C | V8 y pruebas históricas de variantes | Aislar cotización / P4 | Hermanas sin acumulación | Parcial | Aprobado funcionalmente |
| 13 | Doble habilitación | EP09-001 | C/T | V11 y servicio | Mantener bloqueo / P4 | Cuatro combinaciones | Parcial | Aprobado funcionalmente |
| 14 | Cantidades >0 y ≤3 decimales | EP09-001 | C | PriceSchedule | No redondear / P4 | Precisión y escala | Parcial | Aprobado funcionalmente |
| 15 | Precios por unidad base | EP09-001 | C | campo unidad V6 | Sin conversión automática / P4 | Cotización por unidad | Por verificar | Aprobado funcionalmente |
| 16 | CC-PROC-001 | EP09-001 | C/T/A | procedimiento documental, flujo excepcional pendiente | Coordinar control / P4 | Acta, impacto y rollback | Pendiente | Aprobado funcionalmente |
| 17 | Cambio unidad sin historia o excepción | EP09-001 | C/A | validaciones históricas | Contrastar historia y excepción / P4 | Rechazo con historia | Por verificar | Aprobado funcionalmente |
| 18 | Una moneda, PEN default | EP09-001 | T/C | V7 y onboarding históricos | Conservar / P4 | Alta y aislamiento | Parcial | Aprobado funcionalmente |
| 19 | Cambio moneda excepcional | EP09-001 | T/C/A | control ordinario histórico | Procedimiento excepcional / P4 | Sin reinterpretación | Pendiente | Aprobado funcionalmente |
| 20 | Costo extranjero y evidencia | EP09-001 | C/A | V7 snapshot sin revisión | Referencia y snapshot / P3 | Moneda local y extranjera | Parcial | Aprobado funcionalmente |
| 21 | Tres tipos y selección | EP09-001 | C/I | V7 sin tipo, 8 decimales | D1/D2, seis nuevos / P1–P3 | Tres tipos independientes | Pendiente | Aprobado funcionalmente |
| 22 | TC fecha exacta | EP09-001 | C | onOrBefore contradice PT-05 | Consulta exacta / P2–P3 | Anterior no aplicada | Pendiente | Aprobado funcionalmente |
| 23 | Historia exacta e inmutable | EP09-001 | C/A | V7 snapshot sin ID | Historia por revisión / P1/P3 | Corregir TC no cambia costo | Parcial | Aprobado funcionalmente |
| 24 | Margen backend versionado | EP09-001 | C/I | No evidenciado | Fórmula/versión y permisos / P4 | Positivo, negativo, NULL/cero | Pendiente | Aprobado funcionalmente |
| 25 | Permisos independientes y matriz | EP09-001 | I/C | V7 registra nombres; templates no acreditadas | Asignación explícita / P4 | Roles, revocación y tenant | Parcial | Aprobado funcionalmente |
| 26 | Privacidad backend | EP09-001 | C/I/G | Contratos separados costo, cobertura completa no acreditada | DTO autorizados / P4–P5 | Sin datos privados en superficies | Por verificar | Aprobado funcionalmente |
| 27 | Precio editable separado del público | EP09-001 | C/G | F indicadores, sin proyección OBS-003 | Coordinación G / P4–P5 | Editar sin publicar | Pendiente G | Aprobado funcionalmente |
| 28 | Cotización informativa | EP09-001 | C | unitario sin total en respuesta | Total/unidad/moneda / P4 | NULL, cero, redondeo | Parcial | Aprobado funcionalmente |
| 29 | Auditoría con contexto | EP09-001 | A/C | recorder existente | Evidencia y privacidad / P3–P5 | Actor, antes/después, rollback | Parcial | Aprobado funcionalmente |
| 30 | Optimismo y atomicidad | EP09-001 | C/A | versión/bloqueo Catalog | Extender a revisiones / P2–P5 | Carreras y fallo auditoría | Parcial | Aprobado funcionalmente |
| 31 | Capacidades futuras sin alertas en registro | EP09-001 | G/futuro | DIF existentes y backlog | Mantener fuera MVP / P5 | No venta ni alerta por precio cero | Pendiente futuro | Aprobado funcionalmente |
| PT-01 | Tres tasas independientes | EP09-001 | C | V7 sin tipo | Identidad diaria tipada / P1–P2 | Unicidad por tipo | Pendiente | Aprobado funcionalmente |
| PT-02 | Selección explícita | EP09-001 | C | solicitud costo sin tipo | Tipo y revisión / P3 | Sin default | Pendiente | Aprobado funcionalmente |
| PT-03 | 3 frontend, 6 nuevos backend, legado exacto | EP09-001 | C/frontend | V7 ocho decimales | Separar legado y entradas / P1–P3 | 7/8 históricos intactos | Pendiente | Aprobado funcionalmente |
| PT-04 | Matriz explícita | EP09-001 | I | permisos V7; grants no acreditados | Aprovisionamiento I / P4–P5 | Sin grant implícito | Pendiente I | Aprobado funcionalmente |
| PT-05 | Fecha exacta y copia autorizada | EP09-001 | C/A/T | búsqueda anterior directa | Flujo D1–D6 / P1–P3 | SÍ/NO, concurrencia, fecha | Pendiente | Aprobado funcionalmente |
| D1 | Identidad diaria y revisión inmutable | ADR-019 / EP09-003 | C | V7 mutable | Modelo B / P1 | FK vigente y corrección | Documentado | Aprobado arquitectónicamente |
| D2 | V7 sin tipo ni redondeo | ADR-019 / EP09-003 | C/A | legado ocho decimales | Preservar; alta manual tipada / P1 | Migración exacta | Documentado | Aprobado arquitectónicamente |
| D3 | Contrato con tipo explícito | ADR-019 / EP09-003 | C/API | ruta previa sin tipo | Versionar y transición / P2–P3 | Cliente legado rechazado sin default | Documentado | Aprobado arquitectónicamente |
| D4 | Idempotencia por solicitud | ADR-019 / EP09-003 | C/A | upsert actual | Registro idempotencia / P1–P2 | Reintento y conflicto simultáneo | Documentado | Aprobado arquitectónicamente |
| D5 | Zona IANA y fecha explícita | ADR-019 / EP09-003 | T/C | timeZone usado en costos locales | Aviso y validación / P2 | Medianoche, zona inválida, fecha histórica | Documentado | Aprobado arquitectónicamente |
| D6 | Snapshot y revisión, historia y G/I | ADR-019 / EP09-003 | C/A/G/I | producto mutable sin ID | Historia append-only y dependencias / P1–P5 | Corrección, historial y privacidad | Documentado | Aprobado arquitectónicamente |

## P1–P5 y puertas de autorización

P1: solo identidad diaria, revisiones, FK, índices, unicidad, primera revisión, inmutabilidad y migración aditiva; sin estructuras de idempotencia ni historia de conversiones y sin grants ni uso productivo; criterios: instalación vacía y actualización histórica con datos exactos, integridad tenant y recuperación documentada. P2: registro manual tipado, consultas exactas y anterior, correcciones, copia, estructuras de idempotencia y aviso al ingresar al módulo; criterios: fecha exacta, permisos, idempotencia y concurrencia. P3: conversiones, estructuras de historia inmutable con revisión/snapshot y auditoría atómica; criterios: historia inmutable y compatibilidad API. P4: brechas restantes de precios, privacidad y margen dentro del alcance autorizado, coordinando G e I sin implementarlos en P1. P5: QA integrado focalizado, trazabilidad y riesgos, aceptación independiente separada. Cada etapa requiere aprobación expresa, pruebas temporales PostgreSQL/Keycloak, cero fallos/omisiones imprevistas y gate independiente; no se inicia ninguna aquí. Regresión integral permanece pendiente.

## Definition of Ready documental para P1

| Criterio | Estado |
|---|---|
| 31 definiciones, PT-01–05, D1–D6 | Documentadas y referenciadas; aprobadas funcional/conceptualmente según acta y solicitud. |
| ADR, modelo, claves e integridad | Propuestos para revisión; no aprobados físicamente. |
| Conservación V7 y migración/recuperación | Especificadas como propuesta; deben validarse en base temporal tras autorización. |
| Concurrencia y compatibilidad API | Riesgos y propuestas documentados; diseño detallado por aprobar. |
| Pruebas, G/I y matriz completa | Planificados y trazados; sin pruebas ejecutadas. G e I fuera de P1. |
| Contradicciones documentales | Histórico V7 diferenciado de PT-05; revisar inventario, contratos y excepciones antes de aprobar P1. |
| Cuestiones residuales | validación física de FK circular y prueba de identidad completa; permisos y forma de consulta histórica; regularización de zona ausente; contrato de correcciones y transición de clientes; semántica de conflicto y despliegue mixto. |

**DoR: EN REVISIÓN; no aprobado automáticamente. P1 no autorizado.** Solicitar revisión del Líder Técnico del ADR, diseño físico, migración, contratos y gates antes de cualquier implementación.

## Consolidación arquitectónica EP09-004 — D1–D6 y OBS-EP09-011–019

**Estado:** decisiones aprobadas; propuesta física preparada para revisión final, no implementación. Precedencia: decisiones funcionales y modificaciones ratificadas → decisiones arquitectónicas aprobadas → ADR/diseños físicos aprobados → autorización expresa por hito → documentación histórica como evidencia. Las instrucciones históricas de implementación integral del maestro no autorizan P1–P5.

### Especificación física ilustrativa, sin DDL ejecutable

La siguiente especificación es **propuesta pendiente de aprobación física**. `rate_day` contiene `tenant_id`, ID preasignado, `rate_date` DATE, moneda origen/destino ISO, `rate_type` restringido a BUY/SELL/AVERAGE, `current_revision_id` NOT NULL y `version`; PK tenant/ID y UNIQUE tenant/fecha/par/tipo. `rate_revision` contiene tenant, ID diario, ID preasignado, secuencia, valor `NUMERIC(18,6)` positivo, actor, fecha y procedencia opcional; PK o UNIQUE que permita FK compuesta `(tenant_id, rate_day_id, revision_id)`, FK de revisión a identidad y secuencia única por identidad. Monedas deben ser válidas y diferentes; las restricciones de dominio exactas se revisan antes de implementación.

Primera revisión: preasignar IDs de identidad y revisión; iniciar transacción, insertar identidad con puntero obligatorio a ese ID, insertar revisión enlazada y auditar. La FK del puntero `(tenant_id, rate_day_id, current_revision_id)` a revisión debe ser **DEFERRABLE INITIALLY DEFERRED** o diferida explícitamente de forma equivalente; la FK de revisión a identidad debe permitir el orden elegido. La validación al COMMIT demuestra que el puntero corresponde al mismo tenant y día. Un error de inserción, FK o auditoría revierte ambas filas y nunca confirma una identidad sin revisión. Se exige documentar y probar el detalle final de constraints; no se generan archivos SQL.

Corrección: con versión esperada, insertar nueva revisión append-only y actualizar solo puntero vigente y versión de identidad en la misma transacción; el valor previo, su procedencia y las conversiones previas permanecen intactos. No admitir UPDATE/DELETE ordinarios de revisiones: Java no ofrece esas operaciones y PostgreSQL usa privilegios y triggers apropiados, sin ON DELETE CASCADE destructivo. Revisar rol propietario/migrador y procedimiento excepcional; un superusuario de base no se considera limitado por privilegios ordinarios.

Procedencia de copia: FK compuesta tenant/origen-identidad/origen-revisión asegura existencia y mismo tenant; columnas/snapshot conservan fecha origen, fecha destino, par, tipo, valor, actor y correlación auditada. FK por sí sola no asegura fecha estrictamente anterior, igualdad de par/tipo/valor ni vigencia del origen: validar bajo transacción, bloqueo y/o restricciones adecuadas sin admitir empresa ajena, par/tipo distinto, fecha igual o posterior ni V7 sin tipo. La corrección posterior del origen no cambia la revisión copiada. Índice de consulta exacta por tenant/fecha/par/tipo y otro por tenant/par/tipo/`rate_date DESC` sirven búsqueda exacta y oferta anterior; FK e índices de revisión/puntero garantizan pertenencia y búsqueda. La clave de idempotencia y tabla de solicitudes se diseñan e implementan en P2; historia de conversiones y sus índices en P3, salvo dependencia demostrada elevada a aprobación.

Normalización aprobada OBS-013: backend usa `RoundingMode.HALF_UP` a seis decimales antes de persistir nueva tasa positiva y API informa el valor efectivamente registrado: 3.1234564 → 3.123456; 3.1234565 → 3.123457; 3.1234568 → 3.123457. Se verifica positividad y rango **después** de normalizar, por ejemplo, una tasa positiva que resulta cero no se persiste como tasa positiva. Se define el error técnico en revisión de contrato, sin pedir confirmación adicional de usuario. Importe convertido a dos decimales HALF_UP. V7 `NUMERIC(18,8)` no se redondea ni modifica.

```mermaid
sequenceDiagram
 participant U as Usuario autorizado
 participant C as Catalog
 participant DB as PostgreSQL
 participant A as Auditoría
 U->>C: Alta tipada con fecha, par y tipo
 C->>DB: Transacción: IDs preasignados, bloqueo, revalidación
 C->>DB: Identidad con puntero obligatorio y primera revisión
 C->>A: Registrar operación en la transacción
 DB-->>C: COMMIT valida FK diferible; fallo revierte todo
 U->>C: Corrección con versión esperada
 C->>DB: Insertar revisión inmutable y mover puntero/versionar
 DB-->>C: Commit atómico o rollback por conflicto
```

Consulta exacta utiliza `rate_date`, tenant, par y BUY/SELL/AVERAGE para conversión; última fecha estrictamente anterior se consulta solo para ofrecer copia explícita. Copia, corrección o alta compiten por la identidad; unicidad y control optimista evitan sobrescritura. El reintento con misma identidad de solicitud y contenido devuelve resultado original; clave con contenido distinto o escritura competidora produce conflicto. Se valida autorización antes y después del bloqueo. Toda caída o fallo de auditoría revierte la operación. `JdbcExchangeRateStore.onOrBefore` se retira del uso operativo de conversión y se elimina solo tras migrar todos sus consumidores y verificar ausencia de uso. **P1 no acredita PT-05**; el retiro funcional se verifica en P2/P3 antes de habilitar nuevas conversiones comerciales.

En despliegue mixto no se habilita aplicación anterior que siga escribiendo tasas no tipadas o convirtiendo con tasa anterior cuando esté activo el nuevo flujo comercial. P1 es aditivo y no certifica PT-05. La activación de P2/P3 exige gates propios, transición de clientes y bloqueo de escrituras inseguras. Conservación V7 incluye valores siete/ocho decimales, snapshots, actores, identificadores, fechas, auditoría y grants. En esta inspección la última migración es V13; no se reserva V14.

### Matriz OBS-EP09-011–019

Cada fila está aprobada arquitectónicamente y documentada; implementación y prueba están pendientes. Documento canónico funcional: EP09-001 con modificación OBS-013; resolución arquitectónica: ADR-019 y este diseño. La evidencia describe código existente por inspección, no verificación técnica de la nueva regla.

| ID | Regla aprobada | Documento | Componente | Evidencia técnica existente | Brecha | Solución documental | Hito | Prueba prevista | Implementación | Aprobación |
|---|---|---|---|---|---|---|---|---|---|---|
| OBS-EP09-011 | Primera revisión atómica, FK diferible | ADR-019 / aquí | Catalog/BD | V7 fila única mutable | Falta identidad/revisión y FK | IDs preasignados, puntero obligatorio al commit | P1 | Fallar inserción/commit y verificar rollback | Pendiente | Arquitectónica aprobada |
| OBS-EP09-012 | Procedencia exacta tenant-scoped | ADR-019 / aquí | Catalog/Audit | V7 sin referencia de copia | Falta origen/revisión verificable | FK compuesta más validaciones de par, tipo, fecha y valor | P1 estructura; P2 flujo | Intentos ajenos, tipo/par/fecha inválidos | Pendiente | Arquitectónica aprobada |
| OBS-EP09-013 | Nuevas tasas NUMERIC(18,6), HALF_UP | EP09-001 / ADR-019 | Catalog/API | CommercialMoney admite 8 decimales | Falta normalizar nuevas tipadas | HALF_UP previo, informar valor, V7 intacta | P1 esquema; P2 servicio | Ejemplos 3.1234564/5/8, cero y overflow | Pendiente | Modificación PT-03 aprobada |
| OBS-EP09-014 | Revisiones append-only | ADR-019 / aquí | Catalog/BD | JdbcExchangeRateStore hace upsert mutable | Sin revisiones inmutables | Insertar revisión, puntero optimista, privilegios y triggers | P1 | UPDATE/DELETE ordinarios y rollback | Pendiente | Arquitectónica aprobada |
| OBS-EP09-015 | Separación P1/P2/P3 | ADR-019 / aquí | Catalog/Audit | Componentes V7 monolíticos | Idempotencia/historia nuevas no existen | P1 esquema; P2 idempotencia; P3 conversión/historia | P1–P3 | Verificar alcance por gate | Pendiente | Arquitectónica aprobada |
| OBS-EP09-016 | Retirar uso operativo onOrBefore | ADR-019 / aquí | Catalog | Acquisition usa onOrBefore | Usa tasa anterior | Exacta para conversión; anterior solo oferta; retirar método tras migrar consumidores | P2/P3 | No existe uso operativo tras migración y rechazar anterior | Pendiente | Arquitectónica aprobada |
| OBS-EP09-017 | Contratos con tipo y sin escritura heredada alternativa | ADR-019 / aquí | API/Identity | Resource GET/PUT no tipado | Omisión de tipo y upsert | Contratos explícitos; transición y Problem Details | P2/P3 | Cliente antiguo, aislamiento, RBAC, OpenAPI | Pendiente | Arquitectónica aprobada |
| OBS-EP09-018 | Aviso al ingresar módulo, zona IANA | ADR-019 / aquí | Tenant/Catalog/UI | Servicio usa zona para costo local | Aviso y zona inválida no acreditados | Advertir/regularizar sin default ni bloquear fecha válida | P2 | Medianoche/DST, zona inválida, sin filas vacías | Pendiente | Arquitectónica aprobada |
| OBS-EP09-019 | Precedencia y autorización por hito | ADR-019 / aquí | Documentación/gobierno | Maestro conserva mandato histórico | Riesgo de interpretación automática | Precedencia explícita y gate independiente | Documental/P1–P5 | Revisión documental y evidencia de autorización | Documentado; ejecución pendiente | Arquitectónica aprobada |

### Inventario preliminar de componentes, sin verificación dinámica

Refrescar antes de cada hito. La clasificación indica acción de análisis, no autorización de cambios.

| Archivo / símbolo | Función y requisito | Evidencia y brecha | Clasificación / hito |
|---|---|---|---|
| `src/main/resources/db/migration/V5__product_pricing.sql`, V6, V7, V8, V9–V13 | Precios, unidades, TC, variantes, estado y permisos; 01–30 | V7 `NUMERIC(18,8)` y clave sin tipo; V10 flags, no snapshots públicos | Reutilizar como historia, nueva migración aditiva / P1 |
| `JdbcExchangeRateStore.onOrBefore/put` | Consulta anterior y upsert por día; PT-05 | `rate_date<=?` y escritura mutable son incompatibles con conversión exacta/inmutabilidad | Modificar y retirar método tras migrar consumidores / P2–P3 |
| `ExchangeRateAdministration.get/put` | GET filtra fecha exacta; PUT autoriza, bloquea y audita | Sin tipo/revisión e idempotencia; conserva esquema viejo | Reutilizar patrón de autorización y modificar contrato / P2 |
| `ProductPriceAdministrationService.acquisition/updateCost` | Conversión HALF_UP, versión y auditoría | `onOrBefore`; snapshot sin ID/tipo | Modificar tras P2 / P3 |
| `PurchaseExchangeRateResource` y `ProductPriceResource` | GET/PUT de tasa; precios/costo/quote | Rutas no tipadas; costo sin revisión; quote unitario | Modificar/versionar con transición / P2–P4 |
| `CommercialMoney.validateRate` y `PriceSchedule` | Moneda/tasa; escalones y cantidades | V7 acepta ocho decimales; nueva tasa exige normalización; reglas existentes parciales | Reutilizar y modificar validaciones solo tras autorización / P2/P4 |
| `JdbcProductPriceStore.updateCost`, `ProductPriceStore.Acquisition` | Escribe costo mutable y snapshot parcial | No guarda ID de revisión ni historia completa append-only | Modificar/agregar historia de conversión / P3 |
| `PriceAuditRecorder`, `JdbcPriceAuditRecorder` | Snapshots de precios/costos/tasas | Deben vincular revisión, procedencia y proteger permisos | Reutilizar/extender contrato / P2–P3 |
| `ProductPricingV5MigrationTest`, `PriceScheduleTest` | Migraciones y validaciones históricas | Cobertura anterior no prueba diseño ni PT-05 | Reutilizar evidencia histórica; agregar pruebas focalizadas autorizadas / P1–P5 |
| `OidcPlatformAuthorizationTest`, `CatalogLockAuthorizationTest`, `ProductStatusAdministrationPersistenceTest` | HTTP/OIDC, autorización/bloqueo y concurrencia | No acreditan contratos tipados, copia idempotente o nueva historia | Reutilizar fixtures y contrastar sin repetir innecesariamente / P2–P5 |

### Definition of Ready formal de P1

| Control | Resultado documental / gate |
|---|---|
| Modelo físico, FK diferibles, procedencia, tipos e índices | Especificados como propuesta; revisión física y validación de restricciones de procedencia pendientes. |
| `NUMERIC(18,6)` y HALF_UP | Decisión aprobada, ejemplos y validación posterior a redondeo documentados; implementación y pruebas pendientes. |
| Append-only y preservación V7 | Java/DB, privilegios, triggers, ausencia de cascada y conservación exacta descritos; revisar roles propietarios y migrador. |
| Compatibilidad, despliegue y recuperación | Riesgo de aplicación mixta, bloqueo de escritura/conversión insegura y recuperación sin pérdida descritos; plan operativo concreto requiere aprobación. |
| Pruebas previstas | Instalación limpia, actualización histórica con siete/ocho decimales, datos/actores/IDs/auditoría/grants, integridad y primer commit, aislamiento tenant, concurrencia, rollback, inmutabilidad, precisión, aplicación antigua y rechazo de conversión sin TC diario previstos. Este último se verifica en P2/P3; P1 por sí solo no lo acredita. |
| Dependencias y autorizaciones | P2 idempotencia y aviso; P3 historia y conversión; G/H/I fuera de P1. Cada hito tiene autorización/gate independiente. |
| Contradicciones | PT-03 original conservado como antecedente y modificado por OBS-013; `rate_date` sustituye nomenclatura ambigua; mandato histórico del maestro no autoriza ejecución. |
| Revisión final | Líder Técnico debe aprobar ADR, constraints concretas, verificación de integridad al COMMIT, protección de roles privilegiados, migración/recuperación y alcance antes de P1. |

## CODEX-DOC-EP09-005 — decisiones R1 y consolidación física

**Aprobación conceptual:** R1-01–R1-07, Líder Técnico, 24/11/2026. **Estado:** diseño físico propuesto para revisión; ADR-019 pendiente de aprobación física final; estrategia Flyway pendiente; P1 no autorizado. No se ejecutaron pruebas ni se modificó el esquema.

### Diccionario físico consolidado propuesto

Los nombres y tipos siguientes describen el contrato de diseño, no DDL final. Todos los campos tenant-scoped deben participar en claves/relaciones donde corresponda. El detalle de monedas, actor y timestamps queda sujeto a revisión física; no crear nombres físicos finales por inferencia.

| Objeto/columna propuesta | Tipo / nullabilidad / default | Claves y controles propuestos | Hito / observación |
|---|---|---|---|
| `rate_day.tenant_id`, `rate_day_id` | UUID, NOT NULL | PK `(tenant_id, rate_day_id)`; FK tenant | P1. Identificadores preasignados soportan inserción atómica inicial. |
| `rate_day.rate_date` | DATE, NOT NULL | Parte de UNIQUE `(tenant_id, rate_date, source_currency, target_currency, rate_type)` | P1. Fecha de tasa, distinta de `operation_date`. |
| `rate_day.source_currency`, `target_currency` | Código de moneda, NOT NULL | Diferentes; validación de código aprobado pendiente | P1. No inventar catálogo o longitud final. |
| `rate_day.rate_type` | Tipo explícito, NOT NULL | Solo BUY/SELL/AVERAGE | P1. Sin default. |
| `rate_day.current_revision_id` | UUID, NOT NULL, sin default | FK compuesta `(tenant_id, rate_day_id, current_revision_id)` a revisión, `DEFERRABLE INITIALLY DEFERRED` | R1-01/P1. Garantiza que una identidad confirmada apunta a revisión propia si el destino único existe. |
| `rate_day.version` | BIGINT, NOT NULL, default inicial propuesto 0 | CHECK positivo/no negativo por acordar; CAS `expectedVersion` | R1-04/P1–P2. Debe precisarse si representa última revisión o versión de identidad. |
| `rate_revision.tenant_id`, `rate_day_id`, `revision_id` | UUID, NOT NULL | PK compuesta; FK `(tenant_id, rate_day_id)` hacia identidad; clave única objetivo de la FK vigente | P1. Prohíbe revisión huérfana o de otro tenant/día. |
| `rate_revision.revision_number` | BIGINT, NOT NULL | UNIQUE `(tenant_id, rate_day_id, revision_number)`; mayor que cero | P1. Secuencia por identidad; generación concurrente serializada. |
| `rate_revision.value` | NUMERIC(18,6), NOT NULL | CHECK valor > 0; rechazar NaN/infinito conforme semántica PostgreSQL validada | P1/P2. Normalización backend HALF_UP antes de guardar; validar también resultado redondeado positivo y dentro de rango. |
| `rate_revision.actor_id`, `created_at` | UUID y TIMESTAMPTZ, NOT NULL | Referencia global a user_account si compatible con actores de plataforma; timestamp de servidor confiable | P1. No exigir artificialmente membresía tenant. |
| `rate_revision.source_rate_day_id`, `source_revision_id` | UUID nullable ambos | Ambos ausentes o ambos presentes; FK compuesta tenant-scoped a revisión origen | R1-02/03; columnas y constraint estructural P1, solo flujo de copia P2. |
| Procedencia adicional | tenant de origen y fechas/par/tipo/valor copiado, según snapshot aprobado | Misma identidad de origen verificable; reglas tenant/par/tipo y fecha anterior en transacción | P2. Revisar redundancia respecto de FK y snapshots; revisión posterior no altera copia. |

**Integridad:** PK/FK compuestas evitan cruces de tenant/día. La unicidad de identidad diaria evita duplicados. La FK diferible permite insertar identidad con ID de primera revisión preasignado y luego la revisión en una transacción; al COMMIT ambas direcciones deben ser válidas. La FK no impone por sí sola reglas semánticas de origen como fecha estrictamente anterior, tipo/par iguales ni autorización. No usar cascadas que eliminen evidencia. La primera revisión, puntero y auditoría requerida confirman o revierten juntos.

### Alternativa de puntero vigente

| Alternativa | Garantía y costo | Estado |
|---|---|---|
| FK circular compuesta diferible en `rate_day` y `rate_revision` | Con `current_revision_id NOT NULL`, FK diferible hacia la clave única `(tenant_id, rate_day_id, revision_id)` y FK inmediata de revisión a día: al COMMIT no se confirma identidad sin revisión, revisión huérfana ni puntero a otro día/tenant. Requiere insertar IDs preasignados y probar constraints/orden. | R1-01 aprobada conceptualmente; solución preferida para aprobación física, no aprobada definitivamente ni implementada. |
| Tabla separada de puntero vigente | Puede restringir cardinalidad y pertenencia con FK compuesta, pero no asegura por sí sola que cada identidad tenga fila puntero. Necesita constraint diferible/trigger inverso o ciclo equivalente, con mantenimiento, bloqueo e índices adicionales. | Alternativa evaluada; no seleccionada físicamente. |

Dos creaciones simultáneas de una identidad compiten en UNIQUE; no hacer upsert silencioso. Correcciones usan CAS y bloqueo apropiado: un ganador incrementa puntero/versión y crea revisión; el perdedor revierte sin auditoría exitosa. Conversión contra corrección debe leer una revisión vigente coherente bajo transacción y guardar el snapshot en P3. Copias concurrentes y reintentos corresponden a P2; la idempotencia es distinta de correlation ID. Fallo de auditoría produce rollback de negocio dentro del alcance de la transacción.

### Decisiones R1-01–R1-07 y pruebas previstas

| ID | Resolución aprobada conceptualmente | Control/destino | Prueba futura (no ejecutada) | Estado |
|---|---|---|---|---|
| R1-01 | FK compuesta diferible; puntero NOT NULL; alta de día y primera revisión atómica. | `rate_day` / `rate_revision`, P1 | Crear, confirmar, fallar inserción de revisión y fallo de commit; probar puntero cruzado tenant/día. | P1 no implementado/verificado. |
| R1-02 | Procedencia exacta, tenant-scoped; mismo par/tipo, fecha origen menor y valor exacto; no copiar V7 sin tipo. | FK estructural P1, validaciones/copia P2 | Origen cruzado, fecha igual/futura, par/tipo distintos, corrección posterior sin mutar copia. | P1/P2 pendiente. |
| R1-03 | Campos nullable de procedencia con ambos-null o ambos-presentes. | `rate_revision`, P1 | Cada combinación de nullabilidad; origen válido y FK inválida. | P1 pendiente. |
| R1-04 | CAS expectedVersion; bloqueo Catalog; revisión/puntero/auditoría atómicos; CAS fallido rollback. | P1/P2; H/I fuera | Dos correcciones simultáneas, CAS obsoleto, fallo auditoría, análisis de orden de bloqueos. | Pendiente. |
| R1-05 | Separación runtime/migrador/owner NOLOGIN/admin; runtime no modifica protecciones; append-only con grants y triggers complementarios. | Controles de roles, objetos y catálogo de triggers; P1 y Audit por separado | Matriz efectiva de grants/herencia/SET ROLE, UPDATE/DELETE/TRUNCATE, DDL y bypass de trigger. | Diseño pendiente de revisión; no implementado. |
| R1-06 | Auditoría lógica incorpora tenant, actor, contexto, instante, IP, módulo, acción, entidad, revisiones, valores pertinentes, correlation y resultado; fallo revierte. | P1 tasas; Audit transversal requiere alcance propio | Atomicidad por fallo, propagación de correlation; tests IP proxy confiable, ausencia IP, secretos excluidos, rechazo vs éxito. | Contrato lógico aprobado; ampliación física pendiente. |
| R1-07 | Duplicado manual no sobrescribe; corrección obsoleta conflictúa; copia idéntica idempotente tras revalidar autorización; clave con payload distinto conflictúa; destino ocupado no sobrescribe; tasa exacta para conversión. | P2 copia/HTTP; P3 conversión | Reintento igual, misma clave/distinto contenido, destino ocupado, revocación previa al reintento, ausencia de tasa exacta. | Concepto aprobado; códigos definitivos pendientes. |

### Auditoría y límites

El contrato lógico de R1-06 no implica nuevas columnas globales en `audit_event`. P1 solo necesita el evento transaccional para altas/correcciones tipadas con los atributos necesarios; ampliar Audit, sus superficies de lectura, retención/archivado y recuperación requiere evaluación independiente. No forzar actor a `tenant_membership`: preservar referencia global a usuario y distinguir actor de plataforma de autorización empresarial.

Instante se propone como `TIMESTAMPTZ`, IP como `INET`, módulo como identificador controlado por backend y correlation ID propagado. Son propuestas técnicas. Resolver IP considerando proxy explícitamente confiable y configuración Cloudflare; no tomar `X-Forwarded-For` sin cadena de confianza, validación y política de salto. Si IP no está disponible, representar ausencia según contrato, nunca fabricar un valor. No registrar tokens ni secretos en snapshots. Separar auditoría de éxito confirmado de rechazos/errores técnicos; correlation ID no es idempotency key.

La secuencia de roles/funciones/triggers, privilegios heredados, `SET ROLE`, `search_path`, seguridad de funciones y límites de bypass está en [catálogo PostgreSQL propuesto](../security/postgresql-roles-privilegios-triggers.md). Ese documento no crea roles ni concede grants. Los triggers no protegen ante propietario/superusuario con capacidad de cambiar esquema o deshabilitarlos; se requiere separación y control operativo. No se amplía Audit, H o I en P1. `copy_request` es P2; `cost_conversion_history` P3.

### Estado final del hito documental

R1-01–R1-07 registradas con fecha 24/11/2026 y estado **APROBADO CONCEPTUALMENTE**. Los nombres y constraints siguen **DISEÑO FÍSICO PROPUESTO**. Implementación, migración y pruebas están **PENDIENTES**. ADR-019 requiere aprobación física final; estrategia Flyway pendiente; P1 no autorizado. No se repiten resultados de AUDIT-DB-001/R1 ni se atribuye verificación ejecutada a los escenarios previstos.

**DoR no aprobado automáticamente. P1–P5 no autorizados.** No se ejecutaron pruebas ni se modificó código en EP09-004.

## Consolidación DB-002 — OBS-EP09-020–025

Flyway A es la dirección aprobada para una nueva línea base de todo CommerceCore. Sustituye la estrategia aditiva que figura en los cortes anteriores. Se conserva D2 y la alternativa B de ADR-019 para el modelo de tasas. La [propuesta Flyway](CommerceCore_Diseno_Reconstruccion_Flyway_DB_002.md) define la transición y comparación. Persistencia real, protección histórica y contexto de [Audit centralizado](../security/audit-centralizado-p1.md) forman parte de P1. La línea base y el diseño físico requieren revisión final.

### Diseño físico P1 — OBS-EP09-022/023

Tipos y nullabilidad de OBS-022. Salvo `version`, se propone ausencia de defaults en P1, con IDs preasignados e instante explícito del backend. Constraints e índices se detallan como propuesta para aprobación física.

| Tabla | Columna | Tipo | Null / default | Clave o control |
|---|---|---|---|---|
| `rate_day` | `tenant_id` | UUID | NOT NULL | PK compuesta, FK a tenant |
| `rate_day` | `rate_day_id` | UUID | NOT NULL | PK compuesta con tenant |
| `rate_day` | `rate_date` | DATE | NOT NULL | Identidad de tasa. `operation_date` corresponde a la operación comercial |
| `rate_day` | `source_currency` | CHAR(3) | NOT NULL | Código válido, distinto del destino |
| `rate_day` | `target_currency` | CHAR(3) | NOT NULL | Código válido, distinto del origen |
| `rate_day` | `rate_type` | VARCHAR(10) | NOT NULL | CHECK BUY/SELL/AVERAGE, tipo explícito |
| `rate_day` | `current_revision_id` | UUID | NOT NULL | FK `(tenant_id, rate_day_id, current_revision_id)` a revisión, `DEFERRABLE INITIALLY DEFERRED` |
| `rate_day` | `version` | BIGINT | NOT NULL, DEFAULT 0 | CHECK no negativa, CAS `expectedVersion` |
| `rate_revision` | `tenant_id` | UUID | NOT NULL | PK compuesta, FK a día con su identificador |
| `rate_revision` | `rate_day_id` | UUID | NOT NULL | PK compuesta, FK inmediata `(tenant_id, rate_day_id)` |
| `rate_revision` | `revision_id` | UUID | NOT NULL | PK `(tenant_id, rate_day_id, revision_id)` |
| `rate_revision` | `revision_number` | BIGINT | NOT NULL | CHECK positivo y UNIQUE `(tenant_id, rate_day_id, revision_number)` |
| `rate_revision` | `value` | NUMERIC(18,6) | NOT NULL | CHECK positivo y exclusión explícita de NaN. HALF_UP antes del bind JDBC |
| `rate_revision` | `actor_id` | UUID | NOT NULL | FK global a `user_account`, sin membresía ficticia |
| `rate_revision` | `created_at` | TIMESTAMPTZ | NOT NULL | Instante confiable |
| `rate_revision` | `source_rate_day_id` | UUID | NULL permitido | Ambos campos de procedencia presentes o ambos ausentes |
| `rate_revision` | `source_revision_id` | UUID | NULL permitido | FK `(tenant_id, source_rate_day_id, source_revision_id)` a PK de revisión, con `MATCH SIMPLE` y CHECK de pareja |

UNIQUE propuesta por `(tenant_id, source_currency, target_currency, rate_type, rate_date)` cubre identidad diaria, consulta exacta y recorrido hacia atrás por fecha con los primeros campos fijos. Evita otro índice idéntico para P2. PK/FK de día y revisiones comparten prefijos útiles. Evaluar índice parcial por procedencia no nula si su navegación o comprobación referencial lo justifica. Sin cascadas destructivas. Para monedas, CHECK de formato en PostgreSQL y validación por catálogo monetario de backend, cuyo alcance definitivo se aprueba antes de P1. Normalizar con `BigDecimal` y validar signo y rango tras redondear. `NUMERIC(18,6)` admite hasta 12 dígitos enteros y ajusta escala en persistencia. La exclusión de `NaN` es necesaria además de `> 0`. [Tipos numéricos PostgreSQL](https://www.postgresql.org/docs/18/datatype-numeric.html).

La procedencia se valida estructuralmente en P1. Las altas manuales y correcciones de P1 propuestas dejan ambos campos ausentes. P2 registra copia en la primera revisión del destino, resuelve exactamente la revisión origen, valida tenant/par/tipo y fecha estrictamente anterior, y conserva su valor. No se añade discriminador físico de revisión en P1 sin aprobación. Las acciones de Audit distinguen alta, corrección y futura copia. Los valores y referencias V7 quedan preservados sin clasificación, reducción de escala ni vínculos retrospectivos.

### Avance monotónico e integridad al COMMIT

Invariante de partida propuesta: revisión 1 y `version=0`. Cada corrección inserta exactamente la revisión siguiente, incrementa `version` una unidad y cambia el puntero a esa revisión. La revisión vigente tiene número `version + 1`. Restaurar el valor `3.500000` al pasar de revisión 3 a 4 conserva revisiones 1–3 y deja `version=3`. Los nombres de mecanismos propuestos se trazan en el [catálogo PostgreSQL](../security/postgresql-roles-privilegios-triggers.md).

1. **Alta.** Preasignar IDs. Insertar identidad versión 0 apuntando a la revisión 1, insertar revisión y persistir el evento dentro de la misma transacción. Un trigger de INSERT de día comprueba versión inicial. La verificación diferida de alta comprueba que el puntero original apunta a revisión 1, incluso si se movió posteriormente dentro de la transacción. La FK diferible comprueba la referencia vigente final.
2. **Corrección.** Obtener bloqueo transaccional de Catalog cuando corresponda, revalidar autorización y adquirir la fila de día antes de insertar. Validar `expectedVersion`, insertar el siguiente número, mover el puntero por CAS y comprobar que se actualizó una fila. La guarda inmediata de UPDATE impide alteración de identidad, exige incremento exacto de versión y puntero nuevo y comprueba números de revisión anterior y nueva. La FK comprueba pertenencia tenant/día. Persistir Audit y confirmar. CAS fallido, overflow, error de Audit o fallo de constraint revierten todo.
3. **Revisión sin transición.** Un constraint trigger diferible por INSERT de revisión valida al cierre que el día alcanzó como mínimo la versión correspondiente a la revisión insertada. La unicidad por número, la base en revisión 1 y cada paso inmediato consecutivo implican que ninguna revisión nueva puede quedar confirmada como salto o revisión futura sin transición. Este chequeo permite varias transiciones válidas y auditadas en una transacción sin exigir que cada revisión intermedia termine vigente. Verificar concurrencia bajo los aislamientos del proyecto y cambios explícitos de diferimiento. Usar checks de fila para rangos y FK para existencia, sin replicar su lógica en otro trigger.

Los bloqueos de aplicación ordenan la operación autorizada y los controles PostgreSQL protegen la secuencia ante DML ordinario. La auditoría transaccional la hace el servicio, por lo que no debe concederse acceso SQL de negocio a usuarios humanos ni presumir que el trigger acredita contexto o RBAC. Revisar permisos efectivos, rutas alternativas y orden Catalog → fila de día → Audit, en particular las dependencias Identity/Catalog, antes de aprobar. H/I conservan la coordinación transversal. Considerar una única operación SQL encapsulada como alternativa física si se requiere impedir que el runtime escriba sin la ruta de negocio. Requiere nueva aprobación de privilegios y revisión de seguridad.

### Alcance y puertas P1–P5

| Hito | Alcance vigente y gate previsto |
|---|---|
| P1 | Línea base propuesta, modelo de tasa e integridad, roles/controles PostgreSQL, Audit común con persistencia real, contexto y guardas. Propuesta de alta/corrección internas para demostrar monotonicidad, atomicidad y rollback. Requiere aprobación física, plan de transición y autorización de ejecución. |
| P2 | Reutilizar capacidades internas aprobadas. REST, gestión funcional tipada, consultas, corrección, copia autorizada, `copy_request`, idempotencia y aviso por zona IANA. Revisar códigos de conflicto y compatibilidad antes de habilitar. |
| P3 | Costos extranjeros con fecha/tipo exactos, `cost_conversion_history`, referencia/snapshot de revisión y Audit en la misma transacción. Retirar uso operativo de tasa anterior y verificar PT-05 al concluir gates P2/P3. |
| P4 | Brechas restantes de HU-020, incluida privacidad, margen y cotización, según autorizaciones propias. Coordinar publicación con G. |
| P5 | Regresión integral, trazabilidad y evidencia de instalación, seguridad y concurrencia, más aceptación independiente. |

G, H e I conservan alcance propio. Privilegios técnicos de P1 no conceden permisos funcionales por sí solos. P1 no incorpora `copy_request`, `cost_conversion_history` ni endpoints P2/P3. Las pruebas de este diseño quedan previstas. ADR-019 y línea base pendientes de aprobación física. P1 y reconstrucción no autorizados.

## P1.3 — Contrato interno de tasas tipadas

La aprobación física y la autorización de P1.3 reemplazan el estado histórico anterior. Catalog ofrece dos operaciones CDI transaccionales de `TypedExchangeRateAdministration`. P2 podrá invocarlas con sus propios contratos de transporte y autorización de hito.

| Operación | Entrada | Escritura en la misma JTA |
|---|---|---|
| `register` | Tenant, fecha de tasa, par de monedas, `BUY`/`SELL`/`AVERAGE` explícito, valor | Tras confirmar autorización, bloqueo Catalog y ausencia de la identidad, inserta primero el día con UUID preasignado y versión 0 y luego la revisión 1 a la que apunta. La FK diferible comprueba el resultado al confirmar. |
| `correct` | Tenant, ID del día, `expectedVersion` no negativa, valor | Tras autorización y pertenencia, bloquea Catalog y el día, relee la revisión confirmada y comprueba versión. Inserta la revisión siguiente y avanza solo el puntero y la versión por CAS de tenant, ID y versión anterior. |

Ambas retornan el snapshot registrado con identidad, clave comercial, UUID y número de revisión, versión, valor normalizado, actor e instante. Los probes de pertenencia y las escrituras usan tenant en sus claves. La procedencia permanece NULL para altas y correcciones ordinarias. Restaurar un valor anterior genera una nueva revisión. El historial permanece inmutable. El identificador del actor se resuelve en Identity y el valor se normaliza a seis decimales `HALF_UP` antes del bind JDBC. Se rechazan valores originales no positivos, redondeo a cero y desbordamiento de `NUMERIC(18,6)`, incluido el causado por el redondeo. El par exige dos monedas admitidas y distintas, con destino igual a la moneda comercial del tenant.

La fecha se valida por presencia. El comando de corrección solo acepta día, versión y valor. Cada corrección válida genera una revisión, incluso si repite el valor. Los contratos externos y cualquier regla comercial adicional seguirán su revisión en P2.

| Comprobación | Respuesta interna |
|---|---|
| Cuenta, membresía, tenant activos y `PURCHASE_EXCHANGE_RATE_UPDATE` efectivo | Permite la operación. Identity y Tenant se consultan antes y después del bloqueo Catalog. La corrección repite la comprobación después del row lock. |
| Falta de autorización, autoridad global sin la concesión comercial, día ajeno o inexistente | Rechazo indistinguible mediante el error de seguridad existente. La corrección comprueba pertenencia antes de esperar Catalog y al bloquear la fila. |
| Entrada inválida | Error de validación antes de escribir. |
| Identidad duplicada | `DAILY_IDENTITY_EXISTS`. La carrera residual se reconoce solo para `23505` de `uq_rate_day_identity`. |
| Versión obsoleta después de adquirir el bloqueo | `VERSION_MISMATCH`. |
| CAS sin filas afectadas | `CONCURRENT_MODIFICATION`. Se revierte la revisión nueva y cualquier escritura de la transacción. |
| Otro fallo SQL, de Audit o al confirmar | Se propaga y la JTA revierte. El servicio y el repositorio carecen de reintentos automáticos. |

El orden es autorización y alcance → advisory lock por tenant → row lock del día para corrección → relectura con snapshot nuevo en `READ COMMITTED` → revisión y puntero → Audit. Se usan los permisos vigentes de runtime: SELECT e INSERT en ambas tablas y UPDATE de `current_revision_id` y `version` exclusivamente en `rate_day`. El acceso del repositorio se une obligatoriamente a la JTA del caso de uso. Ambos casos delegan el evento de éxito al [escritor Audit centralizado](../security/audit-centralizado-p1.md). H/I mantienen la coordinación de autorización y suspensión hasta COMMIT en su propio alcance.

Los métodos internos se validaron sobre candidata aislada. El API legado conserva su contrato y los snapshots V7 conservan su precisión histórica. PT-05 requiere P2/P3. El tramo P1.3 carece de rutas REST, copia, idempotencia, conversión de costo, aviso operativo y consulta administrativa de tasas.

### Evidencia focalizada de tasas tipadas

| Prueba | Resultado observado |
|---|---|
| Precisión e identidad | Tres pruebas unitarias para tipo explícito, ISO, par distinto, HALF_UP, valor menor representable, límite superior y desbordamiento por redondeo. |
| Alta y corrección con runtime | Los tres tipos coexisten en la misma identidad comercial salvo tipo. El duplicado carece de efectos. Se conserva la precisión legada de siete y ocho decimales. La corrección agrega revisiones y preserva las versiones, el historial, la identidad diaria y los snapshots de Audit. |
| Autorización y contención | Las operaciones sin autorización y las correcciones ajenas/inexistentes rechazan antes del advisory lock. Se observaron esperas mediante `pg_locks` y `pg_blocking_pids`. Tras revocación durante la espera se confirma el rechazo sin escrituras. Empresas distintas avanzan por separado. |
| Escritores concurrentes | Dos altas y dos correcciones concurrentes, respectivamente, dejan un ganador y un evento por operación ganadora. Una transacción SQL independiente que confirma antes de liberar el row lock fuerza una relectura y `VERSION_MISMATCH`. |
| CAS defensivo | Un trigger temporal acotado al fixture avanzó el puntero dentro de la misma transacción entre la inserción de revisión y el CAS. Los controles V6 y el bloqueo ordinario permanecieron activos. El CAS devolvió cero y se revirtieron puntero y revisión; quedó la auditoría previa. |
| Atomicidad real | Un CHECK de fixture rechazó el INSERT de Audit con `23514` en alta y corrección. Otro fixture, diferible hasta COMMIT, rechazó ambos casos con el mismo SQLSTATE. PostgreSQL conservó el estado previo y eliminó revisiones y auditorías de las operaciones fallidas. Los flujos pasaron de nuevo tras retirar los fixtures. |

El rol de aplicación fue `commercecore_runtime`. Se comprobaron los permisos de tabla y columna efectivos sin cambiar grants. Los casos directos CDI utilizan un `CurrentActor` de prueba, con repositorios y autorización real de Identity. La regresión de P1.2 comprobó el contexto HTTP/OIDC con Keycloak temporal.

### Reproducción del corte de verificación

PostgreSQL 18.7 y Keycloak 26.7.4 temporales. Maven 3.9.11, JDK 25.0.5 con compilación `--release 21`, Quarkus 3.40.1.1, Flyway 12.0.0 y Testcontainers 2.0.5. Se mantiene el aprovisionamiento separado de migrador y runtime de los fixtures P1.

```powershell
$env:DOCKER_HOST='npipe:////./pipe/dockerDesktopLinuxEngine'
mvn -o '-Dtest=TypedExchangeRateTest,TypedExchangeRatePersistenceTest,P1BaselineMigrationTest,P1CentralAuditHttpTest,ProductStatusAdministrationPersistenceTest#publishesUnpublishesAndRepublishesAnIndividualProductWithAudit+rollsBackIndividualPublicationWhenAuditInsertFails+publishesUnpublishesAndRepublishesBatchesWithCommonAuditCorrelation+rollsBackPublicationBatchWhenTheSecondAuditFails+rollsBackTheWholeBatchIfTheSecondAuditInsertFails+serializesPriceAndCostWritesWithStatusChangesWithoutOverwritingCommercialData+publicationBatchUsesCurrentSettingsInBothLockOrders,TenantTest,TenantRoleTest,TenantAuthorizationServiceTest,PlatformAuthorizationPolicyTest' test
```

La primera ejecución exclusiva de `TypedExchangeRateTest,TypedExchangeRatePersistenceTest` produjo 12 aprobadas y una aserción fallida. El rechazo SQL diferido se produjo, y Narayana reportó el `23514` como excepción suprimida. Se amplió únicamente la aserción para recorrer también esa rama. No fue necesario cambiar el servicio ni el esquema.

| Suite del 24/11/2026 | Aprobadas | Fallos / errores / omitidas |
|---|---:|---|
| `TypedExchangeRateTest` | 3 | 0 / 0 / 0 |
| `TypedExchangeRatePersistenceTest` | 10 | 0 / 0 / 0 |
| `P1BaselineMigrationTest` | 13 | 0 / 0 / 0 |
| `P1CentralAuditHttpTest` | 6 | 0 / 0 / 0 |
| Publicación, estados, precios y costos focalizados | 7 | 0 / 0 / 0 |
| Unitarias Tenant/Identity | 6 | 0 / 0 / 0 |
| Total | **45** | **0 / 0 / 0** |

Maven terminó con `BUILD SUCCESS`. La regresión de P1.1 confirmó las dos secuencias Flyway y sus controles, el catálogo de 25 permisos, los tres permisos protegidos de TENANT_ADMIN, 15 triggers y 11 funciones en la candidata, incluida PG-F10. La regresión de P1.2 confirmó onboarding, contexto, recorders y rollback de Audit. Se conservaron los 32 SHA-256 y la candidata permanece aislada. La cobertura es focalizada en la candidata y el historial temporal; P1.4 y la aceptación independiente conservan sus gates.
