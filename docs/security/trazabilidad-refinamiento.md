# Trazabilidad CODEX-013D.2-REF

Fuentes revisadas: CC-ACT-2026-11-17-01 y CC-DOC-002-REF-01, facilitadas por el usuario el 17/11/2026. Sus decisiones funcionales confirmadas se distinguen de las historias y nombres de permiso propuestos. La solicitud posterior autoriza expresamente una lista vacía de escalones, que el acta anterior dejaba pendiente.

Estado vigente según [documento maestro](../refinamiento/CC-REF-MASTER_2026-11-17.md). El registro posterior a la tabla conserva la evidencia histórica de tareas anteriores.

| Requisito | Evidencia y estado vigente |
|---|---|
| DF-006/007, HU-020, A.4 | V5, `PriceSchedule`, servicio, JDBC, seis operaciones. Contrato OpenAPI servido y regresión de A.4 aprobados en el corte anterior a V6. |
| DF-016/031/034, B | V6, modalidad al alta, unidad base, configuración individual y cotización decimal verificadas en pruebas focalizadas. Ejecución excepcional pendiente de confirmación del acta. |
| DF-017/032/033, C | V7, moneda inicial, tasas y evidencia de conversión verificadas. Cuatro pruebas focalizadas aprobadas, incluidas actualización V6→V7, OpenAPI servido, rollback y aislamiento. Cambio excepcional pendiente. |
| DF-007/018/021, HU-021, D | V8 y API administrativa implementadas sobre `product`. Cuatro pruebas focalizadas aprobadas el 17/11/2026 a las 17:55 PET, incluida migración histórica. Visibilidad efectiva pendiente de G y revisión arquitectónica pendiente. |
| DF-019/025/025A/029/030, HU-009, E | V9 y V10, servicio transaccional, endpoints HTTP, conflictos estructurados y autorización verificados mediante E.1–E.4.2. Siete pruebas de concurrencia/atomicidad aprobaron con PostgreSQL temporal. E queda verificada técnicamente; aceptación independiente y regresión integral pendientes. |
| Maestro DF-010–014 / E.2.2 | V10 y representación de indicadores implementadas. Dos pruebas focalizadas aprobadas el 17/11/2026 a las 22:00 PET, con edición autenticada de producto publicado y oculto y comparación comercial V9–V10; instalación desde cero verificada en ejecución anterior. E.2.2 verificada. |
| Maestro DF-025/025A/029/030, E.2.3 | `ProductAdministration.changeStatus`, escritura optimista por lote y auditoría correlacionada. 16 pruebas focalizadas aprobadas el 17/11/2026 a las 22:18 PET, incluidas ocho de persistencia. Verificados permiso, aislamiento, estados, variantes, despublicación, preservación comercial y rollback al fallar la segunda auditoría. E.4 reutilizó el caso de rollback de auditoría. Los bloqueos de suspensión y revocación siguen en H e I. La auditoría transversal de intentos rechazados se mantiene pendiente como requisito de v0.3. |
| Maestro DF-025/025A/029/030, E.3.1 | PATCH individual y POST masivo con Bearer y permiso PRODUCT_STATUS_UPDATE en el servicio. Dos pruebas aprobadas el 17/11/2026 a las 22:30 PET con PostgreSQL y Keycloak temporales. Verificados UUID de correlación y auditoría, rechazos HTTP, protección del PATCH genérico y OpenAPI servido. |
| Maestro DF-025/025A/029/030, E.3.2 | Conflictos tipados en 409 de Problem Details, incluidas las variantes bloqueantes. Ocho pruebas de persistencia y tres HTTP/OpenAPI aprobadas el 17/11/2026 con PostgreSQL y Keycloak temporales. Verificados el 404 indistinguible, la ausencia de escrituras y auditoría de transición tras rechazos, el HTTP 200 previo y el esquema 409 servido. E.4 conserva la cobertura exhaustiva de concurrencia. |
| Maestro DF-019/025/025A/029/030, E.4.1 | Ambas rutas verificadas con tokens reales de Keycloak y PostgreSQL temporal. Autorización comercial específica y revocación previa, membresía y estados de cuenta y empresa, rechazo de tokens, 25 pares de estados por ruta, publicación e historial, motivos, versiones, archivado explícito, 404 indistinguible, integridad tras rechazos y auditoría correlacionada. E.3.1 y E.3.2 acreditan IDs duplicados, protección del PATCH genérico, conflictos 409, lote mixto y OpenAPI. Tres métodos focalizados aprobados a las 23:16 PET del 17/11/2026 y dos revisados aprobados a las 23:18 PET, sin fallos, errores ni omisiones. E.4.1 verificada técnicamente. Aceptación independiente pendiente. Véase [plan y comandos](../refinamiento/plan-ejecucion.md#e41--integración-http-autorización-y-aislamiento). |
| Maestro DF-025/025A/029/030, E.4.2 | Siete pruebas con PostgreSQL 18.7 temporal V1–V10, aprobadas el 17/11/2026 a las 23:30 PET, cero fallos, errores y omisiones. Incluyeron carreras CDI de transiciones y lotes solapados, archivado frente a creación/cambio de variantes en ambos órdenes, escrituras de producto, venta y coste, y conflicto defensivo de versión externa que acreditó `CONCURRENT_MODIFICATION` con rollback. Las carreras naturales de aplicación dieron `VERSION_CONFLICT` por serialización del bloqueo. Se confirmó espera de bloqueos con `pg_locks` y `pg_blocking_pids` y límites finitos. Se reutilizó el rollback de auditoría de E.2.3. No cubre toda permutación de lectores/escritores de Catalog ni es verificación HTTP. E.4.2 verificada técnicamente; aceptación independiente y regresión integral pendientes. Véase [plan y comando](../refinamiento/plan-ejecucion.md#e42--concurrencia-y-atomicidad). |
| E.5, CC-ORCHESTRATOR-PILOT-001 | Cierre técnico registrado con evidencias de E.1 a E.4.2. Pendientes: revisión de seguridad del registro de JWT temporal observado en E.4.1, coordinación de carreras de suspensión y revocación en H e I, auditoría transversal de rechazos, regresión integral y aceptación independiente. Véase [cierre técnico](../refinamiento/plan-ejecucion.md#e5--cierre-técnico-y-trazabilidad). |
| QA-E-001, QA-002.2/002.4 | Catalog comprueba autorización, estado de tenant y cuenta antes y después del bloqueo; la visibilidad por tenant se comprueba antes y se revalida en la transacción. QA-002.2 aprobó cuatro pruebas unitarias y siete integraciones focalizadas. QA-002.4 verificó independientemente 404 sin esperar el bloqueo para solicitudes no autorizadas, 409 para conflictos autorizados, revalidación tras revocación observada durante espera, aislamiento y rollback/auditoría. No se declara resuelta la coordinación transversal de H/I ni la ventana hasta commit. Véase [plan y evidencia](../refinamiento/plan-ejecucion.md#qa-0022--autorización-antes-del-bloqueo-de-catalog). |
| QA-E-003, QA-002.3/002.4 | Quarkus registró un JWT temporal tras un fallo de resolución de clave de un token de otro realm durante E.4.1. QA-002.3 aplicó logging OIDC selectivo y un evento fijo sanitizado sin cambiar el BOM. Aprobaron cuatro pruebas focalizadas. QA-002.4 aprobó ocho casos OIDC sintéticos y verificó en memoria y en Surefire la ausencia de token, payload y sujeto en registros capturados, las respuestas 401 y el desafío Bearer. La configuración efectiva y los destinos externos de producción quedan pendientes de verificación. Véase [plan y evidencia](../refinamiento/plan-ejecucion.md#qa-0023--mitigación-selectiva-de-registros-oidc). |
| QA-E-002, QA-002.5/F.1.3 | En QA-002.5 quedó pendiente de definición. Cerrado técnicamente en F.1.3 con la evidencia de DF-049 y DF-050. |
| QA-E-004, QA-002.5 | Pendiente. No se halló ficha con definición, criterios ni evidencia en el plan o matriz consultados; no se atribuye contenido ni estado funcional. |
| QA-002.4, Gate 2 | 14 pruebas aprobadas el 18/11/2026, cero fallos, errores u omisiones: 3 HTTP/autorización, 3 persistencia y 8 OIDC con emisor sintético. Incluyó contención del bloqueo, revocación durante espera, 404/409, OIDC y rollback. `git diff --check` satisfactorio. No cubre coordinación transversal H/I ni todos los sinks de logging productivos. Véase [comando y resultados](../refinamiento/plan-ejecucion.md#qa-0024--verificación-independiente-de-seguridad-y-concurrencia). |
| QA-002.5 | Cierre documental asentado el 18/11/2026. QA-E-002/004 y regresión integral quedan pendientes; el registro no equivale a aceptación independiente del arquitecto ni certificación de producción. La verificación focalizada del incremento E no se amplía a H, I o F. Véase [plan](../refinamiento/plan-ejecucion.md#qa-0025--cierre-documental). |
| DF-010–014/020/025A, HU-022A/B, F | Publicación, ocultamiento, republicación y lotes aprobados. F.0 consolida DF-037–DF-046. F.1.1 y F.1.2 verificadas técnicamente. F.1.3 y publicación pendientes. Véase [plan F.1.2](../refinamiento/plan-ejecucion.md#f12--administración-de-configuración-de-catalog). |
| DF-041/045, ADR-018, F.1.1 | V11 y contratos internos `CatalogSettingsInitialization` y `CatalogSettingsQuery`. Migración vacía y V10→V11 verificadas, fraccionamiento empresarial preservado y centralizado en Catalog. Alta compatible y transaccional con límites positivos, aislamiento y rollback integral acreditados. Catorce casos focalizados aprobados tras corregir el fixture de migración. |
| DF-047/048, ADR-018, F.1.2 | V12 registra READ y UPDATE sin concesiones automáticas. GET con lectura y PATCH con condición conjunta TENANT_ADMIN y UPDATE, revalidada bajo bloqueo. El recibo no divulga valores. Nueve casos focalizados aprobados, incluidos seis HTTP repetidos en el árbol final, con cero fallos, errores u omisiones. Verificados 404/409, aislamiento, versión optimista y auditoría atómica con rollback. Aprovisionamiento definitivo en I y coordinación hasta el commit en H e I pendientes. Véase [plan y evidencia](../refinamiento/plan-ejecucion.md#f12--administración-de-configuración-de-catalog). |
| DF-037/038/039/040/044, F | Indicadores de agrupador y variante, conflictos sin modificación exitosa, lotes homogéneos y contrato de publicación registrados. F.1.4, F.2 y F.3 implementarán estos criterios. F.4.1 y F.4.2 aportarán evidencia funcional y de concurrencia. La visibilidad efectiva corresponde a G. |
| DF-051/052, F.1.4 | V13 registra los tres permisos sin concesiones. Contrato de acción y selección, matriz de historial, motivos, IDs y versiones verificados con dos pruebas unitarias. Instalación desde cero y actualización V12→V13 verificadas en PostgreSQL temporal con dos pruebas. F.2 conserva la resolución transaccional y F.3 las rutas HTTP. |
| DF-037/038/039/046/051/052, QA-E-001, F.2.1 | `ProductAdministration.changePublication` verifica el permiso específico, el estado y la pertenencia antes y después del bloqueo empresarial. Seis pruebas aprobaron el 18/11/2026 con PostgreSQL temporal. Acreditaron las tres acciones, la independencia de agrupador y variante, el historial, la escritura optimista y sus conflictos tipados, el aislamiento, la auditoría y su rollback. El flujo exitoso volvió a aprobar con un permiso efectivo por acción junto con una prueba de auditoría de E. `CONCURRENT_MODIFICATION` se comprobó mediante una escritura defensiva de cero filas. F.2.1 verificado técnicamente. Contrato HTTP en F.3, carreras y contención exhaustivas en F.4.2 y coordinación transversal en H e I. Véase [plan y comandos](../refinamiento/plan-ejecucion.md#f21--servicio-transaccional-de-publicación-individual). |
| DF-040/041/043/046/049/051/052, QA-E-001, F.2.2 | `ProductAdministration.changePublications` comparte el flujo individual y aplica el límite vigente por acción bajo el bloqueo tras revalidar permisos y pertenencia. Seis casos del lote, seis regresiones individuales y tres pruebas de orden del bloqueo aprobaron el 18/11/2026, sin fallos, errores ni omisiones. Se acreditaron autorización, aislamiento, precedencia de errores en el servicio, conflictos agrupados, versiones, correlación común y rollback completo ante fallo de la segunda escritura o auditoría. F.2.2 verificado técnicamente. F.2.3 requiere aprobación expresa. Contrato HTTP en F.3, carreras exhaustivas en F.4.2 y coordinación transversal en H e I. Véase [plan y comandos](../refinamiento/plan-ejecucion.md#f22--publicación-masiva-transaccional). |
| DF-037–052, F.2.3 | Revisión integrada de la implementación y evidencias de F.2.1 y F.2.2, con reglas compartidas y autorización por acción. Se reutilizaron las pruebas existentes y se inspeccionaron escritura, auditoría y migraciones. Inventario respaldado por inspección, sin prueba específica. Precedencia acreditada en el servicio. `git diff --check` satisfactorio. F.2 cerrado técnicamente; F.3, F.4.1, F.4.2, F.5, coordinación H/I y aceptación independiente pendientes. Véase [plan](../refinamiento/plan-ejecucion.md#f23--revisión-integrada-y-cierre-técnico-de-f2). |
| DF-044/050/051/052, F.3 | Endpoints individual y masivo implementados. Una prueba HTTP focalizada aprobó con PostgreSQL y Keycloak temporales el 18/11/2026. F.3 permanece parcial mientras se verifica el 404 indistinguible, el 500 sanitizado, la precedencia HTTP completa y los esquemas OpenAPI. Véase [plan](../refinamiento/plan-ejecucion.md#f3--endpoints-rest-de-publicación-verificación-parcial). |
| DF-044/049/050, F.3 cierre | Tres pruebas focalizadas aprobadas el 18/11/2026, sin fallos, errores ni omisiones. Acreditan 404 indistinguible, precedencia mediante condiciones simultáneas, 500 sanitizado y rollback ante fallo de auditoría, y esquemas OpenAPI de publicación. `git diff --check` satisfactorio. F.3 cerrado técnicamente; F.4.1 requiere aprobación expresa. Véase [evidencia](../refinamiento/plan-ejecucion.md#f3--verificación-de-cierre). |
| DF-037/038/039/040/041/043/044/051/052, F.4.1 | Dos pruebas HTTP focalizadas aprobadas el 18/11/2026 con PostgreSQL y Keycloak temporales, sin fallos, errores ni omisiones. Cubren acciones e historial, estados, permisos por acción, lotes, límites, motivos, conflictos, auditoría e independencia de agrupador y variante. Aislamiento y rollback reutilizan F.3. Inventario basado en inspección ante ausencia de soporte. Las pruebas usan administrador de plataforma con permisos comerciales empresariales explícitos; aceptación independiente pendiente. F.4.1 verificado técnicamente; F.4.2 requiere aprobación expresa. Véase [plan](../refinamiento/plan-ejecucion.md#f41--qa-funcional-http-de-publicación). |
| DF-037–052, F.4.1 consolidado | Matriz por decisión en el plan, con evidencias de F.1.1–F.4.1 y pendientes de G, presentación y concurrencia. El 18/11/2026 aprobaron dos pruebas adicionales sin fallos, errores ni omisiones: actor comercial con permisos específicos y auditoría por acción, y regresión HTTP de las dos rutas de estado de E. F.4.2 requiere aprobación expresa. Véase [matriz y comando](../refinamiento/plan-ejecucion.md#f41--matriz-consolidada-y-regresión-de-e). |
| DF-039/040/041/044/046/048/051/052, QA-E-001, F.4.2 | Siete pruebas aprobadas el 18/11/2026 con PostgreSQL temporal, cero fallos, errores y omisiones. Acreditan publicación sobre la misma versión, ambos órdenes con estado, lote y reducción de límite, lotes superpuestos, revocación en espera e independencia de bloqueos entre empresas. Se comprobaron versiones, historial, ausencia de escrituras parciales, auditorías y correlación. El rollback ante fallo de escritura o auditoría reutiliza F.2.2. `git diff --check` satisfactorio. Coordinación transversal hasta commit pendiente en H e I. F.4.2 verificado técnicamente y F.5 pendiente de aprobación expresa. Véase [órdenes, resultados y comando](../refinamiento/plan-ejecucion.md#f42--concurrencia-y-atomicidad-de-publicación). |
| DF-037–052, F.5 | Matriz por decisión consolidada en el plan; subhitos F.0–F.4.2 y migraciones V11–V13 vinculados a evidencia focalizada. F cerrado técnicamente, sin aceptación independiente. Pendientes: regresión integral, QA-E-004, logging efectivo de producción y coordinación transversal H/I; G y modo presentación conservan su alcance diferido. No se repitieron pruebas en F.5. Véase [cierre y límites](../refinamiento/plan-ejecucion.md#f5--cierre-técnico-del-incremento-f). |
| OBS-001–005, HU-005/009/017/018/019/020/021/022A/022B/025–027 | Resueltas documentalmente: permisos separados de publicación, costos con RBAC explícito, tablas públicas independientes aprobadas para diseño futuro en G, nomenclatura DIF y addendum único. F mantiene cierre técnico histórico sin aceptación independiente; G y aprovisionamiento I pendientes. Véase [acta y matriz](../refinamiento/CommerceCore_Acta_Refinamiento_2026-11-18.md). |
| DF-041/043/045/046, E/F | F.1.1 y F.1.2 verificaron persistencia y administración. F.1.3 verificó el límite de cambios de estado y los motivos de E. Los límites de publicación y su uso permanecen en los hitos de publicación. |
| DF-049/050, QA-E-002, F.1.3 | Límite vigente leído bajo bloqueo, precedencia 401/400/404/422/409, motivo normalizado y error 422 tipado. Se conserva el 404 indistinguible, el 409 agrupado y el desafío Bearer. Veinte casos focalizados acreditados, incluidos los dos órdenes de concurrencia y el rollback. QA-E-002 cerrado técnicamente. Seguimiento transversal para errores preenrutamiento y respuestas del framework o proxy fuera de los manejadores. Véase [plan y pruebas](../refinamiento/plan-ejecucion.md#f13--límites-masivos-y-motivos-en-e). |
| DF-042 | Configuración empresarial, activación por sesión y filtrado backend con RBAC aprobados. Implementación pendiente en historia independiente fuera de F. |
| DF-008/009/021/022/023, G | Catálogo por slug, lista blanca y reglas de visibilidad aprobados. Implementación pendiente. |
| DF-015/024/025, HU-023/023A/024, H | Suspensión y recuperación por plataforma, lectura y exportación excepcional aprobadas. Implementación pendiente. |
| DF-026/035/036, I | Perfiles y concesión auditada aprobados. Implementación pendiente. |

## Registro histórico anterior al maestro

CODEX-013D.2-REF-A añade pruebas de límites, validación, concurrencia de versión y un recorrido autenticado en el artefacto empaquetado. La suite cubre aislamiento de permisos, concurrencia con cotización y rollback de auditoría; una prueba focalizada comprobó la confidencialidad del error con un coste configurado. La descripción OpenAPI de cuerpos y respuestas sigue pendiente. La concesión de los permisos nuevos a empresas existentes requiere un futuro caso de uso auditado de plataforma.

## Diagnóstico CODEX-013D.2-REF-FULL

La instrucción posterior aprueba recuperar el catálogo al reactivar una empresa respetando los indicadores individuales; sustituye la decisión anteriormente pendiente. No hay implementación de dicha recuperación ni de los incrementos B–G. La nomenclatura y transición de datos históricos, el tratamiento de variantes y los perfiles definitivos siguen pendientes de decisión.

La tabla V5 admite `minimum_quantity numeric(18,3)` mientras el dominio exige `long` y el adaptador utiliza `longValueExact()`. Una fila externa fraccionaria produce error operacional; la API actual acepta solamente cantidades enteras. Antes de admitir fracciones se necesita una decisión comercial y un cambio coordinado, sin reinterpretar datos ni modificar V5.

`tenant.currency_code` puede diferir del valor predeterminado `PEN` de `product.currency_code`. La creación actual de producto no copia la moneda empresarial. Por tanto, no se debe interpretar ese valor como política monetaria aprobada: queda pendiente definir la moneda del producto y la migración o corrección correspondiente antes de habilitar operaciones comerciales multimoneda.

La concesión de permisos de costes y escalones requiere una operación explícita, limitada a perfiles preaprobados y auditada de plataforma. Los perfiles actuales no otorgan esos permisos automáticamente; TENANT_ADMIN debe conservar sus tres permisos exactos. No se ha implementado este mecanismo.

## Punto de control de continuación

Se añadieron anotaciones OpenAPI de respuestas y cuerpos para las rutas de precios. El comportamiento de negocio no se modificó. Antes de dar A.1 por terminado, verificar el esquema OpenAPI generado y completar las pruebas positivas de permisos individuales sobre productos editables. La prueba de concurrencia con configuraciones diferentes fue aprobada en la ejecución focalizada anterior. B–G permanecen pendientes; la exportación final debe generarse después de las pruebas integrales, no confundirla con el compendio anterior. La política monetaria y las cantidades fraccionarias requieren definición; se mantiene V5 sin modificación.

## CODEX-013D.2-REF-A.2 — evidencia parcial

El 17/11/2026 `clean test` terminó con 90 pruebas Surefire aprobadas; `clean verify -DskipITs=false` terminó con 90 Surefire y 3 Failsafe aprobadas, sin omisiones. La prueba HTTP ejercita los cinco permisos aisladamente sobre un producto editable e incluye `/quote`; las pruebas existentes cubren actualizaciones de venta concurrentes, cotización concurrente y fallo de auditoría. El documento OpenAPI servido se comprobó para las seis rutas, códigos seleccionados, seguridad Bearer y esquemas de solicitud.

Queda pendiente verificar de forma exhaustiva los esquemas de respuesta y contenido de error de todas las operaciones, y probar explícitamente modificación simultánea de precio y coste con la misma versión. Por tanto A.1 no se declara cerrado. La incidencia de cierre de Failsafe permanece documentada y no se considera resuelta por BUILD SUCCESS.

## CODEX-013D.2-REF-A.3 — avance

Se añadió una carrera entre la modificación de venta y la de coste con la misma versión; comprueba una sola respuesta 204, una 409, una sola versión adicional y una auditoría del campo de la operación ganadora. `clean test` terminó con BUILD SUCCESS el 17/11/2026. Una primera ejecución de `verify` falló por una aserción de prueba que buscaba el importe en todo el JSON; se corrigió para consultar el campo exacto. La revisión exhaustiva de tipos, campos obligatorios y nulabilidad del OpenAPI generado sigue pendiente, por lo que no se declara cerrado A.3.

Ejecución posterior a la corrección: `clean test` y `clean verify "-DskipITs=false"` terminaron con BUILD SUCCESS el 17/11/2026. La segunda ejecución reportó 90 pruebas Surefire y 3 Failsafe, sin fallos, errores ni omisiones. La carrera entre venta y coste pasó; la verificación exhaustiva de tipos, obligatoriedad y nulabilidad de OpenAPI permanece pendiente. El mensaje conocido de salida del proceso Failsafe no se considera resuelto.

## Decisiones DF-016 a DF-023: punto de control

El documento CODEX-013D.2-REF-FULL aportado por el usuario aprueba cantidades fraccionarias con doble habilitación y tres decimales, moneda comercial por empresa, costes extranjeros, variantes, estados y reglas de publicación y catálogo. Estas decisiones sustituyen la incertidumbre anterior sobre cantidades; no están implementadas todavía. La habilitación de fracciones requiere cambios coordinados en tenant, producto, umbrales, cotización, autorización y migración posterior a V5. No se deben convertir ni redondear registros históricos automáticamente.

Continúan pendientes los perfiles y su concesión, impuestos, agrupación entre variantes, motivos y transiciones adicionales. No hay evidencia de implementación o QA de los incrementos B–H. Se añadieron metadatos de campos requeridos y anulables a los DTO documentales de precios; queda por contrastar el OpenAPI servido y la regresión completa.

## CODEX-013D.2-REF-A.4 — verificación parcial

El 17/11/2026 se corrigió la documentación de los errores 401, 500 y 503 para declarar Problem Details y se documentó `quantity` como entero positivo. La prueba `openApiDocumentsAdministrativeEndpointsAndBearer` comprueba las seis rutas, Bearer, presencia de esquemas exitosos, Problem Details y ausencia de contenido en 204. No verifica exhaustivamente propiedades, obligatoriedad, nulabilidad, formatos ni restricciones; por ello A.4 sigue incompleta. `clean test` y `clean verify "-DskipITs=false"` finalizaron con código 0; verify registró 90 Surefire y 3 Failsafe sin fallos, errores ni omisiones. La incidencia de cierre Failsafe continúa abierta según failsafe-windows.md.


## Maestro, A.4

El OpenAPI 3.1 servido pasó la prueba `openApiDocumentsAdministrativeEndpointsAndBearer` el 17/11/2026 a las 13:24 PET (1 prueba, 0 fallos, 0 errores, 0 omitidas, salida 0). La matriz por operación está en [precios-api.md](precios-api.md). Se trasladó el 409 a las dos escrituras y la cotización, se documentaron los UUID y se corrigió el límite monetario que el generador redondeaba mediante un límite exclusivo equivalente.

El 17/11/2026, sobre el corte A.4 previo a V6, clean test terminó a las 13:27 PET con 90 Surefire y clean verify con Failsafe habilitado terminó a las 13:33 PET con 90 Surefire y 3 Failsafe. Ambos devolvieron 0, sin fallos, errores ni omisiones. Se reprodujo el código 1 del hijo de Failsafe y se aisló el mismo código con Process.destroy() sobre un hijo Java en Windows. El cierre ordenado sigue pendiente de instrumentación. git diff --check pasó.

## Maestro, B en implementación

V6 añade la modalidad empresarial inmutable desde el mantenimiento ordinario y las columnas de unidad base y modalidad individual. El alta admite fractionalQuantitiesEnabled y conserva el comportamiento entero para clientes anteriores. Se usa UNIT para representar el recuento genérico preexistente sin cambiar su valor, importe o unidad inferida. La prueba de actualización parte de V5 y comprueba que un escalón fraccionario histórico conserva su valor y los importes. La ejecución focalizada de migración y alta está en curso. Consultar el [plan persistente](../refinamiento/plan-ejecucion.md).

V6 y el alta pasaron dos pruebas focalizadas el 17/11/2026 a las 13:37 PET, con salida 0. El corte posterior incorpora la doble habilitación para cotizar y escribir umbrales, unidad base por SKU y protección de las modificaciones de unidad o modalidad individual. La prueba de ese corte está en curso. El registro de CC-PROC-001 sigue sujeto a la confirmación del diseño del acta que pide el maestro.

El corte ordinario de B pasó siete pruebas focalizadas el 17/11/2026 a las 13:45 PET: cero fallos, errores u omisiones y salida 0. Se probaron las cuatro combinaciones de habilitación, entrada numéricamente entera con escala decimal, precisión, umbral exacto, persistencia, protección de unidad, conservación V5→V6 y contrato OpenAPI servido. CC-PROC-001 sigue pendiente de confirmación del registro de acta.

## Maestro, C en implementación

V7 agrega tasas de cambio y la evidencia de adquisición. El alta usa PEN por defecto, los productos nuevos heredan moneda empresarial y los discrepantes históricos se conservan y quedan bloqueados para nuevas escrituras monetarias y cotizaciones. Las tasas tienen permisos separados. El coste guarda el importe de origen, el actor y la tasa aplicada en una única transacción con su auditoría. Verificación en curso. Véase el [plan persistente](../refinamiento/plan-ejecucion.md).

La prueba de conversión de C, la regresión de precios y la actualización V6→V7 pasaron en el corte 1218. El OpenAPI falló al describir una fecha del coste. Tras corregir los DTO de transporte, la repetición está en curso en la sesión 11361.

### C — evidencia posterior

La sesión 11361 terminó con un fallo de prueba por un `$ref` del UUID del actor. Tras resolver la referencia, la sesión 5339 terminó a las 14:04 PET del 17/11/2026 con salida 0. Pasaron las cuatro pruebas focalizadas, sin omisiones. Incluyen el contrato servido, el cambio de V6 a V7, la regresión de precios y el aislamiento y rollback de coste y tasas con PostgreSQL y Keycloak temporales.

### D — evidencia focalizada

`mvnw.cmd -B -Dtest=ProductPricingV5MigrationTest,OidcPlatformAuthorizationTest#variantsHaveIndependentPricesAndScopedProductManagement+simpleProductsHttpOptimisticLockAndTenantIsolation+openApiDocumentsAdministrativeEndpointsAndBearer test` terminó el 17/11/2026 a las 17:55 PET con salida 0 y cuatro pruebas aprobadas, sin fallos, errores ni omisiones. La prueba HTTP cubre SKU y combinaciones independientes, precios, costes y escalones por variante, padre incompatible o ajeno, agrupador sin precio, búsqueda, versiones y auditoría. La prueba migratoria comprueba la conservación de datos históricos y restricciones SQL de aislamiento, padre, combinación y agrupador. El ensayo anterior falló por esperar el campo `total` en una respuesta cuyo contrato contiene cantidad y precio unitario. Se corrigió esa expectativa y la repetición pasó. Pendientes la regresión integral, la revisión arquitectónica y la visibilidad pública de G.


### CODEX-REF-EP02-002

HU-005 (01–10), HU-004–006 (11–15), HU-029/031 (16–20) y HU-030 (21–25) se trazan al [acta y matriz canónicas](../refinamiento/CommerceCore_Acta_Refinamiento_EP02_002.md). Las definiciones 01–24 están aprobadas funcionalmente y la 25 solo en principios; faltan diseño técnico, contraste e implementación donde corresponda. EP-02 permanece abierta. F mantiene su cierre técnico anterior sujeto a aceptación independiente.


### CODEX-REF-EP03-001

HU-007 categorías (01–05), HU-008 productos simples (06–10), HU-009 consultas/estados (11–20) y HU-010 atributos (21–31): refinamiento funcional aprobado. [Acta EP03-001](../refinamiento/CommerceCore_Acta_Refinamiento_EP03_001.md) incorpora EP03-002, que recuperó los numerales individuales 11–20 y campos de categoría, y registra criterios futuros y brechas. CATEGORY_* y ATTRIBUTE_* conservan la matriz funcional de EP02-002; publicación mantiene los tres permisos independientes. Contraste técnico y aceptación independiente pendientes. EP-04 sigue para refinamiento.


### CODEX-REF-EP04-001

HU-011 (EP04-01–10), HU-012 (EP04-11–21), HU-013 (EP04-22–28) y HU-021 (EP04-29–43): refinamiento funcional aprobado, 43/43. [Acta canónica](../refinamiento/CommerceCore_Acta_Refinamiento_EP04_001.md) relaciona cada requisito con contraste técnico y criterios de aceptación futuros. V1 y V8 aportan estructuras parciales; no acreditan el alcance completo. Diferencias y diseño G/OBS-003 pendientes de revisión. Cierre técnico y aceptación independiente pendientes. EP-09 sigue para refinamiento.

**EP04-002:** OBS-006 (HU-021/EP04-32), OBS-007 (HU-012/EP04-14/15/19), OBS-008 (HU-013/EP04-22/23), OBS-009 (HU-012/EP04-16/19 y OBS-003) y OBS-010 (HU-012/EP04-20) resueltas documentalmente en el [acta](../refinamiento/CommerceCore_Acta_Refinamiento_EP04_001.md#registro-de-observaciones-obs-006obs-010--ep04-002). Implementación técnica, pruebas y aceptación independiente pendientes; sin cambios de permisos efectivos. EP-09/HU-020 sigue para refinamiento.


### CODEX-REF-EP09-001 — HU-020

Refinamiento funcional aprobado 31/31 y PT-01–PT-05. [Acta canónica](../refinamiento/CommerceCore_Acta_Refinamiento_EP09_001.md) contiene matriz RBAC, escenarios futuros y contraste de V5–V8. PT-05 sustituye el uso directo de tasa histórica anterior; V7 y JdbcExchangeRateStore aún muestran ese comportamiento histórico. Implementación y contraste definitivo, regresión integral y aceptación independiente pendientes. No se ejecutaron pruebas para esta consolidación.

**CODEX-DESIGN-EP09-002:** [diseño, matriz y plan incremental](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_002.md) propuestos; DoR parcial por decisiones de esquema, históricos de ocho decimales, contratos, idempotencia y zona. La evidencia de V7 no demuestra identificador de tasa en conversiones anteriores. No se ejecutaron pruebas ni se autorizó implementación.

**CODEX-DOC-EP09-003:** D1–D6 aprueban conceptualmente B, conservación de V7 sin clasificación, contratos con tipo, idempotencia, zona IANA y evidencia inmutable. [Matriz individual y diseño físico propuesto](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md); [ADR-019 propuesto](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md). Sustituye las dudas conceptuales del registro anterior; diseño físico, migración, contratos y DoR permanecen en revisión. P1–P5 no autorizados; no hay pruebas nuevas.

**CODEX-DOC-EP09-004:** D1–D6 y OBS-EP09-011–019 aprobadas; [matriz individual e inventario](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md) documentan evidencias parciales, brechas, responsables y pruebas futuras. OBS-013 modifica PT-03 para nuevas tasas a seis decimales HALF_UP; V7 permanece intacta. ADR-019 y diseño físico esperan aprobación final; P1–P5 no autorizados y P1 no acredita PT-05. Sin pruebas ejecutadas.

### CODEX-DOC-EP09-005 — matriz R1-01–R1-07

Decisiones conceptuales aprobadas por el Líder Técnico el 24/11/2026. Los objetos y controles PostgreSQL permanecen propuestos y no verificados en una base. La especificación y escenarios están en [EP09-003](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md); roles y triggers propuestos, en [catálogo PostgreSQL](postgresql-roles-privilegios-triggers.md).

| ID | Requisito | Decisión | Objeto/control | Hito | Prueba prevista | Estado | Evidencia |
|---|---|---|---|---|---|---|---|
| R1-01 | Identidad con revisión vigente | FK compuesta diferible, puntero NOT NULL, alta de identidad y primera revisión atómica | `rate_day` / `rate_revision` | P1 | Fallos de inserción/commit, huérfana y referencia cruzada | Aprobado conceptualmente; diseño físico propuesto; implementación y verificación pendientes | Aprobación 24/11/2026; EP09-003 §R1 |
| R1-02 | Procedencia verificable | FK tenant-scoped a día y revisión; mismo tenant/par/tipo; fecha origen menor; valor preservado | columnas de origen en `rate_revision` | Estructura P1; flujo P2 | origen cruzado, fecha igual/futura, par/tipo distinto, corrección de origen | Aprobado conceptualmente; implementación y verificación pendientes | Aprobación 24/11/2026; EP09-003 §R1 |
| R1-03 | Procedencia acotada a P1 | dos campos nullable emparejados; no workflow/copy_request/idempotencia en P1 | CHECK/FK propuestos | P1/P2 | ambos nulos/presentes; casos de restricción | Aprobado conceptualmente; P2 diferido | Aprobación 24/11/2026; EP09-003 §R1 |
| R1-04 | Correcciones sin sobrescritura | CAS `expectedVersion`, bloqueo Catalog pertinente, revisión/puntero/auditoría atómicos; CAS fallido revierte | `version`, revisión, puntero y recorder | P1/P2; H/I independiente | dos correcciones, versión obsoleta, fallo de auditoría, orden de locks | Aprobado conceptualmente; implementación y verificación pendientes | Aprobación 24/11/2026; EP09-003 §R1 |
| R1-05 | Protección de evidencia | runtime separado de migrador/owner/admin; runtime sin UPDATE/DELETE/TRUNCATE de revisiones; privilegios y triggers complementarios | roles, grants, funciones, triggers propuestos | P1; Audit separado | grants heredados/SET ROLE, mutación, truncate, DDL y bypass | Aprobado conceptualmente; ningún rol/grant/trigger creado | Aprobación 24/11/2026; catálogo PostgreSQL §roles/triggers |
| R1-06 | Auditoría completa y atómica | tenant, actor real, autorización, instante, IP, módulo, acción, entidad, revisiones, valores, correlation y resultado | contrato lógico Audit; no supone nuevas columnas globales | P1 tasa; Audit según autorización propia | rollback ante recorder fallido, IP/proxy, ausencia, secretos, correlation | Aprobado conceptualmente; diseño físico y verificación pendientes | Aprobación 24/11/2026; EP09-003 §Auditoría |
| R1-07 | Conflictos e idempotencia | duplicado no sobrescribe; stale correction conflictúa; copia idéntica idempotente previa autorización; clave con cuerpo distinto conflictúa; conversión exige tasa exacta | constraint/CAS; copy_request solo P2 | P2/P3 | duplicado, stale, reintento igual/distinto, destino ocupado, autorización revocada, tasa ausente | Aprobado conceptualmente; contratos/códigos pendientes | Aprobación 24/11/2026; EP09-003 §R1 |

P1 no incluye `copy_request`, `cost_conversion_history` ni ampliación global de Audit; H/I y G mantienen independencia. No hay resultados de prueba nuevos en este hito documental. ADR-019 sigue pendiente de aprobación física final, Flyway de decisión y P1 no autorizado.

### CODEX-DESIGN-DB-002 — matriz de decisiones vigentes

Este corte sustituye la propuesta aditiva para la nueva línea base y amplía P1 para implementar Audit. Preserva las decisiones y las evidencias de cada corte anterior. Los resultados de prueba siguientes son criterios previstos.

| ID | Decisión aprobada y rastro previo | Control propuesto / evidencia actual | Hito y prueba prevista |
|---|---|---|---|
| OBS-EP09-020 | Separar PostgreSQL, RBAC y asignación. R1-05/V4. | [Matriz de roles y ownership](postgresql-roles-privilegios-triggers.md#e6--matriz-vigente-para-revisión-de-privilegios-y-ownership). V2/V5/V7/V9/V12/V13 registran códigos y V4 mantiene tres permisos canónicos. | P1 grants efectivos, dueños y no bypass ordinario. I asignaciones explícitas. |
| OBS-EP09-021 | Audit real, atómico y centralizado en P1. Amplía alcance anterior R1-06. | [Escritor común y recorders existentes](audit-centralizado-p1.md#integración-java-propuesta-y-evidencia-estática). Cinco INSERT actuales con contratos distintos. | P1 persistencia, contexto y rollback ante fallo real. P2 reutiliza. |
| OBS-EP09-022 | Tipos, nulabilidad y constraints de tasas. D1/D2, OBS-011–014, R1-01–03. | [Diccionario P1](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md#diseño-físico-p1--obs-ep09-022023). V7 mantiene legado sin tipo. | P1 primera revisión, aislamiento, escala, NaN, identidad y procedencia. |
| OBS-EP09-023 | Corrección crea revisión consecutiva. R1-04. | [Controles de avance](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md#avance-monotónico-e-integridad-al-commit). CAS y guardas inmediata/diferidas. | P1 secuencia, conflicto, salto, retroceso, revisión extra y rollback. |
| OBS-EP09-024 | Inventariar todo V1–V13 y controles propuestos. | [Inventario estático y mecanismos](postgresql-roles-privilegios-triggers.md#inventario-estático-de-v1v13). Ocho triggers, seis funciones y un DO no persistente de V4. | P1 equivalencia y pruebas independientes de grants, triggers, constraints y carreras. |
| OBS-EP09-025 | Una tabla general, `audit_event`, con evidencia de contexto. R1-06/HU-019. | [Contrato de Audit](audit-centralizado-p1.md). Reusa `occurred_at`, actor, ámbito, acción, datos y correlación, y propone contexto, IP, módulo y resultado. | P1 actor empresarial/de plataforma/sistema, proxy confiable, privacidad, ausencia honesta de datos y rollback de negocio. |
| Flyway A | Consolidar nueva línea base integral sin perder datos V7. | [Matriz V1–V13](../refinamiento/CommerceCore_Diseno_Reconstruccion_Flyway_DB_002.md#e8--equivalencia-por-migración). No se comprobó el estado de instalaciones locales. | Comparación efímera, fixtures históricos y autorización específica de la reconstrucción. |

**Estado:** decisiones aprobadas y documentadas. Aplicación, equivalencia dinámica y aceptación pendientes. ADR-019 y línea base pendientes de revisión física. Reconstrucción y P1 no autorizados. `copy_request` corresponde a P2 y `cost_conversion_history` a P3. G/H/I conservan gates separados.

### CODEX-IMPL-P1-001 — diseño físico aprobado y evidencia P1.1

ADR-019 pasa a diseño físico P1 aprobado. [Evidencia P1.1](../refinamiento/CommerceCore_P1_1_Linea_Base_Verificacion.md) vincula OBS-EP09-020 con la prueba de roles/ownership. OBS-021/025 quedan verificadas en su parte física candidata de Audit. La evidencia de integración funcional corresponde a P1.2/P1.3. OBS-022/023 se trazan a integridad, CAS SQL, concurrencia y avance de revisión. OBS-024 se traza a equivalencia de objetos históricos y prueba independiente de guardas. D2 se acredita con paridad de hash y fixtures de valores exactos de siete y ocho decimales. Se mantiene `onOrBefore` y PT-05 conserva gates de P2/P3. P1.1 verificado técnicamente en PostgreSQL temporal. Candidata no activa, aceptación independiente pendiente y P1.2 no autorizado.

### CODEX-IMPL-P1-002 — escritor común Audit

R1-06/OBS-021/025 y HU-019 se vinculan a `AuditEventWriter`, su único INSERT JDBC, los cinco recorders y las comprobaciones en V5 candidato. OBS-020 se contrasta con INSERT sin RETURNING y la lectura comercial existente mediante SELECT de cuatro columnas. [Matriz y evidencia Audit](audit-centralizado-p1.md#p12--contrato-java-y-seguimiento). QA-P1-001 registra el bloqueo de cuentas en Identity que impide acreditar onboarding de extremo a extremo con los grants actuales. QA-P1-002 registra activación conjunta esquema/Java. QA-P1-003 registra proxies/IP. QA-P1-004 registra consulta, retención, archivado, recuperación y eventos distintos de SUCCESS. No se cambia D2 ni se adelanta PT-05. P1.3, P1.4 y aceptación independiente conservan gates separados.

### CODEX-IMPL-P1-002-R1 — QA-P1-001-D01 verificada

OBS-020 y HU-002 se trazan a PG-F10, función Identity con EXECUTE específico y row locks sobre las cuentas solicitadas. Se acreditaron ACL, concurrencia, liberación y revalidación, alta con OIDC y ausencia de nuevos grants funcionales. OBS-021/025 y HU-019 se trazan a cuatro eventos correlacionados de onboarding y rollback por fallo real de la última escritura. OBS-024 incorpora una función persistente y conserva los 15 triggers. [Pruebas del nuevo corte](audit-centralizado-p1.md#qa-p1-001-d01--resolución-y-verificación-r1). P1.2 tiene cierre técnico propuesto, con QA-P1-002–004, P1.3/P1.4 y aceptación independiente pendientes.

### CODEX-IMPL-P1-003 — Trazabilidad de servicios internos de tasas

P1.2 cuenta con cierre técnico favorable confirmado por el Líder Técnico, incluida QA-P1-001. El alcance restante de HU-019 y HU-020 conserva sus propios criterios y aceptación independiente. [Contrato y evidencia ejecutada de P1.3](../refinamiento/CommerceCore_Diseno_Tecnico_EP09_003.md#p13--contrato-interno-de-tasas-tipadas).

| Requisito | Implementación P1.3 | Evidencia focalizada y límite |
|---|---|---|
| HU-020 18/21, PT-01, D1, OBS-022 | Alta con moneda comercial de destino y tipo explícito en la identidad única | Tres tipos en la misma fecha/par, versión 0, revisión 1 y puntero válido. Duplicado rechazado. Gestión REST y consulta tipada pendientes de P2. |
| OBS-013 y PT-03 ratificada | `TypedExchangeRate.normalize` usa BigDecimal y HALF_UP antes del bind | Umbral de cero, límite exacto, desbordamiento por redondeo y valor persistido. |
| HU-020 25/30, OBS-020, R1-04/07 | Permiso existente, pertenencia, bloqueo Catalog, revalidación, row lock y CAS | Esperas observadas en PostgreSQL, revocación, tenant independiente, rechazo sin esperar, versión obsoleta y CAS de cero filas. H/I conservan la coordinación al COMMIT. |
| OBS-014/023, R1-01–04 | Corrección por nueva revisión y avance exclusivo de puntero y versión | Dos transiciones y recuperación de valor histórico con nuevo UUID; historial, identidad y procedencia intactos. P2 conserva el flujo de copia. |
| HU-019, HU-020 29, D6, OBS-021/025, R1-06 | `AuditEventWriter` registra antes/después, actor/ámbito, contexto, instante y correlación en la JTA de mutación | Un evento por éxito. Fallos inmediatos y diferidos revierten datos y eventos. La historia de conversión corresponde a P3; consulta/retención/archivo/recuperación de Audit y resultados no exitosos mantienen alcance separado. |
| D2, OBS-016, PT-05 | Contrato legado y ocho decimales preservados | Fixturas legadas de siete y ocho decimales sin cambios. `onOrBefore` mantiene alcance legado hasta P2/P3. |

### CODEX-QA-P1-004-B — Verificación independiente de P1

D2, OBS-020–025 y R1-01–07 tienen evidencia de 13 casos comparativos Flyway, seis casos Audit/OIDC y 34 casos Catalog sobre la candidata. Se reutilizan 13 casos adicionales de tasas de P1.4-A. QA-P1-002 se reproduce con el Java actual contra V1–V13 por contratos Audit/PG-F10. Se exige un corte coordinado para promover, con prueba del JAR contra esquema y runtime compatibles. Java 21 efectivo pendiente. P1.4 condicionado; P2–P5 pospuestos. [Evidencia y límites](../refinamiento/CommerceCore_QA_P1_4_Verificacion_Independiente.md#codex-qa-p1-004-b--24112026).

### CODEX-QA-P1-004-R1 — Compatibilidad empaquetada

QA-P1-002, OBS-020–025, HU-002 y HU-019 se trazan a la ejecución de 210 casos únicos con Java 21, incluida la equivalencia SQL histórica/candidata y onboarding empaquetado sobre V1–V6. El JAR acreditó OIDC, dos altas, auditoría, `commercecore_runtime`, aislamiento, 503 sin escrituras ante indisponibilidad de PostgreSQL y recuperación posterior. El rollback de Audit comprueba la fila antes de provocar el fallo intencional. Dictamen favorable de P1.4 y cierre técnico propuesto; la promoción coordinada mantiene su gate y no cambia el estado de aceptación de las HU. [Informe R1](../refinamiento/CommerceCore_QA_P1_4_Verificacion_Independiente.md#codex-qa-p1-004-r1--integración-en-java-21).

### CODEX-IMPL-DB-003 — Promoción de Flyway

PROM-D01–D06 se registran en ADR-019. D2 y QA-P1-002 se trazan al histórico V1–V13 preservado, V1–V6 activa y arranque coordinado. `DatabaseStartup` aplica y valida como migrador y separa la ejecución runtime. Equivalencia, permisos efectivos, bloqueo ante historial incompatible y JAR con onboarding/Audit se acreditaron en Java 21 con 210/210 en el corte. La transición persistente sigue pendiente. QA-P1-003/004, G/H/I y P2–P5 conservan sus alcances. HU-007 es la siguiente prioridad con autorización independiente. [Promoción y evidencia](../refinamiento/plan-ejecucion.md#evidencia-de-la-promoción).

### CODEX-IMPL-EP03-001 — Preflight y aprobación del DoR

HU-007 01–04 y EP02-002 definición 07 se contrastaron con V3/V4, los contratos Catalog y Audit y la cobertura previa de categorías. Se registraron los puntos de decisión sobre unicidad y presentación, secundarias de variantes, referencias de atributos y transición RBAC. HU-007 05 conserva su dependencia de G. V7, implementación y QA pendientes de resolver el DoR. [Matriz y alcance](../refinamiento/plan-ejecucion.md#codex-impl-ep03-001--preflight-de-hu-007).

**26/11/2026.** CAT-D01–D06 aprobadas expresamente. CAT-D01/D02 se trazan a unicidad, ciclo, orden y versión. CAT-D03/D04 a asociaciones, dependencias y baja lógica. CAT-D05 a RBAC y CAT-D06 a la migración V7 y preservación del legado. [Decisiones y alcance](../refinamiento/CommerceCore_Acta_Refinamiento_EP03_001.md#hu-007--categorías-definiciones-0105).

### HU-007 · Implementación administrativa

| Definición | Evidencia de implementación | Criterio verificable |
| --- | --- | --- |
| 01 | CategoryAdministrationService y JdbcCategoryStore | Máximo tres niveles, ciclos rechazados y reubicación bajo el bloqueo de Catalog. |
| 02 | V7, CategoryResource y JdbcCategoryStore | Código exacto, unicidad de nombres por padre, orden opcional y CAS de versión. |
| 03 | ProductAdministrationService, JdbcProductStore y claves compuestas de V7 | Clasificación principal y secundaria independiente de CATEGORY_*. Aislamiento y conservación de vínculos inactivos. |
| 04 | CategoryAdministrationService y JdbcCategoryAuditRecorder | Eliminación lógica sin cascadas, protección de referencias vigentes y rollback de negocio junto con Audit. |
| 05 | [Acta EP-03](../refinamiento/CommerceCore_Acta_Refinamiento_EP03_001.md) | Proyección pública independiente pendiente de G. |

Las definiciones 01–04 del alcance administrativo se verificaron con V7, las pruebas HTTP/OIDC, Audit y la regresión acumulada en Java 21. Resultado de Surefire 210/210 y Failsafe 3/3. Se conserva pendiente la aceptación independiente. [Evidencia y comandos](../refinamiento/plan-ejecucion.md#codex-impl-ep03-001--entrega-administrativa-hu-007).

### HU-008 · Preflight administrativo

Las definiciones 06–10 se contrastaron con el alta DRAFT, la clasificación de HU-007, la unicidad de SKU en V3, los permisos de EP02-002 y las rutas monetarias separadas. El inicio de implementación depende de cuatro decisiones sobre el patrón y legado de SKU, la transición a unidad explícita, la marca y los importes iniciales. G conserva la proyección y publicación. Multimedia, atributos configurables, inventario y código de barras conservan sus incrementos. [Contraste y DoR](../refinamiento/plan-ejecucion.md#codex-impl-ep03-002--preflight-de-hu-008).

**DoR aprobado.** PROD-D01 se traza a la definición 07 y al SKU versionado. PROD-D02 y PROD-D03 se trazan a la 06 y a los contratos administrativos. PROD-D04 se traza a las definiciones 09–10 y a los permisos monetarios independientes. La definición 08 conserva su incremento. [Decisiones canónicas](../refinamiento/CommerceCore_Acta_Refinamiento_EP03_001.md).

**Cierre técnico administrativo propuesto.** V8 y el contrato SIMPLE se verificaron mediante migración, HTTP/OpenAPI, concurrencia, fallo real de Audit y pruebas empaquetadas en Java 21. Resultado consolidado 213 casos Surefire y 3 Failsafe aprobados, tras corregir un SKU sintético del fixture de transiciones. La aceptación independiente sigue pendiente. [Resultados y comandos](../refinamiento/plan-ejecucion.md#codex-impl-ep03-002--entrega-administrativa-hu-008).

### HU-010 · Preflight administrativo

Las definiciones 21–31 de EP03-001/002 se contrastaron con V4, la jerarquía V7, el flujo común de transición de productos, Audit y el contrato VARIANT de V3. EP02-002 fija `ATTRIBUTE_READ`, `ATTRIBUTE_CREATE`, `ATTRIBUTE_UPDATE` y `ATTRIBUTE_DELETE` sin privilegios implícitos. El catálogo activo carece de esos códigos. El DoR de V9, las escrituras tipadas y la activación quedan sujetos a la revisión conjunta. G conserva la representación pública, I el aprovisionamiento y HU-021 la evolución de combinaciones. [Matriz por definición](../refinamiento/plan-ejecucion.md#codex-impl-ep03-003--preflight-y-dor-de-hu-010).

**Corte 27/11/2026.** ATTR-D01–D08 cuentan con aprobación funcional y formalización. La compatibilidad se revisó estáticamente y las pruebas de HU-010 quedan previstas. [Reglas aprobadas](../refinamiento/CommerceCore_Acta_Refinamiento_EP03_001.md#hu-010--decisiones-aprobadas-el-27112026) · [Riesgos y dictamen](../refinamiento/plan-ejecucion.md#codex-dor-ep03-003--dictamen-y-gates-de-hu-010).

#### HU-010.1 — evidencia independiente de persistencia aislada

El 27/11/2026 se reportó implementación y revisión independiente de la candidata V9 en PostgreSQL temporal 18.7, JDK 21.0.6. SHA-256 V9 `8e9a7cc81278a80ffc15742b0e5e82bdd24732b7960bc5937dda4f2452960a3c`; V8 preservada `c1675850f5147fa28eba8019cd853215d6ee33c354c3382de97b826d89893002`. QA ejecutó 19/19 casos (Maven exit 0); la corrida focal de implementación registró 54/54, y cobertura única consolidada fue 56 (19 candidatas + 37 pruebas regresivas distintas). Siete aplicaciones candidatas, trece abortos de incompatibilidad y cuatro reejecuciones idempotentes se reportaron con V8 intacta. Dictamen QA FAVORABLE para persistencia aislada. No representa prueba de endpoints, servicios de dominio, activación, operación con datos reales ni aceptación independiente integral. [Informe técnico y límites](../refinamiento/CommerceCore_Diseno_Tecnico_HU010.md#codex-impl-ep03-003--cierre-técnico-hu-0101) · [Comandos y resultados](../refinamiento/plan-ejecucion.md#codex-impl-ep03-003--hu-0101-verificación-técnica).

| Criterio | Evidencia de HU-010.1 | Estado | Pendiente posterior |
|---|---|---|---|
| CA-HU010-01 | Instalación, actualización, mapeos sintéticos, aborto y validación de Flyway en temporal. | VERIFIED_IN_SCOPE | Diagnóstico y mapeos operativos. |
| CA-HU010-02 | FK de pertenencia por tenant y atributo y discriminante de producto. | VERIFIED_IN_SCOPE | Contrato de lectura operativa. |
| CA-HU010-03 | Identidad, unicidad, defaults y protección de código/tipo en SQL. | PARTIALLY_VERIFIED | HTTP y Audit de definición. |
| CA-HU010-04 | Siete tipos y validación exacta fuera del cast. | PARTIALLY_VERIFIED | API, OpenAPI y binding Java. |
| CA-HU010-05 | Selecciones, pertenencia, duplicados, inactivación y baja en SQL. | PARTIALLY_VERIFIED | Contrato y edición funcional. |
| CA-HU010-06 | Protección de opciones usadas en revisiones y archivo V4. | PARTIALLY_VERIFIED | Permiso efectivo del recorrido HTTP. |
| CA-HU010-07 | Conciliación de herencia en la migración. | PARTIALLY_VERIFIED | Resolución efectiva en el dominio. |
| CA-HU010-08 | Sin integración de transiciones en el subhito. | DEFERRED_TO_HU010_3 | Guardas individual y masiva. |
| CA-HU010-09 | Historia física de valores y asociaciones. | PARTIALLY_VERIFIED | Reclasificación y pérdida de aplicabilidad en una transacción funcional. |
| CA-HU010-10 | Lock y CAS físicos. | PARTIALLY_VERIFIED | Cambio de requisito, categoría y estado con validación funcional. |
| CA-HU010-11 | Baja, protección de dependencias e historial en SQL. | PARTIALLY_VERIFIED | Reactivación y guardas de ACTIVE. |
| CA-HU010-12 | Indicadores y CHECK de visibilidad en la candidata. | PARTIALLY_VERIFIED | Contrato administrativo y separación pública en G. |
| CA-HU010-13 | Catálogo, ACL, ausencia de grants automáticos y TENANT_ADMIN. | PARTIALLY_VERIFIED | Permisos efectivos de los recorridos nuevos en .2 y coordinación transversal. |
| CA-HU010-14 | CAS y retirada mediante rutinas. | PARTIALLY_VERIFIED | Omisión frente a retirada en PATCH y guardas. |
| CA-HU010-15 | Audit funcional queda fuera de .1. | DEFERRED_TO_HU010_2 | Eventos y rollback funcional, incluido lote en .3. |
| CA-HU010-16 | Regresión focal de serie activa, histórico y VARIANT. | PARTIALLY_VERIFIED | Regresión integral, Failsafe y JAR en .3. |

Los defectos QA encontrados durante el desarrollo (SQLSTATE `42601`; expectativa de fixture `23503` frente a `23001`; brechas de CAS, ACL por columna y diagnóstico sanitizado) se corrigieron antes de la repetición independiente favorable. No quedan presentados como defectos abiertos. Estado del subhito: **persistencia HU-010.1 verificada técnicamente en aislado; historia HU-010 no cerrada**.

#### Criterios HU-010

La tabla siguiente conserva las especificaciones de prueba. El estado de ejecución de HU-010.1 figura en la matriz de evidencia anterior. Toda verificación SQL usa PostgreSQL temporal. Las mutaciones HTTP se verifican con permisos explícitos, runtime y dos tenants cuando corresponda. Se comprueba la conservación de filas, versiones y auditorías exitosas tras cada rechazo. Los identificadores CA-HU010 se limitan a estos criterios y no renumeran reglas ni historias.

| Criterio | Decisión y regla | Escenario positivo | Escenario negativo | Aislamiento, autorización y concurrencia | Evidencia futura y subhito |
|---|---|---|---|---|---|
| CA-HU010-01 | D01 · 21–24, 26, 29 · migración compatible | Migrar TEXT, BOOLEAN y DATE válidos y NUMBER/OPTION con mapeo autorizado, conservando UUID, valores y vínculos. | Datos incompatibles, duplicados por tenant, ausencia de mapeo necesario y ACTIVE incompatible abortan V9. | Migrador separado de runtime. Identificar tenant y fila. Sin correcciones parciales. | Flyway limpio y V8→V9, comparación antes/después y rollback SQL · HU-010.1. |
| CA-HU010-02 | D01 · 21, 24, 26 · integridad referencial | Asociar productos, categorías, atributos y opciones del mismo tenant. Definición sin categoría se conserva sin aplicabilidad. | Rechazar FK cruzadas y una opción de otro atributo del mismo tenant. | Restricciones físicas probadas como runtime. Sin acceso a datos ajenos. | Casos directos de FK y diagnóstico · HU-010.1. |
| CA-HU010-03 | D02 · 22, 28–30 · alta e identidad | Mismo código en empresas diferentes y nombres repetidos admitidos. Alta ACTIVE, versión 0, interna, filtro apagado. | Rechazar código inválido, duplicado del mismo tenant, reutilización tras baja, orden negativo y edición de código o tipo aun sin datos. | ATTRIBUTE_CREATE/UPDATE separados. Dos altas concurrentes del mismo código dejan una fila. | Persistencia y HTTP con versión y Audit · HU-010.1 y .2. |
| CA-HU010-04 | D03 · 23 · siete tipos y unidad | Persistir los siete tipos, incluidos Long límite y decimal `999999999999.999999` como cadenas en REST. | Rechazar desbordamiento, más de seis decimales, NaN, infinito, texto vacío, fecha inválida, tipo incompatible y unidad en BOOLEAN. | PRODUCT_UPDATE sobre producto propio. El rechazo conserva versión y valor. | Límites SQL/Java, HTTP y OpenAPI de cadenas y UUID · HU-010.1 y .2. |
| CA-HU010-05 | D04 · 26, 28–29 · opciones | Usar opción del atributo, conservar una referencia inactiva, editar etiqueta y retirar selección con conjunto vacío. | Rechazar opción ajena, inexistente, duplicada, inactiva al asignar o reseleccionar y etiqueta repetida por caso. | Estado y pertenencia revalidados con el lock. Alternar escritura de opción y asignación. | HTTP/SQL y snapshots de opciones y valores · HU-010.2. |
| CA-HU010-06 | D04, D07 · 28–29 · baja de opción | Baja lógica de opción nunca usada con ATTRIBUTE_DELETE. | Rechazar baja de opción vigente o usada históricamente tras retirar la última selección. | Evidencia de uso y baja coordinadas en la misma transacción por tenant. | FK, historial y dos transacciones independientes · HU-010.1 y .2. |
| CA-HU010-07 | D05 · 24–25 · herencia | Nivel 1 obligatorio, nivel 2 opcional y producto en nivel 3. Duplicados por distintas rutas producen una entrada obligatoria. Secundaria aporta opcional. | Hija o secundaria no reducen ni elevan indebidamente la obligación. Eliminadas salen del cálculo y ajenas se rechazan. | ATTRIBUTE_UPDATE para asociaciones y PRODUCT_READ para características. Clasificación existente inactiva conserva reglas. | Casos de resolución por UUID, matriz principal/secundaria y dos tenants · HU-010.2. |
| CA-HU010-08 | D06 · 25 · activación | Guardar DRAFT/INACTIVE incompleto. Activar con valores completos en ambos recorridos y reactivar tras completar. | Activación o reactivación incompleta, incluido un elemento de un lote, revierte estados, versiones y Audit del conjunto. | PRODUCT_STATUS_UPDATE, tenant activo y autorización antes/después de lock. | HTTP individual/masivo y persistencia atómica · HU-010.3. |
| CA-HU010-09 | D06, D07 · 24–25, 29 · reclasificación | Cambiar categoría y completar valores juntos. Conservación histórica de valores que pierdan alcance. | Rechazar reclasificación principal o secundaria, o retirada de valor, si deja un ACTIVE incumpliendo. Un valor histórico no se restaura ni completa una obligación. | PRODUCT_UPDATE y CAS de producto. Lock y resultado final compartidos. | HTTP/SQL de reubicación, reasignación y rollback · HU-010.2 y .3. |
| CA-HU010-10 | D06 · 24–25 · cambios de requisitos | Agregar opcional, completar valores y pasar a obligatorio. Trasladar subárbol comprobando activos afectados. | Aumento de obligatoriedad, traslado, retirada de asociación o reactivación que provoque incumplimiento se rechaza íntegramente. | ATTRIBUTE_UPDATE o CATEGORY_UPDATE según operación. Dos transacciones prueban activación frente a cambio de requisito. | PostgreSQL con contención observada y resultado final coherente · HU-010.3. |
| CA-HU010-11 | D07 · 28–29 · estado y dependencias | Inactivar conserva valores y referencias vigentes. Baja lógica permitida con referencias exclusivamente históricas, de archivados o categorías eliminadas. | Impedir asignación nueva a inactivo, reactivación incompatible, baja con vínculos vigentes y reversión de DELETED. | ATTRIBUTE_UPDATE/DELETE. Evaluación de dependencias tras lock, preservando efectos de CAT-D04. | Historial comprobable y ausencia de cascada destructiva · HU-010.1 a .3. |
| CA-HU010-12 | D02, D07 · 30 · visibilidad | Alta interna sin filtro. Guardar una configuración de atributo público con filtro. | Rechazar habilitar filtro público para atributo interno y cualquier propagación automática al catálogo público. | ATTRIBUTE_CREATE/UPDATE. Aplicación del filtro y PENDIENTE_PUBLICACION corresponden a G. | Metadata administrativa y regresión de separación pública · HU-010.2 y .3. |
| CA-HU010-13 | D08 · 21, 26, 31 · autorización | Concesión explícita permite la operación exacta. PRODUCT_READ consulta características y PRODUCT_UPDATE elige opciones existentes. | Sin permiso específico se deniega. PRODUCT_UPDATE no administra definiciones u opciones; TENANT_ADMIN y plataforma no reciben capacidades comerciales implícitas. | Comparar plantillas y 3 permisos protegidos. Probar otro tenant y revocación durante espera. | ACL, RBAC, OIDC y pruebas de contrato · HU-010.1 a .3. |
| CA-HU010-14 | D08 · 31 · versión y semántica de PATCH | Omitir conserva valores, retirada explícita válida los retira y cambios de definición incrementan su versión sin actualizar masivamente productos. | Una edición obsoleta de producto u opción se rechaza. Retirar un obligatorio de ACTIVE revierte. | CAS de ambos agregados y lock común. Verificar dos escrituras sobre una versión. | OpenAPI, SQL y transacciones independientes · HU-010.2 y .3. |
| CA-HU010-15 | D08 · 21, 28–29, 31 · auditoría | Registrar antes/después, actor, tenant, acción y correlación de definición, opción, asociación, valor y estado. | Fallo PostgreSQL en Audit revierte negocio e historia, también un fallo posterior en lote. | Audit transaccional y alcance tenant. Los rechazos carecen de eventos exitosos residuales. | Pruebas con runtime y fallo SQL real · HU-010.2 y .3. |
| CA-HU010-16 | D01, D03, D08 · 27 · regresión | Mantener alta de producto, SKU/unidad HU-008, jerarquía y baja HU-007, contrato VARIANT y unicidad vigente. | Una regresión HTTP, de esquema, seguridad o combinaciones bloquea el DoD. | Comparar histórico, V8 y futura V9 en temporal. Conservar los 216 casos anteriores y separar nuevos. | Regresión Java 21 Surefire/Failsafe y JAR temporal · HU-010.3. |

**Antecedente de diseño físico · 27/11/2026.** La propuesta enlaza CA-HU010-01–16 con V9, historial y presencia efectiva, FK compuestas, restricciones de runtime, escritores y corte coordinado. `qa_concurrency` revisó el diseño en modo de solo lectura. Resultado `DESIGN_READY_WITH_CONDITIONS`; las verificaciones siguen previstas y HU-010.1 espera aprobación y autorización. [Cobertura y casos adicionales](../refinamiento/CommerceCore_Diseno_Tecnico_HU010.md#8-verificación-prevista) · [Revisión independiente](../refinamiento/CommerceCore_Diseno_Tecnico_HU010.md#10-revisión-independiente-y-resolución).

**Autorización de HU-010.1 · 27/11/2026.** A1–A4 y precisiones aprobadas para candidata aislada. CA-HU010-01–16 conservan la verificación por evidencia; la autorización no habilita HU-010.2/.3, mapeos operativos, promoción ni entrada en servicio. [Gate 0](../refinamiento/plan-ejecucion.md#codex-impl-ep03-003--gate-0-de-hu-0101).

### CODEX-IMPL-EP03-003 — HU-010.2 · Gate 0

Ratificación ATTR-D01–D08/A1–A4, aceptación del cierre técnico .1 y autorización aislada de .2; OBS-001–006 aceptadas como observaciones. Exclusiones vigentes: .3, producción/datos persistentes, promoción, commits, push y despliegues. Corte y evidencia completa en [plan persistente](../refinamiento/plan-ejecucion.md#codex-impl-ep03-003--gate-0-hu-0102) y [diseño técnico](../refinamiento/CommerceCore_Diseno_Tecnico_HU010.md#codex-impl-ep03-003--gate-0-hu-0102).

| CA-HU010 | Estado tras evidencia de .1 y Gate 0 de .2 | Trazabilidad para siguiente gate |
|---|---|---|
| 01 | VERIFIED_IN_SCOPE para escenarios temporales de migración; no datos operativos | Mapeos/diagnóstico operativo no autorizado. |
| 02 | VERIFIED_IN_SCOPE para restricciones físicas cubiertas | Lectura operativa/tenant scope pendiente. |
| 03 | PARTIALLY_VERIFIED | HTTP, Audit y concurrencia del agregado. |
| 04 | PARTIALLY_VERIFIED | API, OpenAPI y binding Java pendientes. |
| 05 | PARTIALLY_VERIFIED | Contrato y edición funcional pendientes. |
| 06 | PARTIALLY_VERIFIED | Permisos efectivos del recorrido pendiente. |
| 07 | PARTIALLY_VERIFIED | Resolución de herencia en dominio pendiente. |
| 08 | DEFERRED_TO_HU010_3 | Guardas individual/masiva fuera de .2. |
| 09 | PARTIALLY_VERIFIED | Operación con reclasificación corresponde a integración futura; no diseñar segundo bump. |
| 10 | PARTIALLY_VERIFIED | Transacciones funcionales y contención pendientes. |
| 11 | PARTIALLY_VERIFIED | Reactivación y guardas pendientes. |
| 12 | PARTIALLY_VERIFIED | Contrato administrativo; proyección pública sigue en G. |
| 13 | PARTIALLY_VERIFIED | RBAC/API con tenant y revocación pendientes. |
| 14 | PARTIALLY_VERIFIED | Semántica de PATCH/versión pendiente, bloqueada por OBS-001 en lote. |
| 15 | DEFERRED_TO_HU010_2 | Audit funcional; rollback real todavía no probado. |
| 16 | PARTIALLY_VERIFIED | Regresión integral/Failsafe/JAR no ejecutados en este corte. |

**Evidencia nueva, acotada:** prueba focal `Hu010CandidateTest#finiteExactTypedValuesAndPhysicalGuards+valueWritersShareCatalogLockAndUsePostLockTime`, salida 0, 2/2, cero fallos/errores/omisiones; dos bases desechables con V1–V8 más V9 candidata y escrituras con rol temporal por firma. Acredita rollback SQL de valor, no rollback por fallo real de Audit; tampoco acredita batch, API/RBAC ni regresión nueva. Se conserva separada de resultados anteriores 19/19, 56 únicos y 216 históricos.

**Defectos/riesgos y decisión pendiente:** OBS-001 alto bloqueante porque la rutina V9 acepta un único `p_id` y cada éxito incrementa CAS; dos valores encadenados consumen dos versiones aun en una JTA. OBS-004 alto bloqueante porque V9 agrupa bajo `P0001` y mensaje idéntico varias causas. OBS-003 mantiene pendiente el JSON tipado, PATCH y OpenAPI. OBS-002, OBS-005 y OBS-006 requieren evidencia dinámica. El detalle y las propuestas están en el diseño técnico. Dictamen `HU010_2_BLOCKED`; gates 1–5 sin iniciar. Sin aceptar QA independiente ni declarar HU-010 completa.

### HU-010.2 R1 — matriz de evidencia

Dictamen `HU010_2_R1_TECHNICALLY_VERIFIED`. QA independiente volvió a ejecutar el focal final 8/8; regresión V9 19/19 por implementador, reutilizada por QA. Total 27 casos únicos, cero fallos, errores u omisiones. No hay críticos/altos abiertos para el alcance aislado. Esto no acepta funcionalmente HU-010 completa. Focal implementador 8/8. Ambiente: Java 21.0.6, Maven 3.9.11, Flyway 12.0.0 y PostgreSQL temporal 18.7. Comandos y corte Git en el [plan persistente](../refinamiento/plan-ejecucion.md#codex-impl-ep03-003-r1--verificación-técnica); contratos en el [diseño](../refinamiento/CommerceCore_Diseno_Tecnico_HU010.md#codex-impl-ep03-003-r1--contrato-técnico-y-cierre).

| ID | Criterio / evidencia comprobable | Resultado |
|---|---|---|
| R1-CA01 | Instalación limpia V1→V10 y actualización V9→V10 con legado; UUID, historia y versión preservados, checksums intactos; Flyway validate y cero pendientes. | Cumplido en bases temporales. |
| R1-CA02 | Trigger observó exactamente un UPDATE de versión v1→2 para el cambio lógico multiatributo. | Cumplido en focal. |
| R1-CA03 | Asignación, retirada y omisión: historia creada/cerrada según contrato; omisión conserva. | Cumplido en focal. |
| R1-CA04 | Fallo real en segundo INSERT produjo SQLSTATE P7501; CAS cero produjo CC106; rollback total de la operación. | Cumplido en focal. |
| R1-CA05 | Duplicados, cruce de tenant, opción ajena, producto ARCHIVED y VARIANT cubiertos. | Cumplido en focal. |
| R1-CA06 | Siete tipos, precisión numérica, snapshots, opciones inactivas e instante común cubiertos. | Cumplido en focal. |
| R1-CA07 | `pg_locks`/`pg_blocking_pids` observó contención; perdedor recibió CC102. | Cumplido en focal. |
| R1-CA08 | Otro tenant, rollback que libera lock, timeout 55P03 y READ COMMITTED cubiertos. | Cumplido en focal. |
| R1-CA09 | Códigos y DETAIL, restricciones identificadas y propagación de SQL inesperado cubiertos. | Cumplido en focal. |
| R1-CA10 | ACL PUBLIC/runtime/heredadas/auxiliares, DML directo, staging y archivo examinados/verificados en candidata. | Cumplido en focal. |
| R1-CA11 | Regresión V9: 19 casos con target 9; V8 ordinario separado. QA reutilizó el resultado vigente. | Cumplido, sin duplicar conteo: 19 únicos. |
| R1-CA12 | 22 hashes preexistentes preservados y `git diff --check` con salida 0. | Cumplido en corte informado. |

Riesgos y decisiones pendientes: no iniciar ni autorizar gates 1–5 ni .3; no promover V9/V10, integrar Java/Audit ni operar con datos persistentes. Java/HTTP/RBAC y aceptación funcional integral quedan fuera del alcance, así como cierre de HU-010. El informe Surefire es efímero y se sobrescribe por ejecución; no se preservó copia ni se generaron artefactos adicionales. SHA-256 reportados: V10 `8e37b02676bc8a30a3d23beebc3c83bbdc6fedfedb4804733990d4249dc7427d`, V9 `8e9a7cc81278a80ffc15742b0e5e82bdd24732b7960bc5937dda4f2452960a3c`, prueba `a910e34cf48d6ed95e33ac69a2fb30884966e1282cb6208bef34d65fa3192ac1`.

### HU-010.2 R2 — matriz de evidencia

Dictamen reportado `HU010_2_TECHNICALLY_VERIFIED`, limitado a integración candidata aislada; QA independiente FAVORABLE sin críticos/altos abiertos en ese alcance. No es aceptación funcional de HU-010 ni certificación de producción. HEAD inicial/final informado `3a6fa25a38d5d1634a1540e264532e8bcf669589`, índice inicial vacío, 23 SHA certificados sin cambios. Ambiente temporal: Java 21.0.6, PostgreSQL 18.7, Keycloak 26.7.4.

| Evidencia R2 | Resultado comprobable reportado | Alcance/limitación |
|---|---|---|
| Implementación original | 16/16 focal; regresión ordinaria V8 4/4. | Corridas identificadas en `implementacion/focal-verificacion` y `implementacion/regresion-v8`; no se repiten. |
| QA inicial | 16/16 antes de la interrupción. | No representa la corrida final posterior a la corrección de OpenAPI. |
| Defecto de contrato hallado por QA | 14 de 19 operaciones sin respuesta 200; esquemas de salida huérfanos; nulabilidad incompleta y objetos sin modo estricto. | Corregidos `AttributeResource.java`, `AttributeJson.java` y `Hu010R2HttpTest.java`; evidencia `implementacion/openapi-correccion/serializacion`. |
| Focal final | Implementador 3/3 y QA independiente 3/3 sobre los mismos métodos, cero fallos/errores/omitidos. | Selector `Hu010R2HttpTest#isolatedRouteRequiresOidcAndCreatesDefinitionOnV10+typedBatchUsesOneVersionAndPreservesExactValuesAndOmittedRevisions+optionsKeepHistoricalUsageAndOnlyAllowUnselectedActiveOptionsForNewAssignments`; puerto aleatorio. |
| OpenAPI/HTTP | 19 operaciones: 14×200, 2×201, 3×204; diez cuerpos de solicitud cerrados; siete tipos; `GET current` nullable; `PATCH revisionId` UUID/null. | `qa/openapi-final` y `implementacion/openapi-correccion`; evidencia diferenciada, no sobrescrita. El focal original usó `mvn -q '-Dquarkus.datasource.devservices.enabled=false' '-Dquarkus.keycloak.devservices.enabled=false' '-Dtest=AttributeContractTest,Hu010R2HttpTest,Hu010R2OrdinaryRoutesTest' test`; OpenAPI segregado mediante `commercecore.hu010.openapi.evidence-dir`. |
| Límites de capas | DTO REST con JSON estricto; dominio sin REST/JDBC/JSONB; puerto de tipo dominio-app; solo JDBC crea JSONB V10 y convierte resultado; REST/servicios no construyen payload V10. | Ratificación reportada del usuario, trazada a OBS-R1-003. |
| Artefacto ordinario y aislamiento | Inspección de JAR ordinario: solo V1–V8 y sin candidato; prueba de ruta OIDC. | `implementacion/artefacto-ordinario/inspeccion.txt`; regresión V8 4/4 separada. |
| Transacción y seguridad | Rollback SQL de Audit tras primer evento revierte versión, revisiones, historial y evento previo; contención observada por PID, revocación, tenant separado; ACL no-owner sobre cinco vistas/permisos fixture; sin DML directo ni archivo/staging. | No exagerar cobertura HTTP de versión de opción: evidenciada en SQL R1. |

QA reutilizó 13 casos vigentes no afectados de la corrida focal inicial 16/16 y ejecutó los tres métodos corregidos: 16 casos únicos R2 QA. La corrida inicial QA 16/16 ocurrió antes de la interrupción y se conserva como evidencia histórica, no se suma de nuevo. El implementador reportó 16/16 originales y 3/3 tras corregir el contrato; estos mismos tres métodos no se duplican contra QA. Los cuatro casos de regresión V8 se contabilizan aparte. R1/V9 mantiene evidencia separada bajo [R1](#hu-0102-r1--matriz-de-evidencia), con referencia de QA `r1-qa-reference`; no se repitieron sus suites ni se reemplazaron sus salidas.

| Criterio | Estado actualizado tras R2 | Evidencia/límite restante |
|---|---|---|
| CA-HU010-01 | VERIFIED_IN_SCOPE para persistencia temporal previa. | Sin mapeos ni diagnóstico con datos operativos. |
| CA-HU010-02 | VERIFIED_IN_SCOPE para integridad física previa. | No acredita lectura operativa general. |
| CA-HU010-03 | VERIFIED_IN_SCOPE para .2 aislada: HTTP de definición, identidad, permisos y respuestas. | Aceptación funcional integral HU-010. |
| CA-HU010-04 | VERIFIED_IN_SCOPE para .2 aislada: siete tipos, exactitud y contrato HTTP/OpenAPI. | Aceptación funcional integral HU-010. |
| CA-HU010-05 | VERIFIED_IN_SCOPE para .2 aislada: opciones, historial/uso y null, conjunto vacío y omisión. | Integración de requisitos de producto y guardas .3. |
| CA-HU010-06 | VERIFIED_IN_SCOPE para .2 aislada: uso histórico de opción y permiso efectivo. | Integración de dependencia con estados de producto en .3. |
| CA-HU010-07 | VERIFIED_IN_SCOPE para resolución y lectura HTTP aisladas. | Guardas de activación y cambios de requisito coordinados en .3. |
| CA-HU010-08 | DEFERRED_TO_HU010_3. | Guardas de activación individual y masiva. |
| CA-HU010-09 | PARTIALLY_VERIFIED; guardas transversales ejercitadas para .2. | Retirada de asociación que deja producto vigente huérfano en estado no archivado, y reclasificación integrada quedan limitadas a .3. |
| CA-HU010-10 | PARTIALLY_VERIFIED; contención por PID observada en escenario focal. | Cambios de requisitos y transacciones independientes coordinados en .3. |
| CA-HU010-11 | PARTIALLY_VERIFIED; vigencia e historial de opción cubiertos en el escenario HTTP. | Guardas de estados y dependencias producto integradas en .3. |
| CA-HU010-12 | PARTIALLY_VERIFIED; metadata administrativa verificada. | Proyección/filtro público corresponden a G. |
| CA-HU010-13 | PARTIALLY_VERIFIED; OIDC, permisos explícitos, separación tenant y ACL no-owner comprobados. | Aceptación de seguridad integral y coordinación de aprovisionamiento I. |
| CA-HU010-14 | PARTIALLY_VERIFIED; PATCH, omisión/retirada y UUID nullable comprobados en contrato. | Guardas de requisito/estado integradas en .3. |
| CA-HU010-15 | PARTIALLY_VERIFIED; fallo real de Audit revierte operación SQL en el escenario reportado. | Fallo/rollback en flujos de activación masiva de .3. |
| CA-HU010-16 | PARTIALLY_VERIFIED. | Regresión integral y JAR del hito siguen pendientes; R2 acredita cuatro regresiones ordinarias V8 separadas. |

**Observaciones y decisiones:** OBS-R1-001 cerrada para integridad; OBS-R1-002 atendida con evidencias QA focal final/OpenAPI separadas y `r1-qa-reference`; OBS-R1-003 ratificada por el usuario con los siete límites de capas y representación; OBS-R1-004 atendida por aislamiento V8/JAR/ruta OIDC. OBS-R1 es un conjunto distinto de OBS-HU010-001–006; estas últimas quedan resueltas en el alcance .2 reportado. No hay nuevo bloqueo crítico/alto QA en el alcance aislado.

Riesgos y decisiones pendientes: .3; G (incluido CA12); gates restantes; aceptación funcional del Product Owner; regresión integral, JAR integral, datos/mapeos operativos y entrada en servicio. Los requisitos aprobados no se alteran. No se cierra HU-010 integral ni se afirma producción verificada.

### HU-010.3 — cobertura prevista y gates

**30/11/2026.** Cierres técnicos HU-010.1, HU-010.2 R1/R2 aceptados y OBS-R2-001–006 aprobadas. El [diseño .3](../refinamiento/CommerceCore_Diseno_Tecnico_HU010.md#codex-design-ep03-004--integración-transversal-hu-0103) incorpora revisión independiente estática. Estas pruebas son futuras. Se conserva la evidencia anterior por corte.

| CA-HU010 | Evidencia que se conserva | Prueba prevista y criterio de salida | Unidad y dependencias |
|---|---|---|---|
| 01 | HU-010.1 verificó diagnóstico y migración sintética; R1 conservó filas V9. | Instalación V11 limpia y upgrade V10 sin alterar checksums ni legado; V10 válida con ACTIVE incompleto o vigencia incompatible se rechaza sin reparación. | U1/U2 · datos/mapeos reales en gate operativo. |
| 02 | FK de pertenencia, archivo/staging denegados. | Negativos de pertenencia sobre producto, categoría, atributo, opción y deltas; ningún dato ni cambio ajeno. | U2/U3 · ACL. |
| 03 | Unicidad, código reservado e identidad inmutable en R2. | Regresión focal de alta y conflicto de código bajo lock. Reusar R2 si la ruta resulta idéntica. | U2/U4. |
| 04 | Siete tipos, exactitud y transporte R2, parsers V10. | PATCH integrado con tipos y límites BIGINT/NUMERIC, sin coerción ni redondeo, contrato estricto y OpenAPI. | U2 · OBS-R1-003. |
| 05 | Opciones inactivas y selección/historia en R2. | PATCH conserva opción inactiva ya vigente según reglas y rechaza ajenas, nuevas inactivas, duplicadas y reselección de historia. | U2 · V10. |
| 06 | Baja de opción e historial comprobados. | Uso frente a baja en ambos órdenes. Referencia persiste tras cierre derivado y reaparición de alcance. | U3. |
| 07 | Herencia principal/secundaria en R2. | Traslado y dedup; hija no debilita, secundaria opcional; categoría INACTIVE y DELETED según alcance. | U3 · Category. |
| 08 | Guardas de estados vigentes preservadas. | Activación individual y masiva desde DRAFT, PENDING_RECEIPT e INACTIVE. Un faltante al final revierte el lote; VARIANT conserva su contrato. | U3 · ambas rutas por `applyStatusChange`. |
| 09 | Guardas locales y vigencia R2. | Reclasificar y completar con un CAS. Cerrar solo pérdidas incluso con definición INACTIVE. Ruta alternativa conserva. Reaparición no restaura. | U2/U3 · D03–D05. |
| 10 | R2 valida requisitos locales de asociaciones y reactivación. | Cambio de obligatoriedad, jerarquía o definición frente a activación en ambos órdenes. El perdedor observa el estado confirmado y revierte íntegro. | U3 · H/I separados. |
| 11 | Estados, bajas y referencias R2. | Preservar historia y referencias de ARCHIVED tras baja permitida. Probar terminales, vigentes, reactivación y cambios sin bump masivo. | U3 · D04/D05. |
| 12 | Indicadores y validación administrativa R2. | Preservar contrato de flags y comprobar que no se introduzca propagación pública. | U2/U4 · G. |
| 13 | OIDC, permisos explícitos, cinco vistas R2 y ACL. | Revocación durante espera, tenant independiente, PUBLIC/herencia/ACL por columna, ausencia de acceso a auxiliares y wrappers V10 no guardados en V11. | U1–U4 · H/I y D06. |
| 14 | CAS por valores, omisión/retirada y arreglos tipados R2. | PATCH y ruta R2 con un incremento. Conflicto obsoleto, asignación igual renueva, retiro único, metadatos sin bump y CAS por Product afectado según aprobación. | U2/U3 · D03/D04. |
| 15 | Fallo real Audit revirtió R2. | INSERT tardío fallido tras causa y cambios de varios Product. Revertir filas/versiones/historia/eventos, con actor, permiso causal y correlación verificables. | U3/U4 · D04 y H/I. |
| 16 | 16 QA R2 únicos, 4 regresiones V8 y JAR ordinario inspeccionado. | Regresión Category/Product/precios/publicación/VARIANT, Surefire, Failsafe, ambos JAR, exclusión de clases/rutas, destinos cruzados rechazados y 23 SQL intactos. | U4 · custodia fuera de target antes de clean. |

**Estado** `HU010_3_DESIGN_READY_WITH_CONDITIONS`. QA estática. H0103-D01–D06 preceden los incrementos según corresponda. G conserva proyección, H coordinación de suspensión/revocación e I aprovisionamiento RBAC. Aceptación funcional y entrada en servicio tienen gates propios.
