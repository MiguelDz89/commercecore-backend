# Plan persistente CODEX-013D.2-REF-MASTER

> El [corte DB-002](#codex-design-db-002--nuevo-alcance-vigente-de-p1p5-24112026) define la dirección Flyway y el alcance vigente de P1–P5. Los cortes anteriores conservan sus decisiones y evidencias históricas.

Fuente: `CC-REF-MASTER_2026-11-17.md`. Punto de partida: HEAD `c71d7f0` con cambios de precios preexistentes. Se conservaron el árbol de trabajo y V1–V5. Los resultados históricos de A.1–A.3 constan en la trazabilidad.

| Incremento | Dependencia y criterio de salida | Estado |
|---|---|---|
| A.4 | Contrato de las seis operaciones contrastado con OpenAPI servido y regresión | Pruebas aprobadas |
| B | A.4; unidad, doble habilitación, BigDecimal, control excepcional CC-PROC-001 y migración verificada | Flujo ordinario verificado. Acta excepcional pendiente de confirmación |
| C | Moneda fija, tasas diarias, conversión histórica y permisos separados | Flujo ordinario verificado. Cambio excepcional pendiente |
| D | B/C; tipos, padre válido, atributos y precios independientes | Implementado y verificado mediante pruebas focalizadas. Pendiente revisión arquitectónica y regresión integral |
| E | D; matriz DF-030, archivado terminal, lote atómico y auditoría | Verificado técnicamente mediante E.1–E.4.2. Aceptación independiente y regresión integral pendientes |
| F | E; DF-037–DF-052, configuración de Catalog y publicación individual/masiva | F.0–F.4.2 y F.5 cerrados técnicamente. Pendientes aceptación independiente, regresión integral, QA-E-004 y controles transversales de producción/H/I |
| G | D/F; slug y visibilidad efectiva, datos públicos proyectados | Pendiente |
| H | G; suspensión, lectura de administrador y exportación temporal de un uso | Pendiente |
| I | Permisos de B–H; perfiles aprobados, concesión y revocación auditadas | Pendiente |
| QA | Regresión final, evidencia migratoria y exportación sanitizada | Pendiente |

Riesgos a verificar: importes históricos con moneda discrepante, carreras entre autorización y escritura, conservación de indicadores y cierre del proceso de Failsafe. Usar bases y realm temporales. La referencia persistente del procedimiento excepcional depende de la confirmación arquitectónica prevista por el maestro; el resto de B puede avanzar de forma independiente.

## Reanudación

A.4 verificado el 17/11/2026. OpenAPI servido focalizado: 1 prueba, salida 0 (13:24 PET). Clean test: 90 Surefire, salida 0 (13:27 PET). Clean verify con Failsafe habilitado: 90 Surefire y 3 Failsafe, salida 0 (13:33 PET). Todos con cero fallos, errores y omisiones. La salida 1 del proceso hijo reapareció. Se reprodujo el código al invocar Process.destroy() en un hijo Java aislado. Consultar la incidencia de Failsafe para el alcance de esa comprobación.

B: V6 y modalidad empresarial al alta aprobadas en las dos pruebas focalizadas de la sesión 41184 (13:37 PET, salida 0). Se aplicaron V1–V6 desde una base vacía y se verificó la actualización V5→V6 sin reinterpretar un escalón fraccionario histórico. La modalidad individual y la unidad base ya pasan por Catalog. Las cotizaciones y los escalones usan BigDecimal y comprueban ambas habilitaciones bajo el mismo bloqueo que las modificaciones de producto. El PATCH de unidad rechaza valores comerciales vigentes o historial auditado. La sesión 79668 terminó a las 13:45 PET con salida 0 y siete pruebas focalizadas aprobadas (tres HTTP con Keycloak/PostgreSQL, tres de dominio y una de actualización V5→V6), sin fallos, errores ni omisiones. La confirmación del registro del acta CC-PROC-001 se solicitó por separado. Si aún no está disponible, continuar con C tras verificar B ordinario.

### Diseño para B

- Extender el alta empresarial con modalidad explícita y mantener el valor entero para solicitudes anteriores. La configuración se expone a Catalog mediante un contrato de Tenant conforme a ADR-017.
- Añadir a producto unidad base y modalidad individual. Reutilizar `PRODUCT_CREATE` y `PRODUCT_UPDATE` para configuración ordinaria del producto. Comprobar versión y auditar cambios. Las ediciones de unidad con historial necesitan el flujo de control de cambios.
- Compartir el bloqueo de escritura de Catalog para cambiar configuración y precios, con un contrato de coordinación entre módulos antes de añadir operaciones excepcionales de Tenant. La comprobación de escalones incompatibles y el cambio de modalidad deben compartir transacción y bloqueo.
- Usar `BigDecimal` desde el parser HTTP hasta JDBC y los snapshots de auditoría. Comparar umbrales numéricamente, validar como máximo tres decimales y evitar conversiones de datos históricos. Conservar el mínimo vigente de los escalones y diferenciar la cantidad solicitada del umbral de un escalón.
- Añadir pruebas de cuatro combinaciones de habilitación, umbral exacto con escala distinta, tope y precisión, persistencia, control de cambios y concurrencia. Volver a ejecutar la validación OpenAPI al cambiar los tipos.

### Corte C

V7 añade tasas manuales por empresa/monedas/día y evidencia nullable de coste, conservando filas históricas. El alta de empresa admite omitir moneda con default PEN. Catalog usa la moneda empresarial en productos nuevos y rechaza nuevas cotizaciones y escrituras de precio/coste cuando el producto histórico tiene una moneda discrepante. Mantiene la moneda registrada en las lecturas de precios. La API de tasas usa los permisos independientes PURCHASE_EXCHANGE_RATE_READ y PURCHASE_EXCHANGE_RATE_UPDATE. La conversión multiplica por la última tasa no posterior a la fecha de operación, redondea a dos decimales HALF_UP y conserva el resultado y los datos originales. Los cortes 49291, 1218 y 11361 aprobaron la conversión y la regresión de precios. OpenAPI requirió documentar las fechas ISO y resolver la referencia del UUID del actor en la prueba. La sesión 5339 terminó a las 14:04 PET del 17/11/2026 con cuatro pruebas aprobadas, sin fallos, errores ni omisiones: OpenAPI servido, regresión de precios, actualización V6→V7 y conversión con aislamiento y rollback reales. El cambio excepcional de moneda requiere control formal y análisis para conservar el significado de los registros anteriores.

### Corte D

V8 conserva `product_id` para los cuatro tipos y limita la relación a un nivel mediante la FK compuesta del padre VARIABLE del mismo tenant. Conserva identificador y SKU de los SIMPLE y COMPOSITE existentes. El agrupador carece de SKU y de precios. El servicio verifica bajo el bloqueo de Catalog que el padre no esté archivado. Las operaciones monetarias comparten la identidad de producto y excluyen VARIABLE. La base impide persistir importes y escalones en agrupadores.

Los atributos de combinación se expresan como códigos en minúsculas y valores textuales libres, con igualdad exacta de los valores y unicidad canónica por JSONB dentro de cada agrupador. El techo técnico de 2000 bytes protege el índice de unicidad. Se conserva el esquema configurable de V1. La visibilidad pública de características requerirá una selección explícita en G. El contrato incremental mantiene los permisos Product existentes y conserva tanto SKU como tipo y padre al actualizar.

### Siguiente paso

El 17/11/2026 a las 17:55 PET terminó con salida 0 la ejecución focalizada de `variantsHaveIndependentPricesAndScopedProductManagement`, `simpleProductsHttpOptimisticLockAndTenantIsolation`, `openApiDocumentsAdministrativeEndpointsAndBearer` y `ProductPricingV5MigrationTest`. Se ejecutaron cuatro pruebas con cero fallos, errores y omisiones, usando PostgreSQL y Keycloak temporales. Se verificaron V1–V8 desde cero y la actualización V4→V8, las restricciones de variantes, la compatibilidad histórica y los precios independientes. El primer intento de D había fallado por una expectativa de prueba sobre un campo `total` inexistente en el contrato de cotización. La expectativa corregida comprueba cantidad y precio unitario.

La regresión integral y la verificación empaquetada corresponden a QA posterior. La visibilidad pública y el ciclo de vida de variantes corresponden a incrementos posteriores. El diseño de persistencia de D queda sujeto a revisión del Líder Técnico según la sección 6 del documento maestro. El siguiente incremento es E, sujeto a nueva instrucción.

### Punto de control de E

Se agregó la matriz DF-030 en `Product.Status` y la migración V9 incorpora `PENDING_RECEIPT` y `PRODUCT_STATUS_UPDATE`, sin modificar datos históricos ni conceder permisos. El 17/11/2026 a las 18:34 PET terminó con salida 0 el comando `mvnw.cmd -B -Dtest=ProductStatusTest,ProductPricingV5MigrationTest test`: tres pruebas aprobadas, sin fallos, errores ni omisiones. PostgreSQL 18 temporal aplicó V1–V9 desde una base vacía y V9 desde V8; la repetición en V9 aplicó cero migraciones. La actualización conservó UUID, SKU, estados históricos, precios, costes, relación con variante, atributos y escalón de precios; admitió PENDING_RECEIPT, rechazó un estado ajeno, registró el permiso y no creó concesiones en role_permission. La primera ejecución focalizada detectó una expectativa incorrecta de conteo en la prueba de migración repetida; se ajustó y la repetición completa aprobó.

E.1 dejó validada la migración del ciclo de vida. Los siguientes cortes de E detallan el contrato de entrada, la infraestructura de publicación y el servicio transaccional.

### E.2.1 — contrato de transiciones

`ProductStatusChange` permite motivo nulo donde DF-025 no fija su obligatoriedad. Exige motivo no vacío para INACTIVE y ARCHIVED. ACTIVE sin motivo representa, entre otros casos permitidos, la primera activación. El contrato no decide si esa transición particular es una primera activación; el servicio deberá conocer el estado anterior. No se agregó una segunda matriz de estados.

`mvnw.cmd -B -Dtest=ProductStatusChangeTest test` terminó el 17/11/2026 a las 19:23 PET con salida 0, siete pruebas aprobadas y cero fallos, errores u omisiones. La primera ejecución encontró NPE para elementos nulos y UUID nulo; las validaciones fueron ordenadas para devolver IllegalArgumentException y la repetición aprobó. `git diff --check` quedó sin errores. Archivos de este corte: ProductStatusChange.java, ProductStatusChangeTest.java, plan-ejecucion.md y trazabilidad-refinamiento.md.

El servicio transaccional de E.2.3 utiliza el contrato y valida estado anterior, permisos, dependencias padre/variante y versión vigente.

### E.2.2 — infraestructura de publicación

V10 adelanta infraestructura de F para E.2.3: `published` y `ever_published` comienzan en false. PostgreSQL exige ACTIVE y ever_published para mantener published. El modelo y la lectura JDBC incluyen ambas propiedades; el UPDATE genérico no las modifica. En el código y migraciones V1–V9 no se encontró almacenamiento previo de indicadores. El 17/11/2026 a las 20:11 PET `mvnw.cmd -B -Dtest=ProductPricingV5MigrationTest test` terminó con salida 0 y dos pruebas aprobadas sobre PostgreSQL temporal. Se comprobaron instalación V1–V10, actualización V9–V10, valores iniciales, independencia padre/variante y restricciones SQL.

El 17/11/2026 a las 22:00 PET, `mvnw.cmd -B "-Dtest=ProductPricingV5MigrationTest#upgradesHistoricalDataAndEnforcesPricingConstraints,OidcPlatformAuthorizationTest#simpleProductsHttpOptimisticLockAndTenantIsolation" test` terminó con salida 0: dos pruebas, cero fallos, errores y omisiones. La edición autenticada conservó indicadores y ACTIVE para producto publicado y oculto, modificando nombre e incrementando versión. La comparación inmediatamente antes y después de V10 conservó importes configurados, moneda, escalones, UUID, relaciones y versiones. E.2.2 queda verificada; E.2 y E siguen pendientes.

E.2.3 apaga `published` al salir de ACTIVE y conserva `ever_published`. F establecerá ambos en la primera publicación, conservará `ever_published` al ocultar y exigirá una publicación explícita después de reactivar. Las banderas de variantes se conservan al ocultar o inactivar su agrupador. H mantendrá indicadores y versiones al suspender una empresa.

SYNC-001 identificó en v0.3 reglas aprobadas de DNI/RUC, administrador inicial, límite de administradores, gracia de 24 horas, WebAuthn, alertas, auditoría global y retención de cinco años. Permanecen pendientes la selección de administradores excedentes al vencer el plazo, detalles del identificador, recuperación MFA, evidencia y operación de archivo. El identificador DF-016 tiene significado distinto en el maestro y v0.3; citar documento e ID sin renumerar.

### E.2.3 — servicio transaccional verificado

`ProductAdministration.changeStatus` adquiere el bloqueo actual de Catalog y comprueba `PRODUCT_STATUS_UPDATE`, cuenta activa, membresía y estado de la empresa bajo ese bloqueo. Valida el lote completo, aplica DF-030 y evalúa las variantes de los agrupadores seleccionados según DF-029. Lee en conjunto por empresa y escribe en orden estable de UUID en un lote JDBC condicionado por empresa, producto, versión y estado anterior. La misma escritura actualiza estado, versión, actor, fecha e indicador de publicación. La auditoría registra un evento `PRODUCT_STATUS_CHANGED` por producto, con instantáneas, motivo cuando corresponde y un `correlation_id` común que devuelve el servicio.

El 17/11/2026 a las 22:18 PET, `mvnw.cmd -B "-Dtest=ProductStatusAdministrationPersistenceTest,ProductStatusChangeTest,ProductStatusTest" test` terminó con salida 0. Surefire ejecutó 16 pruebas, con cero fallos, errores u omisiones: ocho de persistencia con Quarkus y PostgreSQL temporal, siete de contrato y una de matriz. En persistencia, la identidad provino de una alternativa CDI exclusiva de pruebas y se ejecutaron RBAC, la escritura JDBC y Audit reales. El rechazo de la segunda inserción de auditoría por PostgreSQL revirtió ambos cambios y la primera auditoría. En la primera ejecución, las ocho pruebas de persistencia dieron error al configurar el sustituto de identidad y las ocho pruebas de dominio y contrato pasaron. Se corrigió la configuración de prueba.

Archivos del corte: `ProductAdministration.java`, `ProductAdministrationService.java`, `ProductStore.java`, `JdbcProductStore.java`, `ProductAuditEvent.java`, `ProductAuditRecorder.java`, `JdbcProductAuditRecorder.java`, `ProductStatusAdministrationPersistenceTest.java`, este plan y la trazabilidad.

El bloqueo de Catalog serializa sus escritores. Identity usa un espacio de bloqueos distinto y aún no hay exclusión común con cambios de estado de empresa de Tenant. La revocación de permisos y la suspensión que se confirmen después de la comprobación podrían coincidir con la escritura. H e I deben coordinar el orden de bloqueos o un protocolo equivalente y comprobar esas carreras. La política transversal de auditoría de intentos rechazados de v0.3 también queda pendiente.

### E.3.1 — exposición REST

`PATCH /api/v1/tenants/{tenantId}/products/{productId}/status` recibe `target`, `version` y `reason`. `POST /api/v1/tenants/{tenantId}/products/status-changes` recibe `target`, `reason` e `items` con `productId` y `version`. Ambos requieren Bearer y el servicio exige `PRODUCT_STATUS_UPDATE`. Devuelven HTTP 200 con el UUID `correlationId` de la auditoría. El destino debe ser PENDING_RECEIPT, ACTIVE, INACTIVE o ARCHIVED. Un destino ajeno a ese conjunto da 400. Una transición inviable desde el estado persistido da 409. El motivo es obligatorio para INACTIVE y ARCHIVED. Se conserva el 404 para denegación o recurso no visible.

**Brecha DF-025A y DF-029.** E.2.3 solo comunica bloqueos como texto de `ProductConflictException`. E.3.1 conserva el 409 genérico de Problem Details. Para presentar bloqueantes, el servicio deberá producir conflictos tipados tras verificar permiso, empresa y pertenencia. Contrato propuesto para revisión: extensión `conflicts` del 409, con `productId`, código de motivo estable y `variantId` cuando una variante del mismo tenant impida archivar al agrupador. Los códigos distinguirían versión obsoleta, transición inviable, variante pendiente y conflicto concurrente de escritura. Si cualquier elemento falta o pertenece a otra empresa, el 404 seguirá siendo indistinguible y carecerá de esta extensión.

El 17/11/2026 a las 22:30 PET, `mvnw.cmd -B "-Dtest=OidcPlatformAuthorizationTest#changesProductStatusThroughBothAuthenticatedRoutes+openApiDocumentsProductStatusChanges" test` terminó con salida 0. Surefire ejecutó dos pruebas, con cero fallos, errores u omisiones, usando PostgreSQL y Keycloak temporales. La prueba HTTP verificó ambas rutas, los UUID de correlación contra Audit, los rechazos de entradas y autenticación y el rechazo de un cambio de estado mediante el PATCH genérico. La segunda prueba contrastó rutas, métodos, seguridad, UUID, esquemas y respuestas con OpenAPI servido. `git diff --check` terminó con salida 0 y avisos de finales de línea de archivos preexistentes.

Archivos del corte: `ProductResource.java`, `ProductStatusRequest.java`, `ProductStatusChangeResponse.java`, `OidcPlatformAuthorizationTest.java`, este plan y la trazabilidad. La exposición REST de E.3.1 está verificada. El contrato tipado propuesto en ese corte se implementa en E.3.2.

### E.3.2 — conflictos de transición

DF-025 mantiene la exigencia de motivo para inactivar y archivar. DF-030 sigue determinando cada transición permitida. Para DF-025A y DF-029, el servicio acumula los conflictos de versión, estado y variantes del lote autorizado antes de escribir. Ambos endpoints documentan el 409 de Problem Details con la extensión `conflicts`, cuyos elementos contienen `productId` y `code`. Solo `UNARCHIVED_VARIANT` añade `variantId` para la variante que impide archivar su agrupador.

Los códigos son `VERSION_CONFLICT` para versión obsoleta, `INVALID_TRANSITION` para destino inviable desde el estado persistido, `UNARCHIVED_VARIANT` para una variante que seguirá sin archivarse y `CONCURRENT_MODIFICATION` cuando una escritura optimista por lote afecta cero filas. La última condición revierte la transacción completa. Los conflictos generales, como la contención del bloqueo de Catalog, conservan el 409 base. Un producto faltante o ajeno hace que todo el lote devuelva 404 sin la extensión, incluso si otros productos del lote presentan conflictos.

El conjunto focalizado se ejecutó con `mvnw.cmd -B "-Dtest=ProductStatusAdministrationPersistenceTest,OidcPlatformAuthorizationTest#changesProductStatusThroughBothAuthenticatedRoutes+returnsAuthorizedProductStatusConflictsWithoutLeakingOrChangingTheBatch+openApiDocumentsProductStatusChanges" test`. El 17/11/2026 pasaron las ocho pruebas de persistencia. Dos aserciones HTTP/OpenAPI fallaron inicialmente al esperar una sola causa en un caso con dos conflictos y al asumir una representación distinta de `allOf`. La repetición del mismo comando con solo el selector `OidcPlatformAuthorizationTest#...` terminó a las 22:45 PET con salida 0, tres pruebas aprobadas y cero fallos, errores u omisiones. La implementación productiva fue la misma en ambas ejecuciones.

La evidencia final combina ocho pruebas de persistencia y tres HTTP/OpenAPI aprobadas con PostgreSQL y Keycloak temporales. Confirma códigos e identificadores, varios conflictos por producto o lote, ambas variantes bloqueantes, igualdad del 404 para IDs ajenos e inexistentes, conservación íntegra de las filas y ausencia de auditoría exitosa ante rechazos. Confirma también el HTTP 200 con correlación de E.3.1 y el esquema 409 de ambas rutas en OpenAPI servido. `git diff --check` terminó con salida 0 y avisos preexistentes de finales de línea.

Archivos del corte: `ProductStatusConflictException.java`, `ProductAdministrationService.java`, `JdbcProductStore.java`, `ProductResource.java`, `ProblemExceptionMapper.java`, `ProductStatusConflictProblem.java`, `ProductStatusAdministrationPersistenceTest.java`, `OidcPlatformAuthorizationTest.java`, este plan y la trazabilidad. E.3.2 está verificada. E.4 mantiene la cobertura exhaustiva, incluida la comprobación de `CONCURRENT_MODIFICATION` en una carrera de escritura.

### E.4.1 — integración HTTP, autorización y aislamiento

El punto de partida quedó validado con E.1 a E.3.2 verificadas, las reglas aprobadas DF-025, DF-025A, DF-029 y DF-030, ADR-017 y la prueba de disponibilidad de perfiles CODEX-INFRA-AGENTS-002-R1. El orquestador `gpt-6.2-sol` con razonamiento `medium` delegó las pruebas y sus fixtures a `qa`. El registro del cliente confirmó `gpt-6.1-terra` con razonamiento `medium` para el agente.

- Ambas rutas admitieron a un usuario comercial con `PRODUCT_STATUS_UPDATE` y rechazaron cuentas sin permiso, sin membresía, con cuenta deshabilitada o membresía suspendida. También rechazaron al usuario que conservaba `PRODUCT_UPDATE` tras revocar `PRODUCT_STATUS_UPDATE` antes de enviar la solicitud, las empresas suspendida y cerrada, y los tokens ausente, inválido o con audiencia incompatible. Los rechazos conservaron las filas y el conteo de transiciones auditadas.
- Cada ruta comprobó los 25 pares de estados de DF-030, incluidos `ARCHIVED` terminal y el rechazo de `DRAFT` como destino. Se comprobó la primera activación sin publicación, la despublicación al salir de `ACTIVE`, la conservación de `ever_published`, los motivos obligatorios y las versiones inválidas. El archivado de agrupadores se verificó mediante bloqueo por variante pendiente, archivado individual de la variante seguido del agrupador y archivado masivo por selección explícita.
- Para el PATCH de estado se comprobó el 404 indistinguible entre un producto ajeno y uno inexistente al excluir `instance` (la ruta solicitada) y `correlationId` (generado por solicitud). Las filas de ambas empresas y la auditoría exitosa se conservaron ante los rechazos. E.3.1 acredita IDs duplicados y protección del PATCH genérico. E.3.2 acredita conflictos estructurados, 404 indistinguible para lotes mixtos sin modificaciones ni auditoría exitosa, y OpenAPI servido.
- La auditoría persistida confirmó actor, empresa, producto, estados anterior y posterior, motivo y correlación. El lote de agrupador y variante generó una entrada por producto con el mismo identificador de correlación.

El 17/11/2026 se ejecutaron con PostgreSQL 18 y Keycloak temporales, mediante el perfil `qa`, los siguientes comandos focalizados:

- 23:13 PET. `mvnw.cmd -B "-Dtest=OidcPlatformAuthorizationTest#enforcesStatusPermissionForRealCommercialActorsOnBothRoutes" test` aprobó una prueba.
- 23:16 PET. `mvnw.cmd -B "-Dtest=OidcPlatformAuthorizationTest#enforcesStatusPermissionForRealCommercialActorsOnBothRoutes+verifiesStatusTransitionMatrixAndPublicationOnBothRoutes+protectsForeignProductsAndArchivesExplicitGroupsOverHttp" test` aprobó tres pruebas.
- 23:18 PET. `mvnw.cmd -B "-Dtest=OidcPlatformAuthorizationTest#enforcesStatusPermissionForRealCommercialActorsOnBothRoutes+protectsForeignProductsAndArchivesExplicitGroupsOverHttp" test` aprobó las dos pruebas revisadas. El método de matriz se conservó idéntico al ya aprobado.

Las tres ejecuciones terminaron con salida 0, sin fallos, errores ni omisiones. En una ejecución preliminar, Quarkus registró un JWT de un realm temporal al rechazar un emisor incompatible. El contenedor terminó y el caso se retiró de la prueba final. Se conservó el rechazo de un token real con audiencia incompatible. `git diff --check` terminó con salida 0.

Archivos del corte: `OidcPlatformAuthorizationTest.java`, este plan y la matriz de trazabilidad. El HEAD avanzó durante la sesión de `ec3e3fc` a `cf76377`, que incorporó la configuración de agentes y una versión inicial de la prueba de autorización, sin cambios en `src/main`. Se preservó ese commit y se revisó la evidencia contra el árbol final. E.4.1 queda verificada técnicamente, con aceptación independiente pendiente.

### E.4.2 — concurrencia y atomicidad

El perfil `qa_concurrency`, configurado como `gpt-6.2-sol` con razonamiento `high`, ejecutó siete pruebas focalizadas con PostgreSQL 18.7 temporal y V1–V10 desde esquema vacío. Las carreras de aplicación se ejecutaron mediante servicios CDI transaccionales invocados por sus puntos de entrada; la cobertura HTTP de esos endpoints está verificada en E.4.1. Cada segunda transacción fue observada esperando al bloqueo advisory de Catalog en `pg_locks` y `pg_blocking_pids` antes de liberar la primera, con plazos finitos y sin bloqueos indefinidos.

| Escenario | Resultado |
|---|---|
| Dos transiciones individuales con la misma versión | Una tuvo éxito y la otra recibió `VERSION_CONFLICT`. La fila terminó con versión 1, despublicada, `ever_published` conservado y una auditoría exitosa. |
| Lotes concurrentes solapados | El lote ganador actualizó ambos productos con una correlación común. El perdedor recibió `VERSION_CONFLICT`; su producto exclusivo permaneció intacto y no produjo auditoría. |
| Archivado y creación concurrente de variante | Se verificaron ambos órdenes. Si la creación ganó, archivar el agrupador se rechazó con `UNARCHIVED_VARIANT`. Si el archivado ganó, se rechazó la creación. |
| Archivado del agrupador y transición concurrente de variante | Se verificaron ambos órdenes. El rechazo mantuvo intacto el lote o, tras ganar el archivado explícito, las dos filas terminaron archivadas y el cambio concurrente recibió conflictos de versión y transición. |
| Edición de producto y cambio de estado | El ganador conservó su actualización. La operación con versión obsoleta recibió `VERSION_CONFLICT`. |
| Actualizaciones de venta y coste frente a cambio de estado | Los conflictos conservaron los importes, moneda, escalones, versión, estado e historial de publicación del ganador. |
| `CONCURRENT_MODIFICATION` | Una transacción SQL independiente modificó la última fila y mantuvo el cambio sin confirmar. El servicio leyó la versión comprometida anterior y quedó esperando al intentar escribir esa fila. Tras la confirmación externa, su actualización afectó cero filas, devolvió el conflicto tipado y revirtió el lote sin auditoría exitosa, conservando `ever_published`. La evidencia corresponde a una prueba defensiva controlada. |
| Fallo durante la auditoría | Se reutilizó `rollsBackTheWholeBatchIfTheSecondAuditInsertFails`, ya aprobada en E.2.3: el fallo de la segunda inserción revirtió ambas transiciones y la primera auditoría. |

Las carreras de aplicación producen `VERSION_CONFLICT` porque el bloqueo compartido serializa a los escritores y la segunda operación lee la versión ya comprometida. No se debilitó el bloqueo para forzar `CONCURRENT_MODIFICATION`. Entre las operaciones de Catalog que usan el bloqueo se identificaron escrituras de productos, categorías, precios de venta, coste y tipos de cambio, además de lecturas de escalones y cotizaciones. Esta verificación cubrió los escritores que actualizan la identidad o versión comercial del producto y las operaciones de variante relevantes para DF-029; no cubrió cada permutación con categorías, tasas o cotización.

El 17/11/2026 a las 23:30:12 PET terminó con salida 0 el comando focalizado:

```powershell
.\mvnw.cmd -B '-Dtest=ProductStatusAdministrationPersistenceTest#serializesConcurrentStatusChangesAtTheSameVersion+rollsBackTheLosingOverlappingBatchWithoutChangingItsExclusiveProduct+groupArchivingAndVariantCreationPreserveTheInvariantInBothOrders+groupArchivingAndVariantStatusChangesPreserveTheInvariantInBothOrders+serializesProductEditingAndStatusChangesWithoutLosingTheWinningEdit+serializesPriceAndCostWritesWithStatusChangesWithoutOverwritingCommercialData+rollsBackTheBatchWhenAnExternalVersionChangeDefeatsTheOptimisticWrite' test
```

Surefire informó siete pruebas, cero fallos, cero errores y cero omisiones, en 50,882 segundos. La ejecución Maven duró 1 minuto 23 segundos. Archivo modificado: `ProductStatusAdministrationPersistenceTest.java`. `git diff --check` terminó con salida 0 y un aviso de conversión LF/CRLF.

### E.5 — cierre técnico y trazabilidad

El registro del cliente confirmó `gpt-6.2-sol` con razonamiento `medium` para el orquestador. En el piloto CC-ORCHESTRATOR-PILOT-001 confirmó `gpt-6.2-sol` con razonamiento `high` para `qa_concurrency` (7 min 7 s) y `gpt-6-luna` con razonamiento `medium` para `documenter` (1 min 40 s). Los agentes se ejecutaron en secuencia. Las evidencias de E.4.1 proceden del corte anterior con el perfil `qa`.

El uso de la cuenta compartida fue de 21%, 26% y 28% en la ventana de cinco horas al inicio, al aprobar E.4.2 y tras la entrega de E.5. En la ventana semanal, las lecturas fueron 57%, 58% y 58%. El cliente informa la cuota a nivel de cuenta.

E.4.1 dejó pendiente de revisión de seguridad el hallazgo de que Quarkus registró un JWT emitido por un realm temporal al probar un emisor incompatible. El caso fue retirado de la ejecución final y el contenedor temporal terminó. El valor del token no se registra en este plan. Continúan pendientes la coordinación de las carreras de suspensión de empresa y revocación de permisos en los alcances H e I y la política transversal de auditoría de intentos rechazados de v0.3. La regresión integral también sigue pendiente.

E.5 consolida el cierre técnico del incremento E con las pruebas focalizadas de E.1 a E.4.2. La aceptación independiente y la evaluación para producción quedan pendientes. F, H e I siguen pendientes.

### QA-002.2 — autorización antes del bloqueo de Catalog

El diagnóstico QA-002.1 confirmó que cuatro servicios de Catalog podían solicitar el bloqueo de un tenant antes de comprobar autorización. La corrección aprobada se ejecutó en dos hitos con `senior_developer`: (1) reordenar las comprobaciones en los cuatro servicios y (2) verificar los criterios mediante pruebas focalizadas. Los cambios conservan los permisos y el bloqueo existentes. Las operaciones que toman el bloqueo, incluidas escalones y cotización, verifican autorización efectiva, estado del tenant y cuenta activa antes de solicitarlo y después de adquirirlo. Las referencias a recursos se consultan por tenant antes del bloqueo y se vuelven a consultar bajo el bloqueo. Las reglas funcionales, versiones, escrituras y auditoría permanecen en la transacción.

El 18/11/2026, `mvn -o -Dtest=CatalogLockAuthorizationTest test` terminó a las 00:57 PET con cuatro pruebas aprobadas, sin fallos, errores ni omisiones. La prueba recorre las 12 operaciones que toman el bloqueo y comprueba rechazo previo, revalidación posterior, visibilidad y referencias de lote, categoría y variante. A las 01:01 PET terminó con siete pruebas aprobadas la integración focalizada con PostgreSQL 18 y Keycloak 26.7.4 temporales:

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#enforcesStatusPermissionForRealCommercialActorsOnBothRoutes+returnsAuthorizedProductStatusConflictsWithoutLeakingOrChangingTheBatch+categoriesHttpSecurityHierarchyConcurrencyAndAudit+simpleProductsHttpOptimisticLockAndTenantIsolation+productPricesUseTenantAuthorizationAndVersion+recordsForeignCostUsingLatestPriorRateWithoutRecalculatingHistory,ProductStatusAdministrationPersistenceTest#rollsBackTheWholeBatchIfTheSecondAuditInsertFails' test
```

Las integraciones acreditan 404 y aislamiento, 409 para conflictos autorizados y rollback al fallar la auditoría. `git diff --check` terminó con salida 0 y un aviso LF/CRLF preexistente. Archivos productivos modificados en QA-002.2: `src/main/java/com/commercecore/diaz/catalog/application/ProductAdministrationService.java`, `CategoryAdministrationService.java`, `ProductPriceAdministrationService.java` y `ExchangeRateAdministration.java`; prueba añadida: `src/test/java/com/commercecore/diaz/catalog/application/CatalogLockAuthorizationTest.java`. La corrección de QA-E-001 quedó verificada técnicamente en QA-002.2; QA-002.4 la sometió a verificación independiente.

### QA-002.3 — mitigación selectiva de registros OIDC

QA-002.1 confirmó que la validación OIDC registró un JWT temporal en un aviso de `OidcProvider` tras un fallo de resolución de clave de un token de otro realm. El perfil `senior_developer` deshabilitó tres categorías OIDC que pueden emitir detalles sensibles y fijó en INFO el nivel mínimo del decodificador común para conservar sus avisos. Añadió un observador de fallos de autenticación que emite un WARN fijo sin parámetros ni excepción. Se conservaron el BOM, las dependencias y las validaciones OIDC. La prueba captura registros en memoria y comprueba el rechazo y el desafío Bearer.

El 18/11/2026 a las 01:11:44 PET se ejecutó `mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=SignedJwtNegativeTest' test`: cuatro pruebas, cero fallos, errores u omisiones; Maven duró 1 min 20 s. Se emplearon recursos temporales y emisores sintéticos. Una primera preparación no llegó a ejecutar pruebas por falta de socket Docker; la ejecución posterior con el entorno de test temporal sí terminó correctamente. El Gate 1 fue aprobado tras revisar diff y Surefire. Archivos: `src/main/resources/application.properties`, `src/main/java/com/commercecore/diaz/platform/http/error/AuthenticationFailureLog.java` y `src/test/java/com/commercecore/diaz/identity/SignedJwtNegativeTest.java`. El componente exacto de terceros que puede originar registros internos detallados no quedó sustituido; la evidencia cubre la configuración y la captura de consola de la prueba, no todos los appenders, recolectores o perfiles efectivos de producción. La mitigación queda verificada focalizadamente, pendiente de observación en la configuración desplegada.

### QA-002.4 — verificación independiente de seguridad y concurrencia

El agente `qa_concurrency`, configurado como `gpt-6.2-sol` con razonamiento `high`, ejecutó pruebas focalizadas en PostgreSQL y Keycloak temporales, sin modificar código productivo. El 18/11/2026 a las 01:20:41 PET terminó el comando siguiente con BUILD SUCCESS; Maven duró 3 min 15 s:

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=SignedJwtNegativeTest,OidcPlatformAuthorizationTest#deniesOutOfScopeStatusRequestsWhileCatalogLockRemainsHeld+revalidatesEffectivePermissionAfterObservedCatalogLockWait+enforcesStatusPermissionForRealCommercialActorsOnBothRoutes,ProductStatusAdministrationPersistenceTest#serializesConcurrentStatusChangesAtTheSameVersion+rollsBackTheLosingOverlappingBatchWithoutChangingItsExclusiveProduct+rollsBackTheWholeBatchIfTheSecondAuditInsertFails' test
```

Surefire reportó 14 pruebas: cero fallos, cero errores y cero omitidas (3 HTTP/autorización, 3 persistencia y 8 de OIDC con emisor sintético). Bajo contención observada del bloqueo, las solicitudes sin permiso, de otra empresa o sobre producto ajeno/inexistente, y para tenant suspendido/cerrado, recibieron 404 sin esperar el bloqueo; la prueba observó los bloqueos PostgreSQL y comprobó ausencia de cambios y auditorías exitosas. También se observó la revocación de permiso durante espera: tras liberar el bloqueo la solicitud recibió 404 y no modificó filas ni auditoría. Los conflictos autorizados conservaron 409. En OIDC se cubrieron token válido, ausente, expirado, firma y clave incompatibles, emisor incompatible y audiencia incorrecta; los rechazos devolvieron 401 con desafío Bearer. La inspección de registros en memoria y de Surefire no encontró JWT, payload codificado ni sujeto en mensaje, parámetros, throwable o salida de prueba. La persistencia verificó serialización por versión, rollback de lote solapado y rollback ante fallo de auditoría.

El Gate 2 se aprobó: pruebas requeridas ejecutadas, 14/0/0/0, sin omisiones imprevistas ni defectos bloqueantes, y `git diff --check` satisfactorio. QA-E-001 y QA-E-003 quedan verificadas técnicamente en el alcance probado; no se acredita coordinación transversal completa de H/I ni configuración de logging de todos los entornos productivos. Archivos de prueba modificados en QA-002.4: `src/test/java/com/commercecore/diaz/identity/OidcPlatformAuthorizationTest.java`, `src/test/java/com/commercecore/diaz/identity/SignedJwtNegativeTest.java` y `src/test/java/com/commercecore/diaz/identity/SignedJwtIssuerResource.java`. No se modificó código productivo en QA-002.4.

### QA-002.5 — cierre documental

El 18/11/2026 se actualizó el plan y la matriz con los resultados de QA-002.2 a QA-002.4. El registro del cliente confirmó `senior_developer` con `gpt-6.2-sol` y razonamiento `high` (8 min 25 s), `qa_concurrency` con `gpt-6.2-sol` y razonamiento `high` (8 min 56 s) y `documenter` con `gpt-6-luna` y razonamiento `medium` (2 min 49 s). El uso de cuenta compartida en las ventanas de cinco horas y semanal fue 56% y 63% al inicio, 70% y 65% en Gate 1, 81% y 67% en Gate 2 y 84% y 67% al cierre. La cuota se mide a nivel de cuenta.

QA-E-002 y QA-E-004 se registran como pendientes de definición/seguimiento: no se encontraron fichas que permitan establecer su alcance, criterios o estado en el plan y la matriz disponibles, por lo que no se infiere su contenido. La regresión integral sigue pendiente. Las carreras entre suspensión de empresa, revocación y Catalog requieren coordinación transversal en H e I; la verificación actual no las declara resueltas. No se inicia F, H ni I. El incremento E conserva estado de verificación técnica focalizada; este cierre documental no constituye aceptación independiente del arquitecto ni certificación o aptitud de producción.

### F.0 — consolidación del refinamiento

El 18/11/2026 se incorporaron DF-037–DF-046 al [documento maestro](CC-REF-MASTER_2026-11-17.md) y se registró la arquitectura en [ADR-018](../adr/ADR-018-configuracion-tipificada-de-catalogo.md). El alcance comprende Catalog, el alta y los contratos de Tenant, RBAC de Identity, Audit y el contrato HTTP/OpenAPI. Se toma como base la verificación focalizada de E y de QA-E-001 en QA-002.4. F.0 es un cierre de refinamiento documental. Los responsables indicados son perfiles propuestos para ejecución futura conforme a CC-ORCHESTRATOR-V1.0.

| Hito y responsable propuesto | Alcance y dependencia | Criterios de aceptación y pruebas focalizadas | Punto de control |
|---|---|---|---|
| F.1.1 · Persistencia y migración · `senior_developer` | ADR-018 y decisión del arquitecto sobre titularidad, alta y corte. Tabla tipada y traslado de la modalidad empresarial. | Una fila por empresa, claves y cuatro límites independientes con default 100 y mínimo 1. Se preservan las modalidades vigentes y la doble habilitación con una única fuente de verdad. PostgreSQL temporal: instalación desde cero, actualización desde V10 con empresas habilitadas y deshabilitadas, restricciones, inicialización y compatibilidad de lectura. | Validar migración hacia delante y consistencia de datos antes de habilitar administración. |
| F.1.2 · Administración y permisos · `senior_developer` | F.1.1. Tenant, Catalog, Identity y Audit. Alta y GET/PATCH de parámetros ordinarios. | Valores iniciales por empresa, permisos READ y UPDATE independientes y explícitos, aislamiento, versión y auditoría antes/después. El PATCH ordinario respeta CC-PROC-001. Pruebas de alta con y sin valores, permisos positivos y negativos, mínimo, versión obsoleta, ausencia de cambios no autorizados y rollback de auditoría. | Aprobar contrato de alta, mantenimiento y aprovisionamiento de permisos. |
| F.1.3 · Límites y motivos en E · `senior_developer` | F.1.2, DF-041, DF-043 y DF-046. Corte de resolución de QA-E-002. | Límite vigente bajo bloqueo, 422 estructurado para exceso autorizado, 404 genérico para denegación y ausencia de escrituras y auditoría exitosa en rechazos. Verificar 1, límite exacto y límite + 1, recorte, vacío obligatorio y 500/501 caracteres. Comprobar el orden con un cambio concurrente de configuración y reutilizar invariantes de E. | Cerrar QA-E-002 tras acreditar contrato, atomicidad y no divulgación. |
| F.1.4 · Dominio y permisos de publicación · `senior_developer` | F.1.3, DF-037–DF-040 y DF-044. Confirmar matriz acción–estado–historial y precedencia. | Permisos separados por acción, validación de motivo, versiones y homogeneidad del lote. Pruebas de dominio para cada acción, reglas de historial, repeticiones, motivos y entradas de lote. | Aprobar la matriz de decisión y la asignación de códigos antes del servicio. |
| F.2.1 · Publicación individual · Codex | F.1.4 y ADR-018. Servicio de aplicación para las tres acciones. | Permiso específico, autorización y pertenencia antes y después del bloqueo, matriz DF-051, versión y auditoría en una transacción. Pruebas focalizadas de persistencia, aislamiento y rollback. | Acreditar la publicación individual y esperar autorización del arquitecto para F.2.2. |
| F.2.2 · Publicación masiva · Codex | F.2.1 y aprobación expresa. Reutilizar las reglas y el bloqueo de Catalog. | Selección homogénea, límite vigente por acción, conflictos por elemento y atomicidad del lote con correlación común. Pruebas focalizadas de persistencia, aislamiento y rollback. | Verificado técnicamente. F.2.3 requiere aprobación expresa. |
| F.2.3 · Verificación integrada y cierre · Codex | F.2.1 y F.2.2. | Contrastar los resultados y las garantías compartidas de los servicios individual y masivo. Registrar pruebas, limitaciones y `git diff --check`. | F.2 cerrado técnicamente. F.3 requiere aprobación expresa. |
| F.3 · REST y OpenAPI · `developer` | F.2. Publicar las dos rutas DF-044 e integrar los contratos de error. | HTTP 200 con `correlationId`, 400 para motivo inválido, 404 de denegación, 409 estructurado y 422 con código, límite y cantidad solicitada para usuarios autorizados. Pruebas de contrato HTTP y OpenAPI servido por método, seguridad, esquemas y códigos. | Confirmar contrato API y confidencialidad de errores. |
| F.4.1 · QA funcional y autorización · `qa` | F.3. Verificación independiente focalizada con infraestructura temporal. | Matriz acción–estado–historial, permisos por operación, empresas separadas, lotes, límites, motivos y auditoría. Verificar ausencia de cambios ante rechazo y que la publicación de agrupador o variante conserva las reglas de E y el alcance de G. | Revisar evidencias por escenario y diffs antes de concurrencia. |
| F.4.2 · QA de concurrencia y atomicidad · Codex | F.4.1. Transacciones independientes y sincronización observable. | Verificar publicación, cambios de estado, lotes, límites, revocación e independencia de bloqueos por empresa. Acreditar versiones, historial y auditoría. | Verificado técnicamente con siete pruebas aprobadas. |
| F.5 · Cierre técnico y trazabilidad · `documenter` | F.4.1 y F.4.2 aprobados. | Consolidar decisiones, comandos, resultados, archivos y riesgos. Validación documental contra evidencia y `git diff --check`. | Cerrado técnicamente; aceptación independiente y controles transversales siguen pendientes. |

#### Definition of Ready

F.0 consolidado. La implementación de F queda pendiente. Antes de autorizar F.1.1, el arquitecto debe confirmar el módulo titular y el contrato del alta/lectura, el corte de fraccionamiento y el backfill de versiones, metadatos y campo reservado de presentación. El dato existente en Tenant y el propuesto en Catalog no pueden permanecer como fuentes de verdad independientes. El registro de acta de CC-PROC-001 sigue pendiente. El permiso ordinario de mantenimiento habilita los límites y no sustituye la autorización excepcional de fraccionamiento.

Para los cortes posteriores quedan por precisar:

- **F.1.2.** Contrato de alta y PATCH, aprovisionamiento de los nuevos permisos para empresas nuevas y existentes, y formato de versión y auditoría. Conservar los permisos base de TENANT_ADMIN y evitar concesiones implícitas. Acordar la dependencia del aprovisionamiento con I.
- **F.1.3 y F.1.4.** Definir cómputo de caracteres y recorte del motivo, tratamiento de elementos duplicados y precedencia de errores cuando concurren entrada inválida, falta de visibilidad, exceso y conflicto. La precedencia debe proteger el 404 y el límite empresarial. Confirmar la matriz de códigos DF-044 para operaciones repetidas, estado inválido, historial y versión, incluidos los conflictos simultáneos por elemento.
- **F.2 y F.3.** Acordar contrato de publicación y OpenAPI, incluido el esquema de conflictos y del 422, y evaluar restricciones técnicas de transporte o persistencia. Cualquier restricción técnica debe diferenciarse del límite empresarial. Un techo global de negocio o la división automática de lotes quedan fuera de las decisiones aprobadas.

DF-037 y DF-038 gobiernan el indicador individual y son compatibles con la visibilidad derivada de §8.2, que se implementará en G. El modo presentación de DF-042 corresponde a una historia independiente. Continúan pendientes QA-E-004, la regresión integral, la comprobación del logging efectivo de producción y la coordinación transversal de H e I hasta el commit.

### F.1.1 — configuración empresarial de Catalog

El arquitecto aprobó la titularidad de Catalog, los contratos internos, la inicialización transaccional de Onboarding y el corte a una única fuente de fraccionamiento. Las decisiones están en [ADR-018](../adr/ADR-018-configuracion-tipificada-de-catalogo.md). V11 crea `tenant_catalog_settings`, copia el fraccionamiento por empresa y retira su columna anterior de Tenant. El backfill inicia los cuatro límites en 100, modo presentación en false, versión en 0 y marcas temporales de creación del registro de configuración, con actor nullable. La PK/FK y las restricciones de límites positivos preservan la integridad del esquema. El máximo representable es el de INTEGER. V1–V10 se conservaron.

Onboarding invoca `CatalogSettingsInitialization` en la transacción de alta, y la guardia exige la configuración antes de completar el alta. Los nuevos campos iniciales del contrato existente son `maxBatchStatusChanges`, `maxBatchPublish`, `maxBatchUnpublish` y `maxBatchRepublish`. La omisión aplica 100 independientemente a cada campo. Los valores explícitos deben ser enteros positivos representables. `CatalogSettingsQuery` lee la configuración por tenant. Los precios y la cotización consultan allí el indicador empresarial y mantienen la habilitación individual. El contrato comercial de Tenant conserva moneda y zona horaria.

Archivos del corte:

- Flyway y Catalog. `V11__tenant_catalog_settings.sql`, `CatalogBatchLimits.java`, `CatalogSettingsInitialization.java`, `CatalogSettingsQuery.java`, `CatalogSettingsService.java`, `CatalogSettingsStore.java`, `JdbcCatalogSettingsStore.java` y `ProductPriceAdministrationService.java`.
- Onboarding. `CreateTenantRequest.java`, `PositiveIntegerDeserializer.java`, `TenantOnboardingResource.java`, `CreateTenantCommand.java`, `OnboardingIntegrityGuard.java` y `TenantOnboardingService.java`.
- Tenant. `TenantCommercialSettingsQuery.java`, `TenantCreation.java`, `TenantCreationService.java`, `TenantStatusQueryService.java`, `Tenant.java`, `TenantJpaEntity.java` y `TenantPersistenceMapper.java`.
- Pruebas. `ProductPricingV5MigrationTest.java`, `OidcPlatformAuthorizationTest.java`, `SecurityProbe.java`, `ProductStatusAdministrationPersistenceTest.java` y `CatalogLockAuthorizationTest.java`.
- Documentación. ADR-018, este plan y la matriz de trazabilidad.

La ejecución inicial del 18/11/2026 usó PostgreSQL y Keycloak temporales. El registro del cliente confirmó `senior_developer` con `gpt-6.2-sol` y razonamiento `high` durante 6 min 32 s hasta la interrupción por cuota. Se conservó el trabajo y la ejecución de Maven dejó reportes de seis casos HTTP, un caso de persistencia y cuatro unitarios aprobados, todos sin fallos, errores ni omisiones. Los casos acreditan compatibilidad, límites independientes y rechazo de entradas inválidas, aislamiento por empresa, doble habilitación, rollback completo por fallo de inicialización y preservación de los controles de bloqueo de Catalog.

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=ProductPricingV5MigrationTest#installsLifecycleMigrationFromAnEmptyDatabase+migratesCatalogSettingsFromV10WithHistoricalFractionalModes,OidcPlatformAuthorizationTest#incompleteOrRepeatedOnboardingCannotCommitThroughCdi+onboardingReceiptsCannotCrossCommitOrRollback+administrativeHttpApiAndExternalTransaction+onboardingInitializesIndependentCatalogSettingsAndRejectsInvalidLimits+catalogSettingsFailureRollsBackTenantOnboarding+enforcesBothQuantitySettingsAndProtectsCommercialUnits,ProductStatusAdministrationPersistenceTest#serializesPriceAndCostWritesWithStatusChangesWithoutOverwritingCommercialData,CatalogLockAuthorizationTest' test
```

La prueba de V10→V11 de esa ejecución falló en su consulta de verificación por una columna temporal ambigua. Al corregirla, un caso histórico adicional encontró PostgreSQL aún en arranque. La reanudación calificó las columnas de configuración y esperó a que Testcontainers confirmara la disponibilidad final de PostgreSQL. La ejecución final `mvn -o '-Dtest=ProductPricingV5MigrationTest' test` terminó a las 04:10:57 PET con salida 0 en 41,315 s. Las tres pruebas aprobaron sin fallos, errores ni omisiones. Confirmaron V1–V11 desde cero, V10→V11 con ambos valores históricos, los valores por defecto, la eliminación de la columna anterior y las restricciones PK, FK y de límites. En total quedaron 14 casos focalizados acreditados. `git diff --check` pasó con avisos LF/CRLF.

F.1.1 queda verificado técnicamente. El corte de esquema y los binarios consumidores deben coordinarse, ya que el binario anterior consulta la columna retirada. El registro de acta de CC-PROC-001, F.1.2 y los límites efectivos de E en F.1.3 siguen pendientes. El registro de la cuenta compartida en la reanudación mostró 0%→7% de uso en cinco horas y 70%→71% en la semana. La cuota del corte inicial perteneció a una ventana de cinco horas anterior al reinicio.

### F.1.2 — administración de configuración de Catalog

El Definition of Ready se verificó contra ADR-018, F.1.1 y las decisiones aprobadas DF-047 y DF-048 del [documento maestro](CC-REF-MASTER_2026-11-17.md#85-administración-de-configuración-df-047-y-df-048). Se ejecutaron tres pasos con `senior_developer`: registro de permisos y evaluación RBAC, implementación de los casos de uso y del contrato REST, y verificación focalizada.

V12 registra `CATALOG_SETTINGS_READ` y `CATALOG_SETTINGS_UPDATE` en el catálogo de permisos. Los tres permisos base de TENANT_ADMIN se conservan y los nuevos permisos quedan sin asignación automática. GET comprueba el permiso de lectura. PATCH exige empresa y cuenta activas y comprueba, en una sola consulta RBAC, la membresía activa con TENANT_ADMIN y el permiso efectivo de actualización para el mismo tenant. Repite esas comprobaciones después de tomar el bloqueo de Catalog.

Bajo el bloqueo, PATCH lee la configuración vigente, valida versión y cambios efectivos, y actualiza únicamente los cuatro límites con un incremento de versión. La auditoría registra el actor, la empresa, el motivo recortado, los valores anterior y posterior y la correlación dentro de la misma transacción. El éxito devuelve solo `correlationId`, de modo que un administrador con UPDATE y sin READ recibe el comprobante sin los valores de la configuración. Problem Details y OpenAPI describen los errores del contrato. La validación del motivo cuenta hasta 500 puntos de código tras recortarlo.

Archivos del corte:

- Catalog. `CatalogSettingsResource.java`, `CatalogSettingsAdministration.java`, `CatalogSettingsPatch.java`, `CatalogSettingsConflictException.java`, `CatalogSettingsStore.java` y `JdbcCatalogSettingsStore.java`.
- Identity. `TenantAuthorization.java`, `TenantAuthorizationService.java`, `TenantPermissionLookup.java` y `JdbcTenantPermissionLookup.java`.
- Audit y Platform. `CatalogSettingsAuditRecorder.java`, `JdbcCatalogSettingsAuditRecorder.java` y `ProblemExceptionMapper.java`.
- Flyway y pruebas. `V12__catalog_settings_permissions.sql`, `OidcPlatformAuthorizationTest.java` y `ProductPricingV5MigrationTest.java`.
- Documentación. Documento maestro, plan y matriz de trazabilidad.

El 18/11/2026 a las 04:42:04 PET terminó con salida 0 la ejecución de seis casos HTTP, dos de Flyway y un caso unitario de Identity:

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#catalogSettingsAuthorizationSeparatesReadAndAdministratorUpdate+catalogSettingsPatchUpdatesOnlyRequestedLimitsWithVersionedAudit+catalogSettingsPatchRejectsInvalidOrProtectedFieldsWithoutChanges+catalogSettingsSerializesConcurrentChangesAndRevalidatesAfterWaiting+catalogSettingsAuditFailureRollsBackLimitsAndVersion+openApiDocumentsCatalogSettingsSecurityAndReceipt,ProductPricingV5MigrationTest#installsLifecycleMigrationFromAnEmptyDatabase+migratesCatalogSettingsFromV10WithHistoricalFractionalModes,TenantAuthorizationServiceTest' test
```

Los seis casos HTTP se repitieron tras precisar el 400 para UUID inválidos y la denegación bajo contención. Terminaron a las 04:44:17 PET con salida 0:

```powershell
mvn -o '-Dquarkus.keycloak.devservices.enabled=false' '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#catalogSettingsAuthorizationSeparatesReadAndAdministratorUpdate+catalogSettingsPatchUpdatesOnlyRequestedLimitsWithVersionedAudit+catalogSettingsPatchRejectsInvalidOrProtectedFieldsWithoutChanges+catalogSettingsSerializesConcurrentChangesAndRevalidatesAfterWaiting+catalogSettingsAuditFailureRollsBackLimitsAndVersion+openApiDocumentsCatalogSettingsSecurityAndReceipt' test
```

Se usaron PostgreSQL 18.7 y Keycloak 26.7.4 temporales. Ambas ejecuciones registraron cero fallos, errores u omisiones. Se acreditaron GET autorizado, aislamiento, administrador sin permiso, operador con permiso sin condición de administrador, protección de campos, validación de entradas y motivo, actualización individual y múltiple, versión obsoleta, ausencia de cambio efectivo y rollback ante fallo de auditoría. Con esperas observadas en PostgreSQL, dos actualizaciones con la misma versión produjeron un 200 y un 409, con un solo incremento y una sola auditoría. Una revocación confirmada durante la espera produjo 404 y preservó filas y auditoría. Flyway verificó V1–V12 desde cero y la conservación de V10→V11. `git diff --check` pasó con avisos LF/CRLF.

El cliente registró `senior_developer` con `gpt-6.2-sol`, razonamiento `high` y 12 min 55 s de ejecución. La cuota de cuenta restante pasó de 92% a 70% en cinco horas y de 29% a 26% en la ventana semanal hasta el control técnico. F.1.2 queda verificado técnicamente. I conserva el aprovisionamiento definitivo de permisos. H e I conservan la coordinación de invalidaciones hasta el commit. F.1.3 y la aceptación independiente siguen pendientes.

### F.1.3 — límites masivos y motivos en E

El Definition of Ready se verificó con F.1.2, las reglas de motivos de DF-043 y la precedencia y el contrato aprobados en DF-049 y DF-050. `senior_developer` ejecutó tres pasos focalizados: aplicación de límites y motivos en Catalog, extensión del contrato central de errores en Platform HTTP y verificación con infraestructura temporal.

El POST masivo lee `maxBatchStatusChanges` tras revalidar autorización y pertenencia bajo el bloqueo de Catalog. Si la cantidad supera el límite vigente, el lote completo se rechaza antes de evaluar versión o estado. PATCH individual y POST masivo normalizan el motivo con recorte, máximo 500 puntos de código y las reglas de obligatoriedad de E. Se mantiene la precedencia 401 → 400 → 404 → 422 → 409 y el 409 con conflictos agrupados. El 422 incluye `BATCH_LIMIT_EXCEEDED`, `maxAllowed` y `requestedCount` para solicitudes autorizadas con recursos visibles. `ProblemDetails` deriva `message` del `detail` seguro. Los mapeadores de autenticación conservan la correlación y el desafío Bearer.

Archivos del corte:

- Catalog. `ProductAdministration.java`, `ProductAdministrationService.java`, `ProductStatusChange.java`, `ProductBatchLimitExceededException.java`, `ProductResource.java` y `ProductStatusRequest.java`.
- Platform HTTP. `ProblemDetails.java`, `ProductBatchLimitProblem.java`, `ProblemExceptionMapper.java`, `AuthenticationProblemHandler.java` y `UnauthorizedProblemMapper.java`.
- Pruebas. `ProductStatusChangeTest.java`, `CatalogLockAuthorizationTest.java` y `OidcPlatformAuthorizationTest.java`.
- Documentación. Documento maestro, plan y matriz de trazabilidad.

El 18/11/2026 se seleccionaron 20 casos con PostgreSQL 18.7 y Keycloak 26.7.4 temporales. La primera ejecución terminó a las 04:58:44 PET con 18 aprobados, una aserción fallida de la composición OpenAPI y un error de arranque del perfil CDI que requería un emisor. Se ajustó la aserción al esquema servido. La prueba OpenAPI aprobó a las 05:00:38 PET. Desactivar OIDC en el perfil persistente impidió resolver `JsonWebToken`. Con los Dev Services temporales del perfil original, el caso de rollback aprobó a las 05:03:03 PET.

```powershell
mvn -o '-Dquarkus.keycloak.devservices.enabled=false' '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=ProductStatusChangeTest,CatalogLockAuthorizationTest,OidcPlatformAuthorizationTest#enforcesTenantStatusBatchLimitAndErrorPrecedence+serializesStatusBatchesWithLimitReductionInBothLockOrders+openApiDocumentsProductStatusChanges+openApiDocumentsAdministrativeEndpointsAndBearer+returnsAuthorizedProductStatusConflictsWithoutLeakingOrChangingTheBatch+enforcesStatusPermissionForRealCommercialActorsOnBothRoutes+catalogSettingsAuthorizationSeparatesReadAndAdministratorUpdate,ProductStatusAdministrationPersistenceTest#rollsBackTheWholeBatchIfTheSecondAuditInsertFails' test
mvn -o '-Dquarkus.keycloak.devservices.enabled=false' '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#openApiDocumentsProductStatusChanges' test
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=ProductStatusAdministrationPersistenceTest#rollsBackTheWholeBatchIfTheSecondAuditInsertFails' test
```

Los 20 casos distintos quedaron aprobados en sus resultados finales, sin fallos, errores ni omisiones pendientes. Se acreditaron el límite exacto y el exceso, la independencia de empresas, motivos válidos, vacíos y de 500/501 caracteres, la precedencia completa, el 404 indistinguible, la ausencia de escrituras y auditoría exitosa ante rechazo, el rollback y el 422 en OpenAPI. Ambos órdenes de adquisición del bloqueo entre reducción y lote se observaron en PostgreSQL. `git diff --check` terminó con salida 0 y avisos LF/CRLF. El cliente confirmó `senior_developer`, `gpt-6.2-sol`, razonamiento `high` y 12 min 19 s. La cuota restante de cuenta pasó de 67% a 42% en cinco horas y de 25% a 21% en la ventana semanal.

QA-E-002 queda cerrado técnicamente. **Seguimiento transversal DF-050.** Los errores que el servidor HTTP o un proxy emiten antes del enrutamiento y las respuestas directas del framework fuera de los manejadores requieren evaluación separada. La verificación de F.1.3 cubre Problem Details y autenticación de la API en los flujos alcanzados. La aceptación independiente y F.1.4 quedan pendientes.

### F.1.4 — dominio y permisos de publicación

DF-051 y DF-052 quedan registrados en el maestro. `ProductPublicationChange` define las acciones, la selección y los motivos, junto con la matriz de conflictos para estado e historial. La evaluación de versiones y escritura concurrente queda en F.2. La migración V13 registra los tres permisos de publicación sin asignaciones automáticas. Se conservan DF-037 y DF-038 al evaluar únicamente el estado y los indicadores individuales.

El 18/11/2026 a las 05:10 PET `mvn -o '-Dtest=ProductPublicationChangeTest,ProductPricingV5MigrationTest#installsLifecycleMigrationFromAnEmptyDatabase' test` terminó con tres pruebas aprobadas, sin fallos, errores ni omisiones, en 42,173 s. A las 05:11 PET `mvn -o '-Dtest=ProductPricingV5MigrationTest#upgradesV12WithoutGrantingPublicationPermissions' test` aprobó una prueba adicional en 30,810 s. PostgreSQL 18.7 temporal aplicó V1–V13 desde cero y V12→V13 con un tenant existente, comprobando tres permisos y cero concesiones.

Archivos del corte: `V13__product_publication_permissions.sql`, `ProductPublicationChange.java`, `ProductPublicationChangeTest.java`, `ProductPricingV5MigrationTest.java`, el maestro, este plan y la matriz. Verificación técnica completada. F.2 y la aceptación independiente quedan pendientes. La cuota restante de cuenta cambió de 39% a 35% en cinco horas y de 21% a 20% en la ventana semanal.

### F.2.1 — servicio transaccional de publicación individual

El Definition of Ready quedó satisfecho para la operación individual. DF-037 a DF-052 estaban aprobadas, F.1.4 aportaba el contrato y los permisos verificados, y Catalog ya disponía de autorización, bloqueo empresarial, escritura optimista y auditoría transaccional. El procesamiento masivo requiere su propio punto de control en F.2.2.

`ProductAdministration.changePublication` exige el permiso efectivo de la acción y comprueba actor activo, empresa habilitada y pertenencia al tenant antes y después del bloqueo empresarial de Catalog. Reutiliza la validación de motivos y la matriz DF-051/052. Cuando coinciden una versión obsoleta y un conflicto funcional, agrupa ambos con `VERSION_CONFLICT` primero, siguiendo el patrón de E. Los rechazos por falta de acceso a un producto ajeno o inexistente usan la misma excepción de aplicación.

La escritura compara empresa, producto, versión, estado e indicadores previos. Actualiza los indicadores de publicación y los metadatos de modificación, incrementa la versión una vez y conserva `ever_published`. Una escritura condicional sin fila actualizada se clasifica como `CONCURRENT_MODIFICATION`. Auditoría registra acción, empresa, actor, producto, fecha, versiones e indicadores anteriores y posteriores, motivo cuando se aporta y `correlationId` dentro de la misma transacción.

El 18/11/2026 se ejecutaron estas pruebas con PostgreSQL 18.7 y Keycloak 26.7.4 temporales. Flyway aplicó V1–V13.

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=ProductStatusAdministrationPersistenceTest#publishesUnpublishesAndRepublishesAnIndividualProductWithAudit+publishesVariantIndependentlyAndPreservesCommercialData+rejectsIndividualPublicationConflictsWithoutWritingOrAuditing+enforcesActionSpecificPermissionsAndTenantIsolationForPublication+rollsBackIndividualPublicationWhenAuditInsertFails+translatesAnUnappliedPublicationWriteIntoConcurrentModification' test
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=ProductStatusAdministrationPersistenceTest#publishesUnpublishesAndRepublishesAnIndividualProductWithAudit+archivesAnExplicitBatchWithSharedAuditCorrelationAndPreservedCommerceData' test
git diff --check
```

- A las 05:25:21 PET aprobaron los seis casos de publicación individual. Se acreditaron las tres acciones, la independencia de agrupador y variante, la preservación de datos comerciales, la versión, los conflictos tipados, las denegaciones, el aislamiento y el rollback ante un fallo real de inserción de auditoría. La prueba defensiva de `CONCURRENT_MODIFICATION` usó un disparador temporal para provocar cero filas actualizadas.
- A las 05:27:18 PET aprobaron dos casos. Se volvió a ejecutar el flujo exitoso con un único permiso efectivo por acción y se verificó la regresión focalizada de E para la auditoría de archivado. Ambas ejecuciones terminaron con cero fallos, errores u omisiones. La matriz exhaustiva de estado, historial y motivos conserva la evidencia de F.1.4.
- `git diff --check` satisfactorio. Ejecución directa con `gpt-6.2-sol`, razonamiento `high`. La cuota restante de la cuenta pasó de 32% a 21% en la ventana de cinco horas y de 20% a 18% en la semanal. Las mediciones corresponden a la cuenta compartida.

Archivos del corte de Catalog: `ProductAdministration.java`, `ProductAdministrationService.java`, `ProductPublicationConflictException.java`, `ProductStore.java` y `JdbcProductStore.java`. Archivos de auditoría: `ProductAuditEvent.java`, `ProductAuditRecorder.java` y `JdbcProductAuditRecorder.java`. Evidencia: `ProductStatusAdministrationPersistenceTest.java`, este plan y la matriz de trazabilidad.

F.2.1 queda verificado técnicamente. F.2.3 conserva el cierre integrado, F.3 el contrato HTTP y F.4.2 las carreras y la contención exhaustivas. Siguen pendientes la aceptación independiente y la coordinación de suspensión y revocación de H e I.

### F.2.2 — publicación masiva transaccional

El Definition of Ready quedó satisfecho con la aprobación expresa del hito, la verificación de F.2.1, el contrato DF-051/052, los límites por acción de DF-041, el bloqueo compartido de DF-046 y la precedencia solicitada para F.2.2. Catalog reutiliza la autorización, la escritura optimista y la auditoría existentes.

`ProductAdministration.changePublications` recibe un lote con una acción, una selección explícita con versiones y un motivo común según DF-043. Comparte el flujo con la operación individual. Verifica permiso, cuenta, empresa y la pertenencia de toda la selección antes y después del bloqueo. A continuación lee el límite empresarial de la acción y usa el error `ProductBatchLimitExceededException` que alimenta el contrato `BATCH_LIMIT_EXCEEDED`. Conserva el orden de validación de estructura, acceso y pertenencia, límite y conflictos. La autenticación 401 y la representación HTTP de publicación se verifican en F.3.

El servicio valida todos los productos antes de escribir, con conflictos ordenados por identificador y `VERSION_CONFLICT` primero para cada producto cuando coincide con un conflicto funcional. Una escritura condicional sin fila actualizada se clasifica como `CONCURRENT_MODIFICATION`. Las escrituras y una auditoría por producto participan en la misma transacción. El recibo contiene únicamente el UUID de correlación que comparten las auditorías del lote.

El 18/11/2026 a las 05:57:37 PET Maven terminó con 15 pruebas aprobadas, cero fallos, errores u omisiones, en 1 min 45 s. Quarkus usó PostgreSQL 18.7 y Keycloak 26.7.4 temporales. El comando y la comprobación de diferencias fueron:

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=CatalogLockAuthorizationTest#deniesBeforeLockOrResourceLookupWhenPermissionTenantOrAccountIsInvalid+revalidatesPermissionTenantAndAccountAfterLockBeforeContinuing+checksResourceVisibilityBeforeLockAndAgainAfterLock,ProductStatusAdministrationPersistenceTest#publishesUnpublishesAndRepublishesBatchesWithCommonAuditCorrelation+appliesPublicationLimitsPerActionBeforeCheckingVersionsOrHistory+rejectsMalformedOrUnauthorizedPublicationBatchesBeforeDisclosingLimits+groupsPublicationConflictsAcrossProductsBeforeWritingAnything+rollsBackPublicationBatchWhenTheSecondAuditFails+rollsBackPublicationBatchWhenTheSecondOptimisticWriteAffectsNoRows+publishesUnpublishesAndRepublishesAnIndividualProductWithAudit+publishesVariantIndependentlyAndPreservesCommercialData+rejectsIndividualPublicationConflictsWithoutWritingOrAuditing+enforcesActionSpecificPermissionsAndTenantIsolationForPublication+rollsBackIndividualPublicationWhenAuditInsertFails+translatesAnUnappliedPublicationWriteIntoConcurrentModification' test
git diff --check
```

- Seis casos del lote acreditaron las tres acciones al límite exacto, los límites independientes y su precedencia sobre los conflictos, los duplicados, los permisos efectivos, la denegación indistinguible para referencias ajenas o inexistentes, todos los conflictos de la selección, las versiones, el historial y la auditoría correlacionada.
- Los fallos inducidos por una restricción en la segunda auditoría y por un disparador que impidió la segunda escritura acreditaron el rollback completo. Los productos conservaron indicadores, versiones y metadatos y no quedaron auditorías exitosas.
- Seis regresiones de F.2.1 y tres pruebas de orden de autorización y pertenencia de Catalog aprobaron. `git diff --check` terminó con código 0 y avisos LF/CRLF.

Archivos del corte: `ProductAdministration.java`, `ProductAdministrationService.java`, `ProductBatchLimitExceededException.java`, `ProductStatusAdministrationPersistenceTest.java`, `CatalogLockAuthorizationTest.java`, este plan y la matriz de trazabilidad. Ejecución directa con `gpt-6.2-sol`, razonamiento `high`. Cuota de cuenta observada de 20% a 17% en cinco horas y de 18% a 17% en la ventana semanal.

F.2.2 queda verificado técnicamente. F.3 conserva el contrato HTTP, F.4.2 las carreras reales y la contención exhaustiva, y H e I la coordinación transversal de suspensión y revocación. La aceptación independiente permanece pendiente.

### F.2.3 — revisión integrada y cierre técnico de F.2

El 18/11/2026 se revisaron el contrato DF-037 a DF-052 aplicable a F.2, la implementación y las evidencias de F.1.4, F.2.1 y F.2.2. Los dos puntos de entrada de publicación comparten `applyPublicationChange`, la matriz DF-051, autorización por acción, revalidación tras el bloqueo y escritura optimista. El límite se aplica únicamente al lote. La selección se comprueba antes y después del bloqueo y los conflictos se reúnen antes de escribir. No se identificaron defectos bloqueantes en el alcance revisado.

La evidencia existente comprende las 15 pruebas focalizadas registradas en F.2.2, con seis de publicación masiva, seis regresiones individuales y tres pruebas de autorización alrededor del bloqueo. Acredita límites por acción, conflictos funcionales y de versión, aislamiento, historial, versión, correlación y rollback al fallar la segunda escritura o auditoría. `CONCURRENT_MODIFICATION` se ejercitó con una escritura defensiva que actualiza cero filas. F.1.4 acredita la matriz de acciones y motivos. F.2.1 acredita la independencia de agrupador y variante y la preservación de precios y costos en el caso probado. La regresión focalizada de auditoría de E figura en F.2.1.

La inspección de `JdbcProductStore.changePublication` confirma que la sentencia cambia indicadores de publicación, versión y metadatos del producto seleccionado. Las migraciones existentes no definen disparadores de producto ni una tabla de inventario. La conservación de inventario se sustenta en esta inspección, sin prueba específica de inventario. No se ejecutaron pruebas adicionales durante F.2.3. La precedencia se acredita al nivel del servicio; autenticación y representación HTTP quedan para F.3 y F.4.1.

`git diff --check` terminó con código 0 y avisos LF/CRLF. F.2.1, F.2.2 y F.2.3 quedan verificados técnicamente y F.2 cerrado técnicamente. Permanecen pendientes F.3, F.4.1, F.4.2, F.5, la coordinación transversal de H e I y la aceptación independiente. F.3 requiere aprobación expresa. Revisión directa con `gpt-6.1-terra`, razonamiento `medium`.

### F.3 — endpoints REST de publicación, verificación parcial

El Definition of Ready se revisó con F.2 cerrado técnicamente y DF-044/051/052 aprobadas. Se implementaron PATCH individual y POST masivo de publicación, con validación estructural y delegación al servicio de F.2. El mapeador central presenta conflictos de publicación y el contrato de límite existente.

El 18/11/2026 a las 08:51:26 PET aprobó una prueba focalizada HTTP con PostgreSQL y Keycloak temporales, cero fallos, errores u omisiones. El comando fue:

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#publicationEndpointsExposeContractsAndProtectLimits' test
git diff --check
```

Se observaron éxitos individual y masivo, 401 con Bearer, 400 por JSON, UUID y campo inválidos, 404 para actor sin membresía, 409 agrupado, 422 con límite y cantidad, title y message para los errores examinados y existencia de ambas rutas en OpenAPI. Pendientes de evidencia específica para F.3: comparación HTTP de producto ajeno e inexistente, HTTP 500 sanitizado, precedencia completa y comprobación detallada de esquemas y respuestas OpenAPI. F.3 permanece parcial hasta acreditar esos criterios. F.4.1 requiere aprobación expresa posterior.

### F.3 — verificación de cierre

El 18/11/2026 a las 08:59:09 PET aprobaron tres pruebas focalizadas, sin fallos, errores ni omisiones, con PostgreSQL 18.7 y Keycloak 26.7.4 temporales. Comando:

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#publicationPendingSecurityAndPrecedenceChecks+publicationAuditFailureReturnsSanitized500AndRollsBack+publicationOpenApiSchemasDescribeRequestsResponsesAndErrors' test
git diff --check
```

Se compararon respuestas 404 para un producto ajeno y uno inexistente en un mismo lote, omitiendo únicamente el identificador de correlación. Las condiciones simultáneas acreditaron 401 antes de 400, 400 antes de 404, 404 antes de 422 y 422 antes de 409. Un fallo de inserción de auditoría forzado mediante una restricción temporal produjo 500 sanitizado con correlación y rollback del producto y la auditoría. Se verificaron los esquemas OpenAPI servidos de ambas rutas, peticiones, acciones, éxito, errores, conflictos y límite. Los parámetros de ruta se documentaron como UUID. `git diff --check` terminó con código 0 y avisos LF/CRLF.

F.3 queda cerrado técnicamente. F.4.1 espera aprobación expresa del arquitecto; F.4.2, F.5, coordinación H/I y aceptación independiente permanecen pendientes.

### F.4.1 — QA funcional HTTP de publicación

El Definition of Ready se cumplió con F.3 cerrado técnicamente y la matriz DF-051/052 aprobada. El 18/11/2026 se ejecutaron dos pruebas focalizadas con PostgreSQL y Keycloak temporales. La segunda ejecución terminó con dos pruebas aprobadas, cero fallos, errores y omisiones.

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#publicationFunctionalMatrixThroughHttp+publicationBatchesEnforceActionPermissionsLimitsReasonsAndAtomicity' test
git diff --check
```

La matriz HTTP cubrió las tres acciones sobre las tres combinaciones de historial válidas para ACTIVE y los cuatro estados restantes. Se comprobaron las tres acciones individuales y masivas, permisos por acción, límites, motivo vacío, máximo de 500 y rechazo de 501 caracteres, versión, correlación y auditoría. Un conflicto de versión en un lote preservó ambos productos. Se publicó una variante activa con el agrupador en DRAFT y después el agrupador activo con la variante oculta, conservando los indicadores, versión, precio y costo de la variante.

Se reutilizan las pruebas HTTP de F.3 para el 404 indistinguible y el rollback ante fallo de auditoría. La ausencia de cambios de inventario se sostiene en la inspección registrada en F.2.3, ya que no existe soporte de inventario implementado. Las pruebas usan el administrador de la plataforma con permisos comerciales explícitos en su rol empresarial. La verificación con actores comerciales adicionales corresponde a aceptación independiente. No se identificaron defectos funcionales en los escenarios ejecutados. `git diff --check` terminó con código 0 y avisos LF/CRLF.

F.4.1 queda verificado técnicamente. F.4.2 requiere aprobación expresa; la verificación exhaustiva de concurrencia, F.5 y la aceptación independiente permanecen pendientes.

#### F.4.1 — matriz consolidada y regresión de E

El 18/11/2026 a las 13:14:19 PET aprobaron dos pruebas adicionales con PostgreSQL y Keycloak temporales, cero fallos, errores y omisiones. Un actor comercial con membresía real y permisos individuales ejecutó las tres acciones y recibió 404 cuando faltaba el permiso correspondiente. Se verificó su identidad en las tres auditorías. Una regresión focalizada acreditó ambas rutas HTTP de cambios de estado de E. Comando:

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=OidcPlatformAuthorizationTest#commercialActorRequiresEachPublicationPermissionThroughHttp+changesProductStatusThroughBothAuthenticatedRoutes' test
git diff --check
```

| Decisión | Evidencia y alcance |
|---|---|
| DF-037 | F.4.1 publicó agrupador ACTIVE con variante oculta. La visibilidad efectiva corresponde a G y sigue pendiente. |
| DF-038 | F.4.1 publicó variante ACTIVE con agrupador DRAFT. Restricciones de archivado acreditadas en E.4.2. |
| DF-039 | F.4.1 comprobó la matriz de repeticiones e historial con 409 y versión intacta. F.2 acredita ausencia de auditoría exitosa al rechazar. |
| DF-040 | F.4.1 ejecutó lotes de las tres acciones con motivo común, correlación por lote y rechazo atómico ante versión obsoleta. Rollback de auditoría acreditado en F.3. |
| DF-041 | F.1.1/F.1.2 acreditaron configuración y F.4.1 límites de publicación por acción. F.1.3 acreditó límite de E. |
| DF-042 | Modo presentación pendiente en historia independiente fuera de F. |
| DF-043 | F.4.1 verificó motivos opcional, obligatorio, normalizado, vacío, 500 y 501 caracteres. F.1.3 acredita E. |
| DF-044 | F.3 y F.4.1 acreditaron rutas, acciones, recibo, versiones, 409 y 422. |
| DF-045 | F.1.1/F.1.2 acreditaron persistencia, onboarding y administración. El procedimiento de fraccionamiento conserva las evidencias de F.1.1. |
| DF-046 | F.1.3 acredita ambos órdenes para límite de estado; F.2.2 acredita lectura del límite de publicación bajo bloqueo. Carreras exhaustivas de publicación pendientes en F.4.2. |
| DF-047 | F.1.2 acreditó permisos, administrador activo y ausencia de concesiones automáticas. |
| DF-048 | F.1.2 acreditó campos, validaciones, versión y auditoría de configuración. |
| DF-049 | F.1.3 acreditó precedencia de E y F.3 cierre la verificó mediante condiciones simultáneas en publicación. |
| DF-050 | F.1.3 y F.3 acreditaron Problem Details, title, message, 422 y Bearer en los flujos comprobados; seguimiento preenrutamiento pendiente. |
| DF-051 | F.4.1 acreditó matriz HTTP de acción, estado e historial. CONCURRENT_MODIFICATION defensivo acreditado en F.2; carreras pendientes en F.4.2. |
| DF-052 | F.1.4 acreditó contrato y duplicados; F.4.1 acreditó acción y motivos HTTP. |

No se observaron defectos en estas dos pruebas adicionales. La publicación administrativa modifica indicadores del producto; G y su visibilidad pública efectiva siguen pendientes. F.4.1 mantiene su verificación técnica, F.4.2 requiere aprobación expresa y la aceptación independiente permanece pendiente.

### F.4.2 — concurrencia y atomicidad de publicación

El Definition of Ready se cumplió con F.4.1 verificado y las reglas de historial, autorización, versión, bloqueo y límites aprobadas en DF-037 a DF-052. Se reutilizaron las pruebas y los mecanismos de sincronización de E.4.2, la evidencia de orden de bloqueo de F.1.3 y las pruebas de rollback ante fallo de la segunda escritura o auditoría de F.2.2. La cobertura HTTP corresponde a F.3 y F.4.1. Las pruebas de concurrencia invocan los servicios CDI con transacciones independientes.

Se mantuvo abierta la primera transacción hasta observar la espera de la segunda en `pg_locks` y `pg_blocking_pids`. Las esperas y la ejecución de cada transacción tuvieron plazos finitos. Para empresas diferentes se comprobó que el primer bloqueo seguía concedido mientras la segunda transacción confirmaba su producto y su auditoría.

| Escenario y orden observado | Resultado |
|---|---|
| A · Dos publicaciones del mismo producto con versión 0 | La primera publicó y llegó a versión 1. La segunda recibió `VERSION_CONFLICT` y `ALREADY_PUBLISHED`. Quedó una auditoría correlacionada. |
| B · Publicación y cambio de estado en ambos órdenes | Si ganó la publicación, el cambio con versión obsoleta se rechazó. El reintento con la versión vigente pasó a INACTIVE, despublicó y conservó `ever_published`. Si ganó la inactivación, la republicación en espera recibió `VERSION_CONFLICT` y `PRODUCT_NOT_ACTIVE`. La auditoría correspondió a las operaciones confirmadas. |
| C · Publicación individual y masiva en ambos órdenes | El producto común cambió una vez en cada carrera. Si perdió el lote, su producto exclusivo quedó intacto. Si ganó el lote, ambos productos quedaron en versión 1 con auditorías bajo una correlación común. |
| D · Lotes de despublicación superpuestos | El ganador despublicó ambos productos y preservó el historial con una correlación común. El perdedor recibió `VERSION_CONFLICT` y `ALREADY_UNPUBLISHED` para el producto común. Su producto exclusivo no cambió ni generó auditoría. |
| E · Reducción del límite de publicación de 2 a 1 frente a lote de tamaño 2, en ambos órdenes | Si ganó la reducción, el lote observó el nuevo límite y se rechazó íntegramente. Si ganó el lote, confirmó ambos productos con el límite anterior y después se confirmó la reducción. Se comprobó la auditoría de configuración y, cuando correspondió, la del lote. |
| F · Revocación de `PRODUCT_PUBLISH` mientras el lote esperaba | El permiso se retiró por una transacción independiente una vez corroborada la espera. El servicio rechazó la solicitud al revalidar tras adquirir el bloqueo. Se conservaron filas, versiones y metadatos y no hubo auditoría de publicación. |
| G · Publicaciones para dos empresas con el mismo actor | La segunda empresa confirmó su producto y auditoría antes de liberar el bloqueo de la primera. Cada empresa terminó con versión 1 y auditoría con correlación propia. |

El 18/11/2026 a las 13:21:55 PET Maven terminó en 1 min 38 s con siete pruebas aprobadas, cero fallos, errores y omisiones. Se usaron PostgreSQL 18.7 y Keycloak 26.7.4 temporales. Flyway aplicó V1–V13 desde un esquema vacío.

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=true' '-Dtest=ProductStatusAdministrationPersistenceTest#concurrentPublicationAtSameVersionCommitsExactlyOnce+publicationAndStatusChangeSerializeInBothLockOrders+individualAndBatchPublicationSerializeInBothLockOrders+overlappingPublicationBatchesRejectTheEntireLosingBatch+publicationBatchUsesCurrentSettingsInBothLockOrders+publicationRevalidatesPermissionRevokedWhileWaitingForCatalog+publicationInAnotherTenantCommitsWhileFirstCatalogLockIsHeld' test
git diff --check
```

No se detectaron defectos en los escenarios ejecutados. Se reutilizó la evidencia defensiva de `CONCURRENT_MODIFICATION` de F.2.2. En las carreras de aplicación con la misma versión, la segunda operación leyó la escritura confirmada y obtuvo `VERSION_CONFLICT`. `git diff --check` terminó con código 0 y avisos LF/CRLF. Archivos modificados en F.4.2: `ProductStatusAdministrationPersistenceTest.java`, el plan y la matriz.

F.4.2 queda verificado técnicamente. Las carreras de suspensión y revocación hasta el commit permanecen pendientes en H e I. La aceptación independiente sigue pendiente. Ejecución directa con `gpt-6.2-sol` y razonamiento `high`.

### F.5 — cierre técnico del incremento F

El 18/11/2026 se consolidaron las evidencias vigentes de F.0–F.4.2 y se verificó su trazabilidad contra DF-037–DF-052. No se repitieron pruebas. Los estados registrados corresponden a verificación técnica, no a aceptación independiente.

| Área | Criterios y evidencia consolidada |
|---|---|
| Decisiones y refinamiento | F.0 registró DF-037–DF-046 y ADR-018. DF-047–DF-052 se incorporaron y verificaron en F.1.2–F.1.4 y F.2–F.4.2. La matriz detallada por decisión está en el apartado F.4.1 consolidado de este plan. |
| Persistencia y administración | F.1.1 verificó V11, inicialización de configuración en onboarding y migración de fraccionamiento a Catalog. F.1.2 verificó V12, permisos `CATALOG_SETTINGS_READ` y `CATALOG_SETTINGS_UPDATE`, endpoints y auditoría de configuración. No se otorgan permisos automáticamente. |
| Contrato de publicación | F.1.4 verificó V13 y los permisos `PRODUCT_PUBLISH`, `PRODUCT_UNPUBLISH` y `PRODUCT_REPUBLISH`, sin concesiones automáticas. F.3 verificó PATCH individual, POST masivo, cuerpos, respuestas, errores, Bearer, precedencia, Problem Details y OpenAPI. |
| Reglas funcionales | F.1.3 acredita límites de estado y motivos en E. F.4.1 acredita por HTTP las tres acciones, estados e historial, permisos separados, límites por operación, motivos, versión, auditoría, aislamiento y publicación administrativa independiente entre agrupadores y variantes. La visibilidad pública efectiva y el modo presentación no pertenecen al alcance cerrado de F. |
| Atomicidad y concurrencia | F.2.1–F.2.3 acreditan reglas compartidas, lotes atómicos, correlación, escritura optimista y rollback ante fallos de escritura/auditoría. F.4.2 ejecutó siete pruebas focalizadas aprobadas, cero fallos, errores u omisiones, sobre PostgreSQL 18.7 y Keycloak 26.7.4 temporales. Cubrió los órdenes concurrentes registrados en la tabla de F.4.2. |
| Migraciones | V11 crea y llena `tenant_catalog_settings`, preservando fraccionamiento histórico y con límites iniciales de 100. V12 registra permisos de lectura/actualización de configuración. V13 registra permisos separados de publicación. F.4.2 confirmó la aplicación de V1–V13 desde un esquema vacío. No se modificaron migraciones durante F.5. |

La última prueba focalizada de F.4.2 se ejecutó el 18/11/2026 a las 13:21:55 PET y terminó en 1 min 38 s con siete pruebas aprobadas. El comando y los escenarios están registrados íntegramente en la sección F.4.2. `git diff --check` se ejecutó al cierre y terminó con código 0; Git emitió avisos de normalización LF/CRLF en archivos preexistentes del árbol de trabajo.

F queda **cerrado técnicamente** para el alcance DF-037–DF-052, sujeto a aceptación independiente. Este estado no certifica producción ni reemplaza los controles siguientes:

- Regresión integral pendiente.
- Aceptación independiente del arquitecto y PO/QA pendiente.
- QA-E-004 pendiente de resolución.
- Logging efectivo en el ambiente de producción pendiente de comprobación; QA-E-003 fue mitigado y verificado focalizadamente, pero no existe evidencia de configuración/logging de producción.
- Coordinación transversal de suspensión y revocación hasta el commit pendiente en H e I.
- G debe implementar y verificar visibilidad pública efectiva. El modo presentación de DF-042 pertenece a una historia independiente.

F.5 actualiza únicamente el plan, el documento maestro y la matriz de trazabilidad. No ejecutó pruebas ni modificó código o migraciones.

### CODEX-DOC-EP09-005 — decisiones R1-01 a R1-07 (24/11/2026)

El Líder Técnico aprobó conceptualmente R1-01–R1-07. Se consolidaron en el [ADR-019](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md) y [EP09-003](CommerceCore_Diseno_Tecnico_EP09_003.md) el puntero vigente obligatorio mediante FK compuesta diferible; procedencia tenant-scoped y su estructura nullable por pares; CAS con `expectedVersion`; separación de roles PostgreSQL y protección append-only; contrato lógico de auditoría ampliado; y reglas de conflicto/idempotencia separadas por hito. El [catálogo PostgreSQL](../security/postgresql-roles-privilegios-triggers.md) distingue garantías propuestas y verificadas, roles, privilegios, funciones, triggers y límites de bypass.

| Control de salida documental | Resultado |
|---|---|
| R1-01–R1-07 trazadas individualmente | Registradas como aprobación conceptual del 24/11/2026. |
| Modelo y privilegios | Documentados como propuesta, sin DDL, roles ni grants efectivos. |
| Auditoría | Incluye instante, IP y módulo de origen en contrato lógico; ampliación global de Audit no autorizada en P1. Correlation ID no equivale a clave idempotente. |
| Alcance | `copy_request` e idempotencia de copia P2; `cost_conversion_history` y conversiones P3; Audit transversal, H e I mantienen alcance independiente. |
| Estado | ADR-019 y diseño físico pendientes de aprobación final; estrategia Flyway pendiente; P1–P5 no autorizados. No se ejecutaron pruebas. |

### OBS-001–005 — resolución documental

La decisión posterior conserva los tres permisos independientes de publicación y V13; la plantilla Administrador incluye permisos de costos solo mediante asignación RBAC explícita. G incorpora el diseño pendiente de tablas públicas separadas, sin declarar implementada la representación publicada. Antes de desarrollar G se requiere diseñar persistencia, historial, transacciones, imágenes, precios, aislamiento, caché, concurrencia y compatibilidad con F. H aporta visibilidad por estado empresarial e I el aprovisionamiento. F conserva su cierre técnico histórico, sujeto a aceptación independiente y sin acreditar OBS-003. EP-02 continúa abierta. Véase el [acta](CommerceCore_Acta_Refinamiento_2026-11-18.md).



> **Actualización CODEX-REF-EP02-002:** La [matriz canónica y acta de las 25 definiciones](CommerceCore_Acta_Refinamiento_EP02_002.md) prevalecen sobre redacciones funcionales anteriores incompatibles. Definiciones 01–24 aprobadas; 25 mantiene principios aprobados y detalle pendiente dentro de HU-030. MFA TOTP es obligatorio para administradores empresariales y opcional para otros usuarios; WebAuthn sigue obligatorio para ambos superadministradores. OBS-001 conserva tres permisos de publicación; OBS-002 exige asignación explícita de costos; DIF-001–005 está resuelto. EP-02 sigue abierta. F conserva cierre técnico histórico, sin aceptación independiente.


### CODEX-REF-EP03-001 — estado funcional

EP-03 (HU-007–HU-010) queda en **REFINAMIENTO FUNCIONAL APROBADO**. El [acta con reglas, criterios y brechas](CommerceCore_Acta_Refinamiento_EP03_001.md) incorpora EP03-002 y resuelve la recuperación individual de 11–20 y campos de categoría. OBS-003 y representación pública independiente corresponden a G; PENDIENTE_PUBLICACION es un estado funcional de publicación, no del ciclo operativo. Su coexistencia con despublicación requiere diseño. EP-04 (HU-011, HU-012, HU-013 y HU-021) sigue para refinamiento. No se modifica el alcance histórico verificado de D/E/F ni se declara aceptación independiente.


### CODEX-REF-EP04-001 — estado funcional

EP-04 y HU-011, HU-012, HU-013, HU-021: **REFINAMIENTO FUNCIONAL APROBADO, 43/43**. El [acta canónica](CommerceCore_Acta_Refinamiento_EP04_001.md) registra contraste, criterios futuros, diferencias y dependencia OBS-003. Cierre técnico y aceptación independiente pendientes. DIF-006/007 registran futuras capacidades de composición. EP-09 es la siguiente épica para refinamiento. Los cierres D/E/F conservan su alcance histórico.

EP04-002 resuelve documentalmente OBS-006–010 según el [registro canónico](CommerceCore_Acta_Refinamiento_EP04_001.md#registro-de-observaciones-obs-006obs-010--ep04-002). La migración y el índice parcial, la conservación histórica y estados BOM, los datos STANDARD, las referencias de publicaciones vigentes y el RBAC BOM requieren diseño y ejecución autorizados posteriores. No se han corregido técnicamente. EP-09/HU-020 es el siguiente refinamiento; no se inicia implementación.


### CODEX-REF-EP09-001 — HU-020

EP-09/HU-020: **REFINAMIENTO FUNCIONAL APROBADO, 31/31; PT-01–PT-05 aprobadas**. El [acta canónica](CommerceCore_Acta_Refinamiento_EP09_001.md) conserva matriz RBAC, criterios futuros y contraste de V5–V8. PT-05 sustituye el uso directo automático de tasa anterior por tasa de la fecha de operación y copia histórica solo con autorización. Las evidencias históricas no acreditan las nuevas reglas. Implementación, contraste técnico definitivo, regresión integral y aceptación independiente pendientes; el siguiente incremento técnico requiere Definition of Ready y autorización.

### CODEX-DESIGN-EP09-002 — diseño y Definition of Ready

Se preparó [diseño técnico y matriz de brechas](CommerceCore_Diseno_Tecnico_EP09_002.md), con alternativas de esquema, migración conservadora, evidencia inmutable de conversión, PT-05, API propuesta, pruebas previstas e hitos P1–P5 sujetos a autorización independiente. **DoR parcial:** selección de arquitectura, tratamiento de copia exacta de tasas históricas con más de seis decimales, compatibilidad API, idempotencia, zona empresarial y dependencias G/H/I requieren decisiones del Líder Técnico. No se ejecutaron pruebas ni se autorizó implementación. F conserva su cierre técnico histórico y aceptación independiente pendiente.

### CODEX-DOC-EP09-003 — revisión documental previa a P1

D1–D6 aprueban B conceptualmente y resuelven el tratamiento de V7 sin tipo; las dudas anteriores sobre elegir A/B o copiar legado sin tipo quedan superadas. El [diseño actualizado](CommerceCore_Diseno_Tecnico_EP09_003.md) contiene modelo y flujo, matriz 01–31/PT/D, migración y contratos propuestos, DoR y secuencia P1–P5. [ADR-019](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md) está PROPUESTO PARA REVISIÓN. El diseño físico, la migración y los contratos requieren aprobación final. **DoR en revisión; P1 no autorizado.** Cada P1–P5 conserva autorización y gate independiente. Sin pruebas nuevas ni modificaciones técnicas.

### CODEX-DOC-EP09-004 — revisión final de arquitectura

D1–D6 y OBS-EP09-011–019 aprobadas. El [diseño consolidado](CommerceCore_Diseno_Tecnico_EP09_003.md) añade matriz de observaciones, inventario de componentes y DoR formal. P1 comprende identidad, revisiones, FK/índices, primera revisión, inmutabilidad y migración; idempotencia corresponde a P2 e historia de conversiones a P3. P1 por sí solo no acredita PT-05. OBS-013 aprueba HALF_UP a seis decimales para tasas tipadas nuevas, sin alterar históricos V7. ADR-019/diseño físico pendientes de revisión final; **P1–P5 no autorizados**. EP-09 conserva el estado funcional; no se ejecutaron pruebas.

### CODEX-DESIGN-DB-002 — nuevo alcance vigente de P1–P5 (24/11/2026)

OBS-EP09-020–025 aprobadas. Flyway A es la dirección para la línea base nueva. Las referencias anteriores a Flyway pendiente/estrategia aditiva y Audit separado de P1 son antecedentes. [Línea base propuesta, inventario y equivalencia](CommerceCore_Diseno_Reconstruccion_Flyway_DB_002.md). La reconstrucción requiere autorización separada y conservación de datos locales. D2 conserva V7.

| Hito | Alcance y responsable propuesto | Dependencia y criterio de salida |
|---|---|---|
| P1 | Backend, DBA y QA. Línea base e integridad, roles técnicos mínimos, identidad/revisiones de tasa, Audit persistente centralizado, contexto y guardas. Alta/corrección internas propuestas para demostrar atomicidad. | ADR-019 físico y línea base aprobados, roles y corte definidos, autorizaciones expresas. Comparar V1–V13 y línea base, verificar monotonicidad, aislamiento, permisos efectivos y rollback real con PostgreSQL temporal. |
| P2 | Backend y QA. Reutilizar P1, REST, consultas tipadas, gestión, copia, idempotencia y aviso. | P1 verificado y contratos aprobados. Probar autorización vigente, concurrencia y conflictos, más compatibilidad de transición. |
| P3 | Backend y QA. Conversión exacta, historia inmutable y evidencia de revisión. | P2 verificado. Probar tasa ausente, snapshot exacto, rollback y retiro de uso operativo de `onOrBefore`. P1 por sí solo no acredita PT-05. |
| P4 | Backend y QA. Brechas restantes autorizadas de precios, margen, cotización y privacidad. | P3 y contratos aprobados. Mantener dependencias G e I separadas. |
| P5 | QA y revisión independiente. Regresión integral en PostgreSQL/Keycloak temporales, cobertura acumulada, diferencias de instalación y cierre técnico. | Gates anteriores y criterios aprobados, resultados reproducibles, trazabilidad y aceptación independiente por su responsable. |

**Control documental.** Lectura estática del árbol de trabajo en `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`, con `rg`, lectura de Markdown, V1–V13 y consumidores Java/pruebas. Se editaron ADR-019, EP09-003, maestro, plan, trazabilidad y catálogo PostgreSQL, y se agregaron los diseños de reconstrucción y Audit. Verificación del diff con `git diff --check`. Evidencia técnica aún pendiente. Ninguna prueba, migración o base se ejecutó o inspeccionó en este corte. G/H/I conservan gates propios. ADR-019 sigue en revisión física final y P1–P5 esperan autorización.

### CODEX-IMPL-P1-001 — P1.1 (24/11/2026)

**DoR:** diseño físico P1, seis migraciones, controles, roles y Audit aprobados. PostgreSQL temporal disponible y aislado en preflight. Se verificaron estado Git, V1–V13 íntegros y pruebas históricas dependientes de versión. El mandato de implementación queda limitado a P1.1.

**Entrega:** copia histórica sin alteraciones con 13 hashes verificados y candidata en ubicaciones de pruebas separadas. [Manifiesto, matriz y pruebas ejecutadas](CommerceCore_P1_1_Linea_Base_Verificacion.md). Equivalencia sobre 448 descriptores históricos con dos cambios de nulabilidad Audit aprobados y 60 adiciones esperadas. 10 pruebas candidatas y 6 históricas pasaron en las ejecuciones de cierre correspondientes. `git diff --check` satisfactorio. [Matriz de 10 épicas y 34 HU](CommerceCore_Estado_Epicas_HU.md).

**P1.1 verificado técnicamente.** Candidata sin promoción. P1.2 requiere autorización para adaptar recorders y verificar integración Audit. P1.3 conserva las operaciones internas y el rollback Java/JDBC de tasas. P1.4 pendiente. Contratos P2/P3, tratamiento de importación legada y operación sobre bases persistentes conservan sus propios gates. Aceptación independiente pendiente.

### CODEX-IMPL-P1-002 — Definition of Ready P1.2

P1.2 autorizado exclusivamente para centralizar escrituras de éxito, propagar contexto y verificar los cinco recorders en la candidata. Preflight en `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`, con cambios locales preexistentes preservados. Se comprobaron los seis SQL candidatos y la paridad SHA-256 de V1–V13 con sus copias. Los cinco INSERT actuales deben converger en Audit. La lectura comercial utiliza exclusivamente `tenant_id`, `entity_type`, `entity_id` y `action`. V5 concede INSERT al runtime y SELECT solo en esas columnas. Se usará PostgreSQL temporal con migrador separado y Keycloak temporal para HTTP. Motor local Docker Desktop 29.9.3 confirmado. Criterios de salida: escrituras contextualizadas, permisos efectivos, rollback real individual y de lote, y regresión focalizada. El esquema histórico activo es incompatible con el nuevo contrato y su promoción requiere gate posterior.

**Resultado P1.2:** escritor JTA, cinco recorders y contexto implementados. Corte final de 11 pruebas aprobadas en candidata con `commercecore_runtime`, sin fallos, errores ni omisiones. Se reejecutó P1.1 con 10 aprobadas, usando ambos historiales aislados. [Comandos, matriz y DoD Audit](../security/audit-centralizado-p1.md#evidencia-y-definition-of-done). **Gate de P1.2 pendiente** porque el diagnóstico QA-P1-001 acredita falta de capacidad para el bloqueo de cuentas en onboarding PostgreSQL bajo los grants actuales. No se amplió el rol. QA-P1-002–004 mantienen activación coordinada, proxy y pendientes Audit. P1.3 sin autorización, P1.4 y aceptación independiente pendientes.

### CODEX-IMPL-P1-002-R1 — resolución QA-P1-001 (24/11/2026)

QA-P1-001-D01 aprobada e implementada en V2 candidata y `JdbcIdentityOnboardingStore`. DoR acreditado con preservación del contrato y entorno efímero. El [manifiesto SHA-256](CommerceCore_Flyway_Candidata_SHA256.md) verifica el único cambio SQL y la integridad de 31 scripts restantes. La [regresión de 32 pruebas](../security/audit-centralizado-p1.md#qa-p1-001-d01--resolución-y-verificación-r1) pasó sin fallos, errores ni omisiones, con bloqueo y ACL efectivas, alta 201, rechazo de desactivación tras espera y rollback completo ante fallo del último evento. `git diff --check` satisfactorio. QA-P1-001 resuelta y verificada técnicamente. Regresión P1.1 verificada y cierre técnico P1.2 propuesto. QA-P1-002–004 mantienen significado y seguimiento. Candidata aislada, P1.3 pendiente de autorización, P1.4 y aceptación independiente pendientes.

### CODEX-IMPL-P1-003 — Definition of Ready

P1.3 autorizado. El Líder Técnico confirmó el cierre técnico favorable de P1.2 y QA-P1-001. Diseño físico P1 aprobado en ADR-019. Entrada en `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`, con 131 entradas preexistentes en Git. Se inventariaron los 32 SQL y se confirmó V2 candidata `b9efc76e02e4d9c0f2f08903bf52b5c7ceb22804d34cea6bd4b9a9bf85f186f4`.

El alcance es contrato y servicio interno, repositorio JDBC de `rate_day`/`rate_revision`, pruebas candidatas y documentación. V6 concede a runtime SELECT/INSERT de ambas tablas y UPDATE solo del puntero y versión del día. Se reutilizan Identity, Tenant, el advisory lock de Catalog y AuditWriter en la misma JTA. El preflight confirmó Docker Desktop local 29.9.3 y los recursos existentes para PostgreSQL y Keycloak temporales. Los criterios de salida son precisión, aislamiento, conflictos, concurrencia observada, Audit y rollback con runtime real, regresión focalizada, hashes intactos y diff satisfactorio. La candidata y el contrato legado permanecen separados.

**Resultado P1.3 del 24/11/2026.** Alta y corrección internas verificadas con `commercecore_runtime`. Se acreditaron precisión, autorización antes y después de espera, aislamiento, conflictos, CAS, inmutabilidad de revisiones, Audit real y rollback al insertar o confirmar. Se aprobaron 13 pruebas de P1.3 y 32 de regresión focalizada de P1.1/P1.2, sin fallos, errores ni omisiones en el corte final. Cotejo exacto de 32 SHA-256 y `git diff --check` satisfactorio. [Contrato, pruebas y comando](CommerceCore_Diseno_Tecnico_EP09_003.md#p13--contrato-interno-de-tasas-tipadas).

**Definition of Done P1.3 satisfecho.** P1.1 y P1.2 con regresión verificada; P1.3 verificado técnicamente. Candidata aislada y bases persistentes intactas. P1.4 requiere autorización expresa, P2–P5 siguen sin autorización y la aceptación independiente permanece pendiente. QA-P1-002–004 mantienen su significado vigente. H/I conservan la coordinación transversal y G conserva la proyección pública.

### CODEX-QA-P1-004-A — QA focalizado y continuación

13 pruebas de tasas aprobadas con PostgreSQL temporal y `commercecore_runtime`, 0 fallos, errores u omisiones. Los 32 hashes coinciden y `git diff --check` devuelve 0. P1.4-A condicionado a repetir la prueba de compatibilidad bajo JDK 21; la ejecución actual usó JDK 25 y el bytecode del servicio tiene objetivo Java 21. P1.4-B y el cierre integral siguen pendientes. [Evidencia y comandos de reanudación](CommerceCore_QA_P1_4_Verificacion_Independiente.md).

### CODEX-QA-P1-004-B — Dictamen independiente

**P1.4 condicionado.** La candidata, la equivalencia Flyway y los servicios P1 tienen evidencia favorable en infraestructura temporal. La regresión histórica reproduce QA-P1-002 al combinar el Java actual con V1–V13. La promoción requiere validar el artefacto empaquetado con la línea base y el runtime compatibles en una operación coordinada y confirmar Java 21. Se mantiene el gate de aceptación del Líder Técnico. P2–P5 quedan pospuestos. Primera HU propuesta, bajo autorización independiente, **HU-007 · Gestión de categorías**. [Resultados acumulados y Definition of Done](CommerceCore_QA_P1_4_Verificacion_Independiente.md#codex-qa-p1-004-b--24112026).

### CODEX-QA-P1-004-R1 — Integración Java 21 y Flyway

**Cierre técnico P1.4 propuesto con dictamen favorable.** Java 21.0.6, Surefire 207/207 y Failsafe 3/3, cero fallos, errores y omisiones en el resultado consolidado. QA-P1-002 resuelta en el ensayo del JAR con candidata y `commercecore_runtime`; el corte coordinado sigue pendiente. Se conservaron los 32 hashes SQL y `git diff --check` devolvió 0. P2–P5 pospuestos. HU-007 es la siguiente prioridad bajo autorización expresa. [Informe R1 y preparación de promoción](CommerceCore_QA_P1_4_Verificacion_Independiente.md#codex-qa-p1-004-r1--integración-en-java-21).

### CODEX-IMPL-DB-003 — Aprobación de entrada · 25/11/2026

Miguel Díaz aprobó expresamente PROM-D01–D06 antes de iniciar la promoción. PROM-D01 acepta el cierre técnico P1.1–P1.4 con 210/210 en Java 21. PROM-D02 autoriza promover V1–V6 con hashes intactos. PROM-D03 separa migrate/validate obligatorio con migrador del arranque exclusivo con runtime. PROM-D04 preserva V1–V13 y la base local existente. PROM-D05 establece V1–V6 como línea base y V7 como siguiente migración incremental. PROM-D06 pospone P2–P5 y prioriza HU-007 para su propio gate de ejecución. El ensayo se limita a infraestructura temporal. [Decisiones](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md#decisión-de-promoción-db-003--25112026).

#### Evidencia de la promoción

Preflight en `main` y HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`. Los 32 SHA-256 originales coincidieron con los manifiestos. La salida conserva 19 archivos físicos, seis en la ubicación activa y 13 en el histórico, todos con sus hashes exactos. El JAR contiene los seis activos con los mismos hashes.

En una copia temporal con OpenJDK 21.0.6, Maven 3.9.11, PostgreSQL 18.7 y Keycloak desechables, se ejecutó:

```powershell
mvn -o '-DskipITs=false' '-Dquarkus.datasource.devservices.enabled=false' clean verify
```

**BUILD SUCCESS.** Surefire 207/207 y Failsafe 3/3, con cero fallos, errores y omisiones. Se verificaron instalación limpia, validate, segunda ejecución con cero pendientes, privilegios efectivos, OIDC, onboarding, auditoría y recuperación de la conexión en el JAR. El caso de equivalencia comprobó que Flyway rechazó V1–V13 al usar la línea base activa y que el callback de lanzamiento quedó sin ejecutar. El aviso de salida 1 del proceso hijo de Windows tras las pruebas conserva su clasificación P3. Failsafe y Maven devolvieron 0.

El ensayo del operador invocó `scripts/database-start.ps1 -Mode provision` y `-Mode start` con el bundle temporal. El primero devolvió 0. El segundo instaló los seis SQL del JAR, arrancó en perfil prod y respondió HTTP 200 en `/q/health/ready`. PostgreSQL registró una sesión de `commercecore_runtime`. Luego se alteró un checksum de la base exclusivamente desechable para comprobar el rechazo. El subproceso del script devolvió 1. La captura de consola de Windows requirió leer la codificación local para confirmar `FlywayValidateException` y la ausencia de arranque de Quarkus.

Archivos funcionales del corte: `DatabaseStartup.java`, `scripts/database-start.ps1`, `application.properties` y `application-dev.properties`. Adaptaciones de prueba: `P1AuditDatabaseResource.java`, `P1BaselineMigrationTest.java`, `ProductPricingV5MigrationTest.java` y `RbacV4MigrationTest.java`. Documentación: README, ADR-019, ambos manifiestos Flyway, plan, trazabilidad, estado de épicas/HU y catálogo PostgreSQL. [Ubicaciones y SHA-256](CommerceCore_Flyway_Candidata_SHA256.md#promoción-db-003--25112026).

**Definition of Done cumplido.** P1 tiene cierre técnico definitivo y la promoción del repositorio está verificada. `git diff --check` terminó con código 0. El corte, respaldo y traspaso persistentes siguen bajo autorización independiente. QA-P1-003/004, G/H/I y P2–P5 mantienen sus pendientes. HU-007 queda como el próximo hito, sin inicio de implementación.

### CODEX-IMPL-EP03-001 — Preflight de HU-007

Validados `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca` y 163 entradas locales preexistentes. Los seis SHA-256 activos y los 13 históricos coinciden con los manifiestos DB-003. Alcance administrativo autorizado. DoR pendiente por decisiones que afectan V7 y el contrato vigente de Catalog. [Acta EP03-001/002](CommerceCore_Acta_Refinamiento_EP03_001.md) · [Permisos aprobados EP02-002](CommerceCore_Acta_Refinamiento_EP02_002.md#definición-07--categorías-y-atributos).

| Definición | Evidencia existente | Alcance propuesto y condición |
|---|---|---|
| 01 | FK de padre por tenant en V3 y comprobación de ciclos al mover. | Límite de tres niveles para alta y traslado de subárbol bajo el bloqueo Catalog. Verificar ciclos, profundidad y movimientos. |
| 02 | Código obligatorio, inmutable y único por igualdad exacta por tenant. HTTP crea en ACTIVE. Falta unicidad del nombre por padre, orden y versión. | Confirmar comparación y reserva de nombres tras eliminación, estado inicial y alcance del orden de presentación. V7 debe detectar previamente datos incompatibles y conservar las filas para regularización autorizada. |
| 03 | Producto conserva categoría principal y valida asignación en create/update bajo bloqueo Catalog. | Añadir secundarias tenant-scoped y validar las nuevas asociaciones en la misma escritura y auditoría. Confirmar alcance de las secundarias para VARIANT frente a la herencia de EP04-33. |
| 04 | El ciclo actual admite ACTIVE e INACTIVE. V4 conserva referencias de atributos a categoría mediante FK. | Baja lógica sin cascada. Proteger productos distintos de ARCHIVED y subcategorías vigentes. Confirmar si atributos referenciados bloquean la baja o se conservan con la categoría eliminada. |
| 05 | La API actual opera sobre el modelo administrativo. | Proyección pública y publicación de categorías pendientes de G. |

Confirmar el corte RBAC. La API actual admite `PRODUCT_READ` o `CATEGORY_MANAGE` para leer, y `CATEGORY_MANAGE` para mutar. El perfil técnico `CATALOG_MANAGER` concede `CATEGORY_MANAGE`. La recomendación es pasar a los cuatro permisos explícitos con concesiones verificadas antes del corte y conservar el código y asignaciones previas como histórico.

Tras resolver el DoR, ejecutar secuencialmente V7 con checks de datos y RBAC, mutaciones administrativas y asociaciones con el bloqueo y Audit existentes, QA focalizada y `clean verify` con Java 21. Mantener la comparación histórica de P1 fijada en V1–V6 y las pruebas funcionales en la última versión. Este corte fue de inspección documental y estática. Implementación y QA pendientes.

### CODEX-IMPL-EP03-001 — DoR aprobado · 26/11/2026

CAT-D01 fija código exacto e inmutable y unicidad de nombre recortado e insensible a mayúsculas, con tildes distintas y reserva tras baja. CAT-D02 fija ACTIVE de alta, DELETED terminal, orden opcional no negativo y control optimista desde 0. CAT-D03 fija secundarias para SIMPLE, COMPOSITE y VARIABLE con autorización PRODUCT_CREATE/UPDATE y conservación de asociaciones inactivas existentes. VARIANT conserva su contrato hasta EP-04. CAT-D04 protege productos no archivados y subcategorías no eliminadas; conserva referencias históricas, incluidos atributos. CAT-D05 exige los cuatro permisos explícitos, conserva CATEGORY_MANAGE y excluye concesiones automáticas. CAT-D06 autoriza V7 con diagnósticos previos, preservación de datos, valores iniciales aprobados y mínimo privilegio.

**DoR administrativo satisfecho.** Hito V7 y persistencia con actualización V6→V7 y checks de legado. Le siguen servicios y API con autorización, bloqueo Catalog, CAS y Audit. Cierre mediante QA focalizada y regresión Java 21 en PostgreSQL y Keycloak temporales. La definición 05 queda pendiente de G.

### CODEX-IMPL-EP03-001 — Entrega administrativa HU-007

V7 añade diagnóstico previo de nombres y jerarquía, unicidad por padre y tenant, versión, orden, relaciones secundarias y los cuatro permisos específicos. Los seis SQL activos anteriores y las trece copias históricas coinciden con sus manifiestos SHA-256. SHA-256 de V7: `248f41e56ea38e7011e4c6e1e689c2e553ac876f83729d8188e2693fbdcbad1d`.

Los cambios de categoría y clasificación usan el bloqueo de Catalog, la versión esperada y la misma transacción que Audit. La prueba comparativa de P1 conserva el corte V1–V6. Las pruebas funcionales usan V7. PostgreSQL 18.7 y Keycloak se aprovisionan en recursos temporales. El contraste de permisos conserva el perfil técnico heredado y prohíbe que `CATEGORY_MANAGE` actúe como autorización alternativa.

| Definición | Evidencia anterior | Cambio y prueba focalizada | Pendiente funcional |
| --- | --- | --- | --- |
| 01 | Padre segregado y detección de ciclos al mover. | Límite de tres niveles y validación de subárbol. Pruebas HTTP de cuarto nivel, ciclos y movimientos concurrentes. | — |
| 02 | Código y nombre obligatorios. | Nombre recortado y unicidad con tildes, orden y versión. Pruebas HTTP de duplicados y versión y actualización V6→V7. | — |
| 03 | Solo principal. | Secundarias por empresa con autorización Product. Pruebas HTTP de conservación, edición, exclusión de duplicados y carrera contra eliminación. | Herencia de VARIANT en EP-04. |
| 04 | Activación e inactivación auditadas. | Eliminación lógica, protección de dependencias, reserva de códigos y nombres y control optimista. Pruebas HTTP de baja lógica y rollback de una mutación ante fallo real de Audit. | H/I conserva la coordinación transversal. |
| 05 | Modelo editable. | Se conserva el alcance administrativo. | Proyección y publicación separada en G. |

[API de categorías](../security/categorias.md) · [Trazabilidad](../security/trazabilidad-refinamiento.md#hu-007--implementación-administrativa).

| Área | Archivos del incremento |
| --- | --- |
| Flyway | `V7__administrative_categories.sql`. |
| Categorías | `CategoryResource`, `CreateCategoryRequest`, `CategoryPatchRequest`, `CategoryVersionRequest`, `CategoryResponse`, `CategoryAdministration`, `CategoryAdministrationService`, `CategoryPatch`, `CategoryStore`, `Category` y `JdbcCategoryStore`. |
| Clasificación de productos | `ProductResource`, `CreateProductRequest`, `ProductPatchRequest`, `ProductResponse`, `CreateProduct`, `ProductAdministrationService`, `ProductPatch`, `Product` y `JdbcProductStore`. |
| Audit | `CategoryAuditEvent`, `JdbcCategoryAuditRecorder` y `ProductAuditEvent`. |
| Pruebas | `CatalogLockAuthorizationTest`, `OidcPlatformAuthorizationTest`, `P1BaselineMigrationTest`, `P1CentralAuditHttpTest` y `SprintOnePackagedIT`. |
| Documentación | Acta EP03-001, plan de ejecución, matriz de HU, trazabilidad y referencias de API administrativa, categorías y productos simples. |

La ejecución focalizada posterior al ajuste de colación registró 27 de 29 casos exitosos. Dos fixtures HTTP enviaban mutaciones de categoría sin la versión requerida. Se corrigieron ambas solicitudes conservando sus aserciones. En la regresión con Java 21.0.6, Surefire pasó 210 de 210, incluidos 51 casos de OIDC/HTTP, seis de Audit centralizado y 14 del grupo de migraciones P1 y HU-007.

```powershell
java -version
mvn -o '-Dquarkus.datasource.devservices.enabled=false' '-Dtest=CatalogLockAuthorizationTest,P1CentralAuditHttpTest,OidcPlatformAuthorizationTest#categoriesHttpSecurityHierarchyConcurrencyAndAudit+categoryReactivationRequiresActiveParentAndSerializesWithDeactivation+categoryClassificationAndLogicalDeletion+categoryDeletionSerializesWithNewProductClassification+simpleProductsHttpOptimisticLockAndTenantIsolation,P1BaselineMigrationTest' test
mvn -o '-Dquarkus.datasource.devservices.enabled=false' '-DskipITs=false' clean verify
git diff --check
```

**Cierre técnico administrativo propuesto.** `clean verify` terminó con código 0. Surefire pasó 210 de 210 y Failsafe pasó 3 de 3, incluido `SprintOnePackagedIT`, con cero fallos, errores y omisiones. Se acreditaron instalación limpia, actualización V6→V7 con rechazo sin regularización automática, permisos efectivos de runtime, contrato HTTP/OpenAPI, clasificación y baja concurrentes, y rollback con fallo real de Audit. `git diff --check` devolvió 0. La ejecución se limitó a infraestructura temporal. Se mantiene pendiente la aceptación independiente. HU-007.05 sigue en G y la herencia de variantes en EP-04.

### CODEX-IMPL-EP03-002 — Preflight de HU-008

Entrada en `main`, HEAD `db946ac6c739c01fbaa31c5e31ed323419ea15e1` y árbol limpio. Los 7 SQL activos y 13 históricos coinciden con sus manifiestos. Se incorporó el SHA-256 de V7 al manifiesto activo. [Manifiesto](CommerceCore_Flyway_Candidata_SHA256.md#incremento-v7--hu-007).

| Definición | Evidencia del corte | DoR y dependencia |
|---|---|---|
| 06 | `CreateProductRequest` y `ProductResource` exigen los datos básicos y el servidor asigna `UNIT` al omitir unidad. El producto carece de marca. CAT-D01–D06 ya protegen la clasificación. | Definir la transición a unidad explícita y la representación de marca. Imágenes y atributos siguen con sus propias dependencias. |
| 07 | `V3__catalog.sql` reserva el SKU de cada tenant, también en archivados, con unicidad sobre `upper(btrim(sku))`. Java conserva el valor recibido y el PATCH carece de edición de SKU. Los nombres comerciales pueden coincidir. | Ratificar patrón exacto, tratamiento de los valores históricos y cambio en DRAFT con versión, bloqueo y Audit. |
| 08 | Código de barras independiente especificado en EP03-002. | Reservado para su incremento. |
| 09 | Alta DRAFT con moneda comercial, sin publicación ni existencias. El precio no configurado se distingue del cero configurado y el costo admite ausencia. | Confirmar alta seguida por escrituras monetarias separadas o alta atómica con importes opcionales. Indicador público pendiente de G. |
| 10 | Rutas distintas y permisos específicos para precios, costos, estado y publicación. Las escrituras conservan el bloqueo de Catalog y Audit. El DTO general excluye costos y margen. | Preservar los permisos. La proyección pública y su estado de publicación conservan su dependencia de G. |

**DoR administrativo pendiente.** Se elevan conjuntamente cuatro decisiones. Patrón ASCII por segmentos con guion, con detección de legados incompatibles y conservación de los valores compatibles. Corte de `baseUnit` obligatorio para nuevas altas SIMPLE. Marca opcional como texto de Catalog. Precios opcionales mediante las rutas existentes después del alta. Las alternativas y las recomendaciones se presentan al Líder Técnico. Se preservan las garantías vigentes de COMPOSITE, VARIABLE y VARIANT.

Secuencia para reanudar tras el DoR, con `senior_developer` como responsable. Primero persistencia y compatibilidad V7→V8 si procede, con diagnóstico y pruebas de conservación. Después contrato y casos de uso SIMPLE con SKU versionado, clasificación, RBAC y Audit en la misma transacción. Por último, QA focalizada de HTTP, OpenAPI, concurrencia y rollback, seguida de una sola ejecución Java 21 de `clean verify`. El punto de control técnico precede a la aceptación independiente.

Se corrigieron los cuatro resúmenes OpenAPI de categorías. El caso `OidcPlatformAuthorizationTest#openApiDocumentsAdministrativeEndpointsAndBearer` verificó el documento servido con Java 21.0.6, PostgreSQL y Keycloak temporales. Resultado 1/1, sin fallos, errores u omisiones.

**DoR administrativo aprobado.** PROD-D01–D04 fijan el SKU ASCII y su conservación histórica, la unidad explícita para SIMPLE, la marca textual temporal y la configuración monetaria posterior al alta. Se autoriza V8 y la implementación administrativa de HU-008. La evolución de marcas se registra como DIF-008. [Decisiones aprobadas](CommerceCore_Acta_Refinamiento_EP03_001.md).

```powershell
mvn -o '-Dquarkus.datasource.devservices.enabled=false' '-Dtest=OidcPlatformAuthorizationTest#openApiDocumentsAdministrativeEndpointsAndBearer' test
git diff --check
```

### CODEX-IMPL-EP03-002 — Entrega administrativa HU-008

V8 valida los SKU históricos de SIMPLE antes de alterar el esquema y añade `brand` nullable. El diagnóstico cuenta las filas incompatibles y muestra hasta veinte pares tenant/producto. La unicidad existente incluye archivados. Las escrituras nuevas validan el SKU original como ASCII y lo almacenan en mayúsculas. Se conservan los valores históricos compatibles y las unidades previas.

| Definición | Cambio y evidencia | Dependencia |
|---|---|---|
| 06 | Alta SIMPLE con unidad explícita, clasificación validada y marca opcional. Contrato OpenAPI y prueba HTTP de campos obligatorios y opcionales. | Multimedia, HU-010 y DIF-008. |
| 07 | SKU normalizado en altas y cambios; modificación solo en DRAFT con CAS, Audit y bloqueo. Pruebas HTTP de formato, reserva de archivados y carreras. Prueba V7→V8 de conservación, diagnóstico y unicidad. | — |
| 08 | Código de barras independiente del SKU. | Incremento propio. |
| 09 | Alta DRAFT con precio y costo ausentes. Pruebas de alta y activación sin precio y de diferencia entre ausencia y cero. | «Consultar precio» en G. |
| 10 | Autorización específica para costos, precios, estados y publicación. Se conserva la privacidad, la versión y el rollback con Audit. | Proyección y estado de publicación en G. |

Archivos de implementación: `V8__simple_product_registration.sql`, `ProductResource`, `CreateProductRequest`, `ProductPatchRequest`, `ProductResponse`, `CreateProduct`, `ProductPatch`, `ProductAdministrationService`, `Product`, `JdbcProductStore` y `ProductAuditEvent`. Se modificaron las pruebas `OidcPlatformAuthorizationTest`, `P1BaselineMigrationTest`, `P1CentralAuditHttpTest` y `SprintOnePackagedIT`. El ajuste OpenAPI de categorías del preflight se conserva en `CategoryResource`.

Se actualizaron el acta EP03-001, el backlog de diferidas, la matriz de HU, este plan, la trazabilidad, el manifiesto de Flyway y la documentación API de productos simples y precios.

La primera ejecución focalizada pasó 19 de 20 casos, incluidos los 15 del grupo Flyway. La prueba OpenAPI detectó que el escáner infería el tipo de SKU como arreglo. El esquema de entrada declara ahora explícitamente texto y la prueba HTTP focalizada pasó 1 de 1 al repetirla. Java efectivo `21.0.6`. Bases temporales PostgreSQL 18 y Keycloak mediante Testcontainers.

La única pasada `clean verify` ejecutó 213 casos Surefire. Pasaron 212, con un fallo de fixture en la matriz de transiciones, cero errores y cero omisiones. El fixture derivaba el SKU del literal `PENDING_RECEIPT`. Se sustituyó el guion bajo solo en el SKU sintético y se conservaron el estado y las aserciones originales. El empaquetado se reanuda con `verify` sobre el caso corregido y las tres pruebas Failsafe.

```powershell
java -version
mvn -o '-Dquarkus.datasource.devservices.enabled=false' '-Dtest=OidcPlatformAuthorizationTest#simpleProductSkuBrandAndCommercialSeparation+simpleProductSkuRacesPreserveUniquenessAndVersion+simpleProductsHttpOptimisticLockAndTenantIsolation+openApiDocumentsAdministrativeEndpointsAndBearer+variantsHaveIndependentPricesAndScopedProductManagement,P1BaselineMigrationTest' test
mvn -o '-Dquarkus.datasource.devservices.enabled=false' '-DskipITs=false' clean verify
mvn -o '-Dquarkus.datasource.devservices.enabled=false' '-DskipITs=false' '-Dtest=OidcPlatformAuthorizationTest#verifiesStatusTransitionMatrixAndPublicationOnBothRoutes' verify
git diff --check
```

**Cierre técnico administrativo propuesto.** El caso corregido pasó 1 de 1 y `verify` terminó con código 0, incluidas las tres pruebas Failsafe con el JAR y la ruta activa de Flyway. El resultado consolidado es 213 de 213 casos únicos Surefire y 3 de 3 Failsafe, cada caso aprobado al cierre. Se verificaron la actualización V7→V8, la instalación limpia, la reversión de V8 ante datos incompatibles, preservación de legado, contratos HTTP y OpenAPI, carreras de SKU y rollback por fallo real de Audit. Los siete hashes activos de entrada y trece históricos coinciden, V8 figura en el manifiesto y `git diff --check` devolvió 0. Las bases utilizadas fueron desechables. G y la aceptación independiente conservan sus pendientes.

### CODEX-IMPL-EP03-003 — Preflight y DoR de HU-010

Entrada en `main`, HEAD `db946ac6c739c01fbaa31c5e31ed323419ea15e1`, con cambios de HU-008 preexistentes. V8 estaba sin rastrear y su contenido coincide con el manifiesto. Coinciden los 8 SHA-256 activos y los 13 históricos. V9 es la siguiente versión disponible.

| Definición | Evidencia actual | Brecha y dependencia |
|---|---|---|
| 21 | V4 usa FK de producto y definición con tenant en `product_attribute_value`. | Falta autorización y API de atributos por empresa. |
| 22 | V4 tiene código, nombre y tipo. Sus índices separan códigos globales y por categoría. | Unificar unicidad por tenant y añadir ciclo de vida, indicadores, datos opcionales y versión. |
| 23 | V4 admite TEXT, NUMBER, BOOLEAN, DATE y OPTION. El valor es JSONB sin enlace entre su forma y el tipo declarado. | Distinguir siete tipos, validar valores y resolver precisión y unidad. |
| 24 | V4 tiene un solo `category_id` nullable por definición. V7 aporta la jerarquía y categorías secundarias. | Asociación múltiple y resolución de herencia. |
| 25 | V4 tiene `required` en la definición. `ProductAdministrationService.applyStatusChange` autoriza y revalida bajo el bloqueo y comparte la transición individual y masiva. | Obligatoriedad por asociación y validación previa a ACTIVE en el mismo flujo. Definir el efecto de cambios sobre productos activos. |
| 26 | V4 conserva `options_json`. | Falta identidad de opción y referencia verificable por tenant y atributo, además de contrato de selección. |
| 27 | VARIANT usa `variant_attributes` como mapa textual e índice de unicidad por padre. | Preparar IDs estables sin modificar el JSONB, su contrato ni su índice. HU-021 conserva las reglas generadoras y la compatibilidad específica de variantes. |
| 28 | V4 carece de servicio de atributos y de control sobre cambios de tipo u opciones usadas. | Definir mutaciones compatibles, límites y control de referencias históricas. |
| 29 | V4 carece de estados de atributos y el valor referencia a producto con borrado físico en cascada. | Baja lógica, política de vigencia e historial y protección de las referencias. CAT-D04 permite eliminar categorías aunque conserven vínculos de atributos. |
| 30 | V4 carece de indicadores. | Guardar visibilidad y filtro con la regla aprobada. La proyección y los filtros públicos efectivos quedan en G. |
| 31 | La matriz de EP02-002 aprueba cuatro permisos. Los SQL activos carecen de códigos `ATTRIBUTE_*` y de un permiso legado de atributos. `PRODUCT_UPDATE` opera hoy el producto y su mapa de variantes. | Registrar los códigos aprobados sin asignaciones automáticas y separar definición, opciones, asociaciones y valores. Aprovisionamiento real en I. |

**DoR pendiente.** Se elevan juntas las decisiones de representación y migración, identidad, tipos y límites, selección, precedencia de herencia, impacto en activos y reclasificación, ciclo de vida y contratos de concurrencia. Siguen aprobados los siete tipos, la obligación por categoría principal, el aporte opcional de secundarias, las restricciones de baja, la privacidad pública y la matriz RBAC de EP02-002. Se conserva el corte de 216 casos de HU-008 como evidencia anterior.

Propuestas para decisión, sin efecto sobre los contratos vigentes:

1. Reutilizar las identidades V4 y usar columnas tipadas con CHECK y claves referenciales compuestas. Crear relaciones para categorías y opciones. V9 conserva UUID, valida las filas compatibles y aborta ante colisiones o tipos y ámbitos ambiguos. Requieren mapeo explícito NUMBER, OPTION y vínculos globales sin alcance confirmado.
2. Código inmutable por tenant, con minúsculas ASCII y reserva tras baja, siguiendo el patrón de códigos de variantes vigente. Nombre obligatorio, editable y sin unicidad transversal. Mantener los límites V4 de 80 y 140 caracteres, respectivamente, e iniciar en ACTIVE, interno y con filtro apagado.
3. Usar BIGINT con signo, NUMERIC(18,6) exacto, BOOLEAN y DATE ISO, con texto de hasta 2000 caracteres. Reutilizar el formato de unidad base para los tipos numéricos, sin conversiones ni redondeos. Validar límites antes del bind.
4. Referenciar opciones mediante UUID estable, acotado por tenant y atributo. Proponer etiqueta recortada y única por atributo, sin distinguir mayúsculas y conservando tildes. Selección única como un ID y múltiple como conjunto de IDs sin duplicados. Un conjunto vacío equivale a retirar el valor. Una opción inactiva conserva sus usos previos. La baja de opciones utilizadas queda bloqueada también cuando tienen referencias históricas.
5. Unificar por ID las asociaciones resueltas. La obligatoriedad se acumula por la línea principal y las secundarias solo suman atributos opcionales. Las categorías inactivas conservan sus vínculos históricos. Las categorías eliminadas conservan sus referencias y dejan de aportar reglas efectivas.
6. Validar la configuración final antes de activar o reclasificar. Rechazar un cambio de requisitos, una reclasificación o un traslado que dejen un producto activo incompleto. Permitir reclasificación y ajustes compatibles de valores en la misma transacción. Retener los valores fuera de alcance como históricos. V9 diagnostica los activos incompatibles sin cambiar su estado.
7. Conservar referencias de archivados e historial. Una asociación efectiva o un valor vigente impide la baja de la definición. Una referencia exclusivamente histórica se conserva. Proteger cambios de tipo y unidad que reinterpreten valores históricos. Separar la retirada de un valor o asociación de su trazabilidad.
8. Aplicar CAS de definición a sus metadatos, opciones y asociaciones, y CAS de producto a sus valores. Reutilizar Audit centralizado con snapshots y actor en la transacción. Proponer `ATTRIBUTE_UPDATE` para altas, ediciones e inactivaciones de opciones y para asociaciones, y `ATTRIBUTE_DELETE` para bajas de una definición o de una opción sin referencias. Reutilizar `PRODUCT_UPDATE` para el campo separado de valores configurables de SIMPLE, COMPOSITE y VARIABLE bajo la versión de producto. Mantener el alta y el mapa VARIANT actuales.

| Hito propuesto | Alcance, dependencia y punto de control |
|---|---|
| HU-010.1 | V9, persistencia y catálogo de permisos, sujeto a la aprobación del DoR. Verificar instalación y actualización V8→V9, diagnóstico, integridad física y preservación de valores y variantes. |
| HU-010.2 | Administración, opciones, asociaciones y valores con el mismo bloqueo de Catalog, CAS y Audit. Verificar HTTP/OpenAPI, aislamiento, permisos independientes, herencia, estados y rollback. |
| HU-010.3 | Integrar las guardas en la transición de estado y los cambios que afecten requisitos dentro de la misma transacción. Verificar carreras, ambas rutas de activación y regresión Java 21 en infraestructura temporal. |

Responsable de los hitos propuestos: `senior_developer`, WIP 1. Pendientes V9, implementación y pruebas de HU-010 hasta ratificar el DoR.

### CODEX-DOR-EP03-003 — Dictamen y gates de HU-010

**27/11/2026 · DOR_READY_WITH_CONDITIONS.** ATTR-D01–D08 cuentan con aprobación funcional expresa. El contraste anterior queda como antecedente. Esta revisión valida estáticamente los puntos de integración y registra condiciones para HU-010.1. [Reglas canónicas](CommerceCore_Acta_Refinamiento_EP03_001.md#hu-010--decisiones-aprobadas-el-27112026) · [Criterios y evidencia futura](../security/trazabilidad-refinamiento.md#criterios-hu-010).

#### Compatibilidad por componente

| Componente y evidencia | Resultado estático | Cambio previsto y evidencia pendiente |
|---|---|---|
| ADR-017 y capas de Catalog | El dueño de definiciones y valores es Catalog. Identity y Audit ya publican contratos. | Agregar dominio, casos de uso, puertos, JDBC y DTO en Catalog. Mantener acceso a Identity/Audit por contrato. Validar dependencias de módulos. |
| V4, `attribute_definition` y `product_attribute_value` | Incompatibilidad confirmada del esquema: catálogo de cinco tipos, dos índices de unicidad parciales, una categoría/flag por definición, JSONB de valores y opciones y `fk_pav_product` con ON DELETE CASCADE. Las FK compuestas de tenant son reutilizables. | V9 define integridad compuesta y tipos, relaciones de asociación y uso de opciones, unicidad incluso tras baja, vigencia e historial. Sustituir la cascada preservando referencias. Comparar esquema y filas en temporal. |
| V7, `JdbcCategoryStore` y `CategoryAdministrationService` | La jerarquía de tres niveles y las secundarias aportan base para resolver herencia. CAT-D04 conserva la baja de categoría con referencias de atributos. | Evaluar reglas y todos los afectados bajo lock cuando cambie la jerarquía o la efectividad. Conservar referencias a categorías eliminadas sin otorgarles efecto. Probar traslados, baja y permanencia de clasificaciones inactivas. |
| V8, `ProductResource`, `ProductAdministrationService` y `JdbcProductStore` | Alta y PATCH tienen contrato definido, FK tenant-scoped y CAS. Las dos rutas de estado comparten `applyStatusChange`, con relectura tras lock, validación previa a escritura y Audit en la misma transacción. La guarda de obligatorios falta en el código actual. | Integrar valores tipados y recálculo de clasificación en la mutación versionada. Integrar guarda para ACTIVE individual/masivo y preservación de los contratos de HU-008 y HU-009. Verificar conflicto de versión y rollback. |
| VARIANT, `Product.ATTRIBUTE_CODE`, V3 y EP04-30/35 | El patrón `[a-z][a-z0-9_-]{0,79}` satisface ATTR-D02. El mapa textual y `uq_product_variant_attributes` siguen siendo la representación vigente, con reglas de HU-021 posteriores. | Reutilizar el patrón sin migrar el mapa ni cambiar su índice, valores, alta o activación. Verificar que la guarda futura y el preflight no apliquen reglas nuevas de HU-021. |
| `JdbcCategoryStore.lockHierarchy` | `pg_advisory_xact_lock` transaccional bajo READ COMMITTED, con clave `commercecore:catalog:category:` derivada del tenant y timeout de adquisición de 3 s. Es cooperativo y no protege SQL que lo omite. | Usar la misma clave antes de comprobar reglas y escribir en todos los caminos relevantes. Autorizar antes y después, relectura y evaluación final en la misma transacción con Audit. Probar concurrencia real y cobertura de todos los escritores. H/I conservan su alcance. |
| Identity, `TenantAuthorizationService`, V2 y EP02-002 | Reutilizable para permisos efectivos. No existen códigos `ATTRIBUTE_*` ni permiso legado equivalente en las migraciones activas. | Registrar los cuatro códigos con V9, sin asignaciones automáticas ni cambios a los tres permisos protegidos de TENANT_ADMIN. Probar grants técnicos de mínimo privilegio, revocación y aislamiento. Aprovisionamiento real en I. |
| `AuditEventWriter`, `JdbcProductAuditRecorder`, DTO REST y `ProblemExceptionMapper` | Hay contrato central de escritura en la transacción y convenciones de 400, 404 no divulgativo y 409. Faltan DTO de atributos, eventos específicos y representación numérica por cadenas. | Diseñar contratos de entrada/salida, validación, paginación y errores. Añadir eventos y snapshots pertinentes por agregado sin repetir INSERT de Audit. Demostrar rollback SQL, correlación y OpenAPI. |

#### V9 futura y condiciones

V9 partirá de V8 mediante migración incremental. Identificar por tenant las definiciones, los productos, las asociaciones legadas simples o globales, `required`, `options_json` y `value_json`. Conservar UUID, valores y vínculos compatibles con claves compuestas. Definir evidencia duradera de uso de opción y vigencia/historial de valores. Eliminar la cascada de `fk_pav_product` en el diseño futuro, preservando sus garantías de pertenencia. La referencia de atributo a categoría sigue viva aunque la categoría pierda su efecto. La unicidad de código abarcará definiciones eliminadas.

La precondición de ejecución en un conjunto de datos es un diagnóstico de códigos y etiquetas incompatibles, duplicados, tipos, opciones, ámbitos y ACTIVE afectados, con mapeos autorizados donde se requieran. Verificar compatibilidad antes de conversiones o restricciones. Los datos no inspeccionados durante este corte pueden contener NUMBER, OPTION o atributos sin categoría. Para el ensayo se prevén instalación limpia y V8→V9 en PostgreSQL temporal, casos con mapeo explícito y casos que abortan con conteos y UUID intactos. Probar SQL de runtime, refs cruzadas, uso histórico y verificación Flyway. Antes de cualquier futuro corte persistente se requiere autorización propia, diagnóstico, conciliación, respaldo y recuperación acordados.

| ID | Hallazgo y clasificación | Severidad | Bloquea HU-010.1 | Resolución previa o evidencia exigida |
|---|---|---|---|---|
| HU010-R01 | V4 admite códigos repetidos por categoría, tipos ambiguos y JSONB sin forma por tipo. Incompatibilidad confirmada de esquema; datos reales desconocidos. | Alta | Condiciona el diseño de V9. Bloquea ejecutar sobre datos incompatibles. | Definir chequeos, mapeos autorizados y diagnósticos. No tratar la ausencia de filas en pruebas como evidencia de una base operativa. |
| HU010-R02 | `fk_pav_product` contiene ON DELETE CASCADE. Incompatibilidad confirmada de integridad histórica. | Alta | Sí, si el diseño conserva la cascada. | Revisar el modelo de historial, FK sin cascada destructiva y trazabilidad de opción usada antes de autorizar el subhito. |
| HU010-R03 | El lock de Catalog es cooperativo y la guarda ACTIVE falta. Riesgo de mutación concurrente en escritores fuera del protocolo. | Alta | Condición de diseño; evidencia dinámica en HU-010.2/.3. | Inventariar escritores de requisitos, opciones, clasificación, estado y valores. Probar transacciones independientes y fallo real de Audit. H/I queda fuera. |
| HU010-R04 | ATTR-D06 dice «ningún producto ACTIVE» y ATTR-D08 excluye nuevas reglas VARIANT. Riesgo potencial si aparecen valores tipados legados ligados a VARIANT o un requisito se interpreta sobre ellos. | Alta | Condicional, si el diseño o diagnóstico encuentra un caso que exige cambiar el contrato VARIANT. | Mantener el camino vigente de VARIANT. Elevar el caso al responsable sin inferir equivalencias ni introducir una guarda nueva de HU-021. |
| HU010-R05 | Un NUMERIC con escala declarada puede normalizar a escala antes de que un CHECK vea el valor. Compatibilidad de contratos y precisión pendiente de prueba. | Media | Condiciona el diseño de escritura. | Validar la cadena exacta antes del bind y documentar qué garantiza el adaptador y qué garantiza el esquema. Verificar límites, escala y permisos de escritores. |
| HU010-R06 | V8 sin rastrear en la fotografía inicial. Riesgo de reproducibilidad del corte. | Media | No para formalización. | Identificar contenido por SHA-256 y conservar el estado preexistente. Revalidar Git al autorizar HU-010.1. |

#### Plan posterior y control de alcance

| Subhito | Entrada y alcance | Evidencia de salida |
|---|---|---|
| HU-010.1 · Persistencia y RBAC | Autorización independiente y revisión de V9, mapeo, FK/historial y ACL. Definiciones, opciones, asociaciones, valores vigentes e históricos, cuatro códigos y migración conservadora. | Instalación limpia, V8→V9, aborto controlado, preservación y permisos efectivos en temporal. CA-HU010-01–04, 06, 11, 13. |
| HU-010.2 · Dominio y API | Autorización independiente después de HU-010.1. Servicios, herencia, valores, CAS, RBAC, Audit y REST. | HTTP/OpenAPI, aislamiento, fallos reales de Audit y contratos de las escrituras. Activación coordinada con HU-010.3 para caminos que dependen de la guarda. CA-HU010-03–07, 09, 11–15. |
| HU-010.3 · Integración y QA | Autorización independiente después de HU-010.2. Integración de invariantes en ambos recorridos de estado, requisitos, reclasificación, jerarquía y valores. | Pruebas de transacciones independientes, rollback, aislamiento, regresión Java 21 y evidencia DoD. CA-HU010-08–16. |

WIP 1, responsable `senior_developer`. Los 216 casos de HU-008 son evidencia histórica consolidada, 213 Surefire y 3 Failsafe, con corrección de un fixture y `verify` focalizado. No se repitió la ejecución. DIF-008, HU-021, G/H/I, P2–P5, conversiones de unidades/tipos, regularización automática y cambios de arquitectura quedan fuera y no son bloqueantes por sí mismos. Próximo gate recomendado: revisar las condiciones de HU-010.1 y, una vez resueltas las de diseño y alcance, tramitar su autorización expresa. El análisis de datos operativos y sus mapeos condiciona su futura ejecución, no se presume concluido.

La auditoría futura reutilizará las acciones y snapshots del contrato central. En definiciones debe distinguir alta, edición, inactivación, reactivación y baja con versión. En opciones debe conservar el ID y cambios de etiqueta, orden o estado. En asociaciones, el ID de categoría, alta/retirada y obligatoriedad anterior/nueva. En valores, producto, atributo, valor o IDs de opción anteriores/nuevos y paso a histórico. Los cambios de estado del producto reutilizan los eventos vigentes, con correlación común en lotes. Los nombres técnicos de eventos quedan para el diseño de HU-010.2. Actores y permisos provienen del contexto efectivo.

Control documental del 27/11/2026. Se comprobaron 8 decisiones, 16 criterios, los tres subhitos y sus vínculos. Se compararon los 8 SHA-256 activos y 13 históricos con sus manifiestos, incluidos los bytes preexistentes de V8. HEAD e índice se conservaron y `git diff --check` devolvió 0. Los cambios previos de código y pruebas de HU-008 permanecen intactos. V9, la ejecución de pruebas y los cambios de implementación quedan fuera de este corte.

### CODEX-DESIGN-EP03-003 — Diseño físico de HU-010.1

**27/11/2026 · DESIGN_READY_WITH_CONDITIONS.** Se propone una tabla de revisiones de valores con vigencia única, FK discriminadas, evidencia relacional duradera de opciones usadas e historial protegido. La transición futura V8→V9 exige conciliación transaccional y staging solo de migrador con mapeos autorizados. La revisión secuencial de `qa_concurrency` confirmó que el diseño corregido carece de hallazgos críticos o altos abiertos para persistencia aislada. El diagnóstico de datos, la delimitación VARIANT, los ensayos en temporal y el corte operativo posterior conservan condiciones explícitas. [Diseño, QA y matriz HU010-R01–R06](CommerceCore_Diseno_Tecnico_HU010.md#10-revisión-independiente-y-resolución).

HU-010.1 espera aprobación de las decisiones físicas A1–A4 y autorización expresa. Su alcance propuesto comprende V9, modelo tipado, historia, catálogo RBAC y ACL técnicas con pruebas aisladas. HU-010.2/.3 mantienen gates propios. La futura entrada en servicio exige escritor compatible y guardas integradas de ACTIVE y Audit. En este corte se preservaron los 8 hashes activos y 13 históricos y el índice vacío. Se realizaron solo verificaciones documentales.

### CODEX-IMPL-EP03-003 — Gate 0 de HU-010.1

El responsable aprobó A1–A4 y las precisiones de entrada el 27/11/2026. HU-010.1 queda autorizada en infraestructura desechable, con V9 candidata bajo `src/test/resources/db/hu010-candidate`. La ubicación operativa de `DatabaseStartup` sigue en `classpath:db/migration` y el histórico conserva su ubicación. No se concederá EXECUTE de mutación a runtime. Preflight en `main`, HEAD `db946ac6c739c01fbaa31c5e31ed323419ea15e1`, índice vacío y verificación de 8 hashes activos y 13 históricos. Java 21.0.6 y Maven 3.9.11. La evidencia de HU-008 es histórica. [Diseño aprobado para el corte aislado](CommerceCore_Diseno_Tecnico_HU010.md).

### CODEX-IMPL-EP03-003 — HU-010.1 verificación técnica

Gate 4 concluyó con estado **`HU010_1_TECHNICALLY_VERIFIED`**, limitado a persistencia tipada aislada. V9 permaneció en `src/test/resources/db/hu010-candidate/V9__typed_catalog_attributes.sql`, sin promoción al Flyway activo ni acceso a bases persistentes. SHA-256 final V9: `8e9a7cc81278a80ffc15742b0e5e82bdd24732b7960bc5937dda4f2452960a3c`; V8 preexistente: `c1675850f5147fa28eba8019cd853215d6ee33c354c3382de97b826d89893002`. Gate 0 reportó los ocho hashes activos y trece históricos verificados; las migraciones anteriores permanecieron intactas.

Evidencia reportada: JDK 21.0.6, Maven 3.9.11 y PostgreSQL temporal 18.7. La ejecución focal del implementador fue 54/54 (17 candidatas + 37 regresiones). Tras resolver hallazgos, la suite candidata quedó en 19 casos; QA independiente ejecutó 19/19 con exit 0. Se registraron siete aplicaciones V9 confirmadas, trece abortos esperados con V8 preservada y cuatro reejecuciones idempotentes sin pendientes. Cobertura única pertinente: 56 (19 candidatas + 37 regresiones distintas); los 216 casos de HU-008 son evidencia histórica, no sumada. Comando QA: `mvn -o '-Dquarkus.datasource.devservices.enabled=false' '-Dtest=Hu010CandidateTest' test`.

Hallazgos corregidos antes del dictamen: error SQL `42601` en diagnóstico; fixture que esperaba `23503` cuando la restricción diferida produjo `23001`; CAS para contendientes con la misma versión; comprobación de ACL de actualización por columna; y sanitización/conteo de diagnósticos. La corrida final observó contención con mecanismos PostgreSQL y confirmó que la operación perdedora no deja una revisión residual. Dictamen independiente QA: **FAVORABLE**, sin hallazgos críticos/altos abiertos para HU-010.1 aislada.

No se ejecutó Failsafe ni regresión integral `clean verify`; no se verificaron servicios/endpoints de HU-010.2, guardas de activación/Audit de HU-010.3, mapeos con datos operativos, promoción ni aceptación independiente del propietario. Persisten los gates HU-010.2/.3, datos/mapeos y habilitación operativa. Este dictamen no declara HU-010 completa ni autoriza el siguiente incremento.

### CODEX-IMPL-EP03-003 — Gate 0 HU-010.2

**Autorización:** ATTR-D01–D08 y A1–A4 ratificadas; cierre técnico de HU-010.1 aceptado; HU-010.2 autorizada solo en infraestructura aislada. OBS-HU010-001–006 aprobadas como observaciones a resolver, no como defectos ya corregidos. Se excluyen HU-010.3, producción/datos persistentes, promoción de V9, commits, push y despliegues. WIP 1. No iniciar antes de resolver los bloqueos registrados en el diseño técnico.

**Preflight:** `main` HEAD `db946ac6c739c01fbaa31c5e31ed323419ea15e1`; índice inicialmente vacío; 26 modificados y cuatro no rastreados preservados. Ocho migraciones activas, trece históricas y V9 candidata contrastadas con manifiestos. V8 SHA-256 `c1675850f5147fa28eba8019cd853215d6ee33c354c3382de97b826d89893002`; V9 `8e9a7cc81278a80ffc15742b0e5e82bdd24732b7960bc5937dda4f2452960a3c`. Java 21.0.6, Maven 3.9.11, Flyway 12.0.0, Docker 29.9.3, PostgreSQL temporal 18.7; Keycloak 26.7.4 local disponible, no iniciado.

**Revisión secuencial, solo lectura:** `senior_developer` y luego `qa_concurrency` confirmaron OBS-001 y OBS-004. `hu010_write_value` (V9 líneas 652–729) tiene un `p_id`, aplica CAS/incremento obligatorio por éxito y devuelve UUID de revisión o NULL también al retirar. Dos escrituras con v rechazan la segunda y revierten si se propaga; llamadas encadenadas v, v+1 confirman v+2 aun en la misma JTA. MULTI_SELECT cubre opciones de un solo atributo. `JdbcProductStore.update` incrementa versión también. OBS-001 es alto y bloqueante para una operación lógica multiatributo: elevar decisión técnica expresa entre candidata complementaria limitada a pruebas (lista de cambios, un CAS v→v+1, historial y Audit en JTA) y recorte aprobado a un valor por operación con pendientes explícitos. Sin decisión no iniciar implementación afectada; no modificar SQL ni usar DML directo.

OBS-003 está pendiente como contrato JSON tipado y OpenAPI: INTEGER/DECIMAL como cadenas exactas, boolean/fecha/UUID y conjunto, más distinción PATCH entre omisión y retirada. No se considera implementado por la prueba SQL.

OBS-004 es alta y bloqueante para el contrato de errores: `P0001` y el mismo mensaje/Raise en V9 líneas 550–552 y 666–668 agrupan ausencia, versión, estado, ARCHIVED y VARIANT; hay ramas que agrupan opciones no disponibles. Propuesta: relectura estricta después del lock y diagnósticos SQL estructurados para causas residuales, con fallback sanitizado para desconocidos. No se presume necesario cambiar V9 para mapear causas distinguibles en la aplicación.

**Ejecución focalizada acreditada:** `mvn -q '-Dquarkus.datasource.devservices.enabled=false' '-Dtest=Hu010CandidateTest#finiteExactTypedValuesAndPhysicalGuards+valueWritersShareCatalogLockAndUsePostLockTime' test`, salida 0; Surefire 2/2, cero fallos/errores/omisiones. V9 candidata en Testcontainers y fixtures de escritura con rol acotado. Acredita precisión, guardas físicas, contención/lock y, junto con inspección, CAS individual y rollback SQL de valor. No acredita batch, API/RBAC, fallo real de Audit ni regresión nueva. No se suman 19/19 ni 56 previos ni 216 históricos.

| Observación | Estado Gate 0 | Evidencia/pendiente |
|---|---|---|
| OBS-001 | Alta, bloqueante | Semántica de versionamiento de solicitud multiatributo requiere decisión técnica expresa. |
| OBS-002 | Pendiente dinámico | Lecturas y privilegios temporales: gates posteriores. |
| OBS-003 | Pendiente dinámico | JSON tipado, PATCH y contrato OpenAPI: gates posteriores. |
| OBS-004 | Alta, bloqueante | Diagnóstico preciso/sanitizado requiere decisión técnica expresa sobre casos agrupados. |
| OBS-005 | Pendiente dinámico | Rollback ante fallo real de Audit: evidencia futura. |
| OBS-006 | Pendiente dinámico | Aislamiento V8/V9, endpoints y no activación ordinaria: evidencia futura. |

**Dictamen:** `HU010_2_BLOCKED`; gates 1–5 sin iniciar. HU-010.1 conserva su cierre técnico aislado y aceptación independiente pendiente. Referencias: [diseño, contratos propuestos y hallazgos](CommerceCore_Diseno_Tecnico_HU010.md#codex-impl-ep03-003--gate-0-hu-0102), [matriz de trazabilidad](../security/trazabilidad-refinamiento.md#codex-impl-ep03-003--hu-0102--gate-0).

### CODEX-IMPL-EP03-003-R1 — Verificación técnica

Dictamen `HU010_2_R1_TECHNICALLY_VERIFIED`; QA independiente final 8/8 focal, y 19/19 regresión V9 del implementador reutilizada por QA: 27 pruebas únicas, cero fallos, errores u omisiones. No hay críticos/altos abiertos para R1 aislada. Esto no es aceptación funcional integral ni habilita gates 1–5, HU-010.3, promoción V9/V10, Java/Audit o datos persistentes. A5–A8 y el contrato SQL/CAS/diagnóstico constan en el [diseño técnico](CommerceCore_Diseno_Tecnico_HU010.md#codex-impl-ep03-003-r1--contrato-técnico-y-cierre); Los criterios R1-CA01–12 y sus evidencias están en [trazabilidad](../security/trazabilidad-refinamiento.md#hu-0102-r1--matriz-de-evidencia).

Entorno reportado: Java 21.0.6, Maven 3.9.11, Flyway 12.0.0, PostgreSQL 18.7 temporal. Focal: `mvn -q '-Dquarkus.datasource.devservices.enabled=false' '-Dtest=Hu010CandidateTest#r1*' test`; regresión selector: `'-Dtest=Hu010CandidateTest,!Hu010CandidateTest#r1*'`. `target/surefire-reports/com.commercecore.diaz.catalog.infrastructure.persistence.Hu010CandidateTest.txt` se sobrescribe por corrida y al cierre refleja QA focal final; no se guardan artefactos extra.

Corte Git documentado: HEAD de entrada `db946ac6c739c01fbaa31c5e31ed323419ea15e1`; cambió durante la ejecución mediante operación externa a `3a6fa25a38d5d1634a1540e264532e8bcf669589`. Estado inicial índice vacío, 26 modificados y cuatro no rastreados preservados; árbol previo a documentos limpio. Contraste reportado de 22 SQL y preexistentes, salvo test R1 enriquecido. Esta tarea no atribuye commit/push ni altera lo externo. Hashes: V10 `8e37b02676bc8a30a3d23beebc3c83bbdc6fedfedb4804733990d4249dc7427d`, V9 `8e9a7cc81278a80ffc15742b0e5e82bdd24732b7960bc5937dda4f2452960a3c`, prueba `a910e34cf48d6ed95e33ac69a2fb30884966e1282cb6208bef34d65fa3192ac1`.

### CODEX-IMPL-EP03-003-R2 — verificación técnica

Dictamen reportado: `HU010_2_TECHNICALLY_VERIFIED`, solo integración candidata aislada de .2; QA independiente FAVORABLE, sin críticos/altos abiertos. No es aceptación funcional integral ni habilitación de producción. Corte aceptado: HEAD inicial/final `3a6fa25a38d5d1634a1540e264532e8bcf669589`, índice inicial vacío, 23 SHA certificados sin cambios. Entorno temporal reportado: Java 21.0.6, PostgreSQL 18.7 y Keycloak 26.7.4.

El responsable aceptó explícitamente el cierre técnico R1 y autorizó continuar R2 WIP1 en aislamiento; la aceptación de R1 no equivale a aceptación funcional de HU-010.

El implementador original registró 16/16 focal y regresión ordinaria V8 4/4. QA inicial registró 16/16 antes de la interrupción. QA descubrió una brecha OpenAPI: 14/19 operaciones sin 200, esquemas huérfanos, nulabilidad ausente y objetos no estrictos. Tras corregir `AttributeResource.java`, `AttributeJson.java` y `Hu010R2HttpTest.java`, implementador y QA independiente ejecutaron los mismos tres métodos finales, 3/3 cada uno, cero fallos/errores/omitidos. Cobertura única QA: 16 casos, compuestos por 13 casos vigentes reutilizados de la corrida inicial y tres métodos corregidos reejecutados; la corrida inicial no se suma de nuevo y los tres métodos del implementador no se duplican. Cuatro regresiones V8 van aparte; R1/V9 permanece separado. No se repiten suites.

El QA contrastó 19 éxitos HTTP documentados (14×200, 2×201, 3×204), diez cuerpos de solicitud cerrados, siete tipos, `GET current` nullable y `PATCH revisionId` UUID/null. Selector focal final: `Hu010R2HttpTest#isolatedRouteRequiresOidcAndCreatesDefinitionOnV10+typedBatchUsesOneVersionAndPreservesExactValuesAndOmittedRevisions+optionsKeepHistoricalUsageAndOnlyAllowUnselectedActiveOptionsForNewAssignments`; puerto aleatorio. El focal inicial usó `mvn -q '-Dquarkus.datasource.devservices.enabled=false' '-Dquarkus.keycloak.devservices.enabled=false' '-Dtest=AttributeContractTest,Hu010R2HttpTest,Hu010R2OrdinaryRoutesTest' test`. Evidencia OpenAPI emitida por separado con `commercecore.hu010.openapi.evidence-dir`.

Evidencias referenciadas por tipo, preservando salidas: `implementacion/focal-verificacion`, `implementacion/regresion-v8`, `implementacion/openapi-correccion/serializacion`, `implementacion/artefacto-ordinario/inspeccion.txt`, `qa/focal-final`, `qa/openapi-final` y `r1-qa-reference`. QA probó rollback real de Audit posterior al primer evento, contención PID, revocación, separación tenant y ACL de no-owner sobre cinco vistas; no DML directo ni acceso a archivo/staging. No atribuir cobertura HTTP a versión de opción (SQL R1). OBS-R1-001–004 quedan resueltas en el alcance señalado; no son OBS-HU010-001–006.

CA01/02 se apoyan en persistencia previa; CA08 sigue en .3; CA09/10/11/14/15 solo tienen guardas transversales parciales para .3; CA12 corresponde a G; CA16 mantiene pendiente regresión integral y JAR del hito. Permanece limitada la retirada de asociación que dejaría producto vigente huérfano en no archivado. .3, G, aceptación funcional y entrada en servicio siguen pendientes. No se declara HU-010 completa.

### CODEX-DESIGN-EP03-004 — Preflight y diseño de HU-010.3

**30/11/2026 · `HU010_3_DESIGN_READY_WITH_CONDITIONS`.** El responsable aceptó los cierres técnicos de HU-010.1 y HU-010.2 R1/R2. Aprobó OBS-R2-001–006 y autorizó solo diseño. Preflight en `main`, HEAD `3a6fa25a38d5d1634a1540e264532e8bcf669589`, índice vacío, seis documentos modificados, 14 Java R2 no rastreados y 23 hashes SQL coincidentes. Se preservaron esos Java y la evidencia existente. [Diseño, escritores y decisiones](CommerceCore_Diseno_Tecnico_HU010.md#codex-design-ep03-004--integración-transversal-hu-0103) · [CA01–16](../security/trazabilidad-refinamiento.md#hu-0103--cobertura-prevista-y-gates).

Secuencia candidata U1 artefacto/guardas de arranque, U2 V11 y PATCH de un CAS, U3 escritores transversales/retirada/versión/Audit, U4 QA integral temporal. Cada paso tiene autorización independiente y criterios de salida. QA independiente revisó de forma estática; decisiones H0103-D01–D06 pendientes en los gates indicados. Antes de `clean` futuro preservar y cotejar informes sin secretos fuera de `target`. Rol operativo, datos/mapeos, promoción y entrada en servicio tienen gates posteriores. G/H/I conservan sus límites. No se ejecutó Maven, pruebas, contenedores, migraciones ni bases de datos.
