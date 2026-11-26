# Acta CODEX-REF-EP09-001 — Precios y costos

**Fecha de aprobación funcional:** 22/11/2026. **Responsables:** Product Owner y Líder Técnico. **EP-09 / HU-020:** REFINAMIENTO FUNCIONAL APROBADO, 31/31; PT-01–PT-05 aprobadas funcionalmente. Implementación, contraste técnico definitivo, regresión integral y aceptación independiente pendientes. Las referencias 01–31 no son IDs DF ni nuevas historias. Esta acta es la fuente canónica de las decisiones de HU-020 del 22/11; reemplaza reglas anteriores incompatibles sin alterar su evidencia histórica.

**Decisiones posteriores D1–D6:** aprobadas conceptualmente y registradas en [EP09-003](CommerceCore_Diseno_Tecnico_EP09_003.md) y [ADR-019](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md). El ADR y diseño físico están propuestos para revisión. V7 sin tipo no se copia como tasa tipada ordinaria; nuevas tasas tipadas se registran manualmente. P1 no está autorizado.

**Modificación posterior aprobada de PT-03, OBS-EP09-013:** la regla original de hasta seis decimales en nuevas tasas se conserva como antecedente; el backend normaliza tasas tipadas positivas a seis decimales mediante HALF_UP antes de persistir y comunica el valor efectivamente registrado. Ejemplos: 3.1234564 → 3.123456, 3.1234565 → 3.123457 y 3.1234568 → 3.123457. El redondeo no se aplica a V7 histórica. El importe convertido sigue a dos decimales HALF_UP. OBS-EP09-011–019 están aprobadas y trazadas en [EP09-003](CommerceCore_Diseno_Tecnico_EP09_003.md); no autorizan implementación.

## Definiciones funcionales HU-020

### 01. Tipos de precios
SIMPLE, COMPOSITE y VARIANT tienen costo, precio de lista y escalones independientes; VARIABLE carece de precios propios. Costos y márgenes son privados.
### 02. NULL y cero
Precios y costos pueden no configurarse; cero es válido y distinto de NULL. Publicado sin precio muestra «Consultar precio»; sin lista no hay cotización automática. Cero se muestra expresamente.
### 03. Impuestos
Precio registrado es final e incluye impuestos aplicables. MVP no calcula IGV ni emite comprobantes o facturación tributaria.
### 04. Precisión monetaria
Precios/costos admiten hasta dos decimales, sin truncamiento silencioso. BigDecimal y NUMERIC adecuados; resultados a dos decimales HALF_UP. Cantidades y tasas tienen precisión independiente.
### 05. Cantidad de escalones
Cero o múltiples por producto vendible, sin máximo comercial fijo; cualquier límite técnico defensivo requiere justificación documental.
### 06. Selección de escalón
Mayor umbral menor o igual a la cantidad, aplicado a todas las unidades sin tramos progresivos.
### 07. Umbral mínimo
Desde dos unidades base; fracciones permitidas con doble habilitación de empresa y producto.
### 08. Precios no crecientes
Los escalones no superan lista ni aumentan con cantidad; valores iguales son válidos.
### 09. Umbrales únicos
No duplicar umbrales numéricamente equivalentes, incluidos 5, 5.0 y 5.000.
### 10. Reducción del total
Un salto de escalón puede reducir el total; no añadir recargos compensatorios.
### 11. Dependencia de precio de lista
No mantener escalones vigentes con lista NULL. La eliminación autorizada de lista retira simultáneamente escalones vigentes, con atomicidad, auditoría y conservación histórica.
### 12. Independencia por SKU
Escalones por producto o variante; no sumar cantidades de SKU distintos ni variantes hermanas.
### 13. Doble habilitación
Fraccionamiento requiere habilitación simultánea en empresa y producto o variante.
### 14. Precisión física
Cantidades y umbrales mayores que cero y de hasta tres decimales, sin redondeo silencioso. 5 y 5.000 equivalen numéricamente.
### 15. Unidad base
Precio, costo, escalones y cotización se expresan en unidad base. No implementar conversiones automáticas de unidades ni inventario.
### 16. Configuración empresarial
Fraccionamiento se decide en onboarding; cambios posteriores requieren control excepcional de superadministrador. Deshabilitar requiere CC-PROC-001, informe de impacto, corrección, acta, validación y auditoría, conservando históricos.
### 17. Cambio de unidad
El cambio ordinario solo procede sin precios, costos, escalones ni historial comercial relacionado. En otro caso requiere procedimiento excepcional y autorización del superadministrador, sin reinterpretar importes históricos.
### 18. Moneda comercial
Una moneda comercial por empresa, definida al crearla, PEN por defecto. Lista y escalones usan esa moneda.
### 19. Cambio de moneda
No cambio ordinario tras creación. Cambio excepcional requiere superadministrador, control de cambios y conservación histórica; no convertir ni renombrar automáticamente importes anteriores.
### 20. Costos extranjeros
Permitir costo originado en otra moneda y conservar importe/moneda originales, tasa e importe convertido a dos decimales.
### 21. Tipos de cambio
Registrar manualmente tasas compra, venta y promedio independientes por tenant, fecha y par; promedio no se calcula automáticamente. Backend/base admiten hasta seis decimales, frontend captura y presenta ordinariamente hasta tres sin degradar históricos. Tasas positivas, auditadas y únicas por tenant/fecha/par/tipo. No exigir tres tasas simultáneas. Usuario autorizado selecciona explícitamente tipo para costo extranjero, sin default; aplicar PT-05.
### 22. Tasa ausente
Conversión exige tasa válida de fecha de operación, tenant, par y tipo seleccionado. Tasa anterior no se aplica directamente; tampoco futura, de otro tenant o tipo. Costo en moneda comercial no requiere conversión.
### 23. Historia de conversión
Conservar importe y moneda originales, fecha operación, tipo TC, fecha y valor exacto de tasa, importe convertido, actor y auditoría. Cambios posteriores de tasa no recalculan históricos. Tasas históricas sin tipo identificable no reciben clasificación artificial.
### 24. Margen
Fórmula derivada y versionable en backend: `((precioVenta - costo) / precioVenta) * 100`. Referencial, no utilidad neta contable; negativos permitidos. Falta de precio/costo o precio cero impide calcular porcentaje. Conservar versión de cálculo para interpretar historia; no fijar fórmula inmutable en Angular.
### 25. Permisos
Backend verifica contexto y permisos efectivos: PRODUCT_READ, PRODUCT_PRICE_TIER_READ, PRODUCT_PRICE_UPDATE, PRODUCT_COST_READ, PRODUCT_COST_UPDATE, PURCHASE_EXCHANGE_RATE_READ y PURCHASE_EXCHANGE_RATE_UPDATE. Margen requiere autorizaciones necesarias de precios y costos. Costos de plantilla Administrador mediante grants explícitos; TENANT_ADMIN no otorga acceso implícito. Matriz siguiente y PT-04 aplican sin crear perfiles adicionales; aprovisionamiento y migraciones nuevas solo con autorización futura.
### 26. Privacidad
Catálogo público solo expone precios de lista publicados. Escalones, costos, conversiones privadas y márgenes no son públicos. Backend omite campos no autorizados de DTO, respuestas, exportaciones, errores y demás superficies; indicadores frontend no reemplazan RBAC.
### 27. Republicación
Editar precio de lista administrativo no actualiza precio publicado; marca cambio comercial pendiente. PRODUCT_PRICE_UPDATE no concede publicación; republicar requiere PRODUCT_REPUBLISH. Costos y escalones privados no generan por sí mismos republicación. Conservar PRODUCT_PUBLISH, PRODUCT_UNPUBLISH y PRODUCT_REPUBLISH separados.
### 28. Cotización informativa
Cotización autorizada por SKU/producto, cantidad, unidad base, moneda, precio unitario aplicable y total redondeado; aplica escalones y validaciones de cantidad. Lista NULL impide cotización automática, cero es válido. No revelar costo/margen ni crear pedidos, compras, ventas, reservas o inventario.
### 29. Auditoría
Auditar cambios autorizados de precios, costos, escalones y tasas con valores anteriores/nuevos, actor, fecha, referencia y contexto, protegiendo datos sensibles. Respetar inmutabilidad/retención EP-08. Rechazos no son modificaciones exitosas; intentos de seguridad siguen política transversal.
### 30. Concurrencia y atomicidad
Control optimista sin sobrescrituras silenciosas; modificación, validación y auditoría son transaccionales, con aislamiento tenant. Rechazos no dejan escrituras parciales ni auditorías exitosas falsas.
### 31. Capacidades futuras
Fuera de MVP: cupones/promociones, precios por cliente/temporada, descuentos personalizados, ventas multimoneda, facturación e impuestos detallados, costo automático por BOM, valoración de inventario, cotizaciones formales y reglas transaccionales de compra/venta. Una venta futura sin lista exige determinar y justificar precio bajo procedimiento autorizado. Una venta futura a precio unitario cero genera correo y notificación interna al administrador y advertencia al vendedor; confirmación/ejecución se refinan en ventas. Registrar precio cero en catálogo no genera esas alertas.

## Matriz funcional RBAC — HU-020 y PT-04

Asignaciones de plantillas, no grants implícitos. Los permisos de tipos de cambio deben incorporarse al catálogo persistido mediante migraciones nuevas cuando se autorice; V7 ya contiene nombres históricos, cuya compatibilidad debe contrastarse. Delegación a otros roles es explícita y autorizada.

| Permiso | Administrador | Gestor | Editor | Consulta |
|---|---|---|---|---|
| PRODUCT_READ | Sí | Sí | Sí | Sí |
| PRODUCT_PRICE_TIER_READ | Sí | Sí | Sí | Sí |
| PRODUCT_PRICE_UPDATE | Sí | Sí | No | No |
| PRODUCT_COST_READ | Sí | No | No | No |
| PRODUCT_COST_UPDATE | Sí | No | No | No |
| PURCHASE_EXCHANGE_RATE_READ | Sí | No | No | No |
| PURCHASE_EXCHANGE_RATE_UPDATE | Sí | No | No | No |

## Precisiones transversales aprobadas

### PT-01 — Tres tasas
Compra, venta y promedio manuales, sin cálculo de promedio ni obligación de registrar las tres para una operación. Unicidad tenant/par/fecha/tipo.
### PT-02 — Selección explícita
Usuario autorizado selecciona tipo para costo extranjero; se conservan tasa y procedencia. No inferir automatismos futuros de compras/ventas.
### PT-03 — Precisión
Frontend hasta tres decimales; API/backend y persistencia hasta seis. Conversión con tasa exacta almacenada, resultado monetario dos decimales HALF_UP, auditoría exacta. Edición no relacionada no reduce precisión histórica.
### PT-04 — RBAC
Lectura y modificación de TC corresponden funcionalmente a plantilla Administrador por asignación explícita, no por TENANT_ADMIN; otros roles solo por delegación autorizada. Diseño y prueba de aprovisionamiento pendientes.
### PT-05 — Control diario, alternativa B
**Prevalencia:** sustituye el uso automático de la última tasa anterior. Una conversión exige registro de su fecha de operación, tenant, par y tipo seleccionado; histórico anterior solo puede ofrecerse para copia explícita, nunca aplicarse directamente.

1. PT05-01: al comenzar operaciones advertir a usuario autorizado si faltan tasas necesarias del día para pares/tipos correspondientes. No asumir que toda operación usa fecha actual del servidor; mecanismo de inicio de día pendiente de diseño.
2. PT05-02: ofrecer última tasa anterior del mismo tenant/par/tipo y preguntar: «No existe un tipo de cambio registrado para la fecha de operación. ¿Desea copiar el último tipo de cambio registrado?».
3. PT05-03: si acepta, crear registro de fecha de operación conservando fecha original, valor exacto, fecha destino, actor y referencia de origen; no alterar historia ni rellenar fechas intermedias. Copia autorizada, idempotente y protegida ante concurrencia, sin sobrescribir tasa vigente.
4. PT05-04: si rechaza, no crear registro; puede registrar manualmente. La conversión permanece bloqueada hasta contar con tasa.
5. PT05-05: backend verifica mismo día, empresa, par y tipo. Si falta informa y rechaza conversión. Consulta/copia histórica es propuesta, sujeta a permisos, nunca aplicación directa.
6. PT05-06: en MVP aplica a costos extranjeros; se conserva para compras/ventas futuras. Consultas, cotizaciones en moneda comercial y operaciones sin conversión no se bloquean.
7. PT05-07: tasa del 23/11/2026 a 3.500 y operación el 25/11 sin tasa de ese día: SÍ crea copia auditada para el 25 y permite continuar con demás validaciones; NO bloquea sin crear; registro manual permite reintento. Uso directo del registro del 23 está prohibido.

## Contraste inicial de implementación — lectura, sin pruebas nuevas

| Área | Evidencia concreta y diferencia |
|---|---|
| V5 / escalones | [V5](../../src/main/resources/db/migration/V5__product_pricing.sql) usa `NUMERIC(18,2)` para precio y `NUMERIC(18,3)` para umbral, y bandera `sale_price_configured`; [PriceSchedule](../../src/main/java/com/commercecore/diaz/catalog/domain/PriceSchedule.java) implementa reglas de cotización. Su evidencia anterior no acredita automáticamente todas las reglas 2026-11-22 ni el retiro atómico de lista/escalones. |
| V6/V11 y V8 | [V6](../../src/main/resources/db/migration/V6__commercial_quantities_configuration.sql), [V11](../../src/main/resources/db/migration/V11__tenant_catalog_settings.sql) y [V8](../../src/main/resources/db/migration/V8__product_variants.sql) contienen configuración fraccionaria y variantes; contrastar doble habilitación, restricciones de cambio y aislamiento SKU ante nuevas reglas. |
| V7 / PT-01–05 | [V7](../../src/main/resources/db/migration/V7__purchase_exchange_rates.sql) usa una tasa por tenant/par/fecha sin tipo y `NUMERIC(18,8)`; admite evidencia con fecha de tasa anterior a operación. [JdbcExchangeRateStore](../../src/main/java/com/commercecore/diaz/catalog/infrastructure/persistence/JdbcExchangeRateStore.java) busca `rate_date <= ?` ordenando descendente. Esto difiere de tipo explícito y tasa diaria PT-05; no clasificar automáticamente históricos. Diseñar migración nueva y copia auditada sin alterar V7. |
| Costos y permisos | [ProductPriceAdministrationService](../../src/main/java/com/commercecore/diaz/catalog/application/ProductPriceAdministrationService.java) usa HALF_UP al convertir y [V7](../../src/main/resources/db/migration/V7__purchase_exchange_rates.sql) registra nombres de permisos PURCHASE_EXCHANGE_RATE_READ/UPDATE. Su existencia no acredita asignación por las cuatro plantillas ni concesión segura. Diseño de origen/tipo/procedencia y aprovisionamiento pendiente. |
| HTTP, auditoría y publicación | [ProductPriceResource](../../src/main/java/com/commercecore/diaz/catalog/api/ProductPriceResource.java), [PurchaseExchangeRateResource](../../src/main/java/com/commercecore/diaz/catalog/api/PurchaseExchangeRateResource.java), [JdbcProductPriceStore](../../src/main/java/com/commercecore/diaz/catalog/infrastructure/persistence/JdbcProductPriceStore.java) y [JdbcPriceAuditRecorder](../../src/main/java/com/commercecore/diaz/audit/infrastructure/persistence/JdbcPriceAuditRecorder.java) son puntos de contraste para contratos, permisos, snapshots y concurrencia. OBS-003 requiere representación pública separada en G; F histórico no acredita esa proyección ni fórmula de margen versionada. |

## Criterios de aceptación futuros

No ejecutados; especificaciones para QA y diseño posteriores.

- Precio/costo NULL frente a cero; negativos o precisión >2 rechazados sin truncar; cero visible y cotizable, NULL con «Consultar precio» y sin cotización automática.
- Escalones vacíos o iguales válidos; umbrales numéricamente duplicados, precios crecientes o sobre lista rechazados; mayor umbral aplicable a todas las unidades, incluso si reduce total. Variantes no comparten cantidades. Al retirar lista se retiran escalones atómicamente y se preserva auditoría/historia.
- Las cuatro combinaciones de habilitación empresa/producto admiten fracciones solo con ambas activas; límites de tres decimales, umbral mínimo y cantidades positivas. CC-PROC-001 y cambio de unidad con historial exigen procedimiento excepcional y conservan historia.
- Compra, venta y promedio se registran por separado sin requerir los otros tipos. Usuario selecciona explícitamente tipo; seis decimales backend/persistencia y tres frontend no degradan tasa histórica; importe usa tasa exacta y HALF_UP.
- Sin tasa de fecha y con historia anterior, uso directo se rechaza. Copia SÍ autorizada crea únicamente fecha destino con procedencia exacta; NO no escribe y bloquea conversión; registro manual permite reintento. Dos copias concurrentes son idempotentes y no sobrescriben. Aislar tenant/par/tipo, rechazar duplicados y no usar fecha futura. Corregir tasa no recalcula costos previos; operaciones sin conversión no se bloquean.
- Comprobar permisos separados, cuatro plantillas, revocación, aislamiento, ausencia de grants implícitos TENANT_ADMIN y omisión de costos/márgenes no autorizados en toda respuesta; registro futuro de permisos sin grants automáticos.
- Margen positivo, negativo y no calculable por NULL/cero conserva versión de fórmula y exige lectura de precios/costos. Precio administrativo no cambia versión pública; republicación requiere PRODUCT_REPUBLISH. Costos/escalones privados no causan republicación por sí solos.
- Auditoría completa y atomicidad ante fallo, conflicto optimista sin sobrescritura y sin auditoría de éxito al rechazar. Precio cero de catálogo no genera ventas ni alertas transaccionales de ventas futuras.

## Pendientes y siguiente paso

Diseñar tipos y precisión de tasas, procedencia de copia PT-05, revisión de valores históricos sin clasificar, migración nueva, compatibilidad API/OpenAPI y frontend, fórmula versionable de margen, publicación OBS-003, aislamiento, permisos y pruebas. No se ha autorizado el incremento de implementación; la selección y Definition of Ready de ese incremento corresponden al siguiente punto de control del Líder Técnico. Regresión integral y aceptación independiente continúan pendientes.
