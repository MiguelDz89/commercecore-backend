# CODEX-013D.2-REF-MASTER — Implementación integral del refinamiento CommerceCore

**Documento:** CC-REF-MASTER-2026-11-17 | **Versión:** 1.0 | **Fecha:** 17/11/2026  
**Fuentes:** CC-ACT-2026-11-17-01, CC-DOC-002-REF-01 y decisiones posteriores ratificadas por Miguel Díaz durante el refinamiento DF-006 a DF-036, incluida DF-025A.  
**Estado:** requisitos funcionales aprobados; implementación, verificación y aceptación independientes pendientes.  
**Responsables:** Miguel Díaz, Líder Técnico/Arquitecto; ChatGPT, PO/QA independiente; Codex, equipo de desarrollo.

> **Actualización funcional OBS-001–005:** consultar el [acta del 18/11](CommerceCore_Acta_Refinamiento_2026-11-18.md) y el [consolidado vigente](CommerceCore_Definiciones_Funcionales_MVP_v0.3.md). Se conservan los tres permisos de publicación, la asignación explícita de costos y se aprueban tablas públicas separadas para G. F conserva su cierre técnico histórico sin aceptación independiente; G aún no está implementada.


## 1. Mandato de ejecución

> **Precedencia OBS-EP09-019:** el mandato de esta sección es histórico y no autoriza por sí solo ejecución de P1–P5 ni de ningún incremento. Prevalecen decisiones funcionales ratificadas, decisiones arquitectónicas aprobadas, ADR y diseños físicos aprobados y, finalmente, autorización expresa para cada hito. Véase [EP09-003 consolidado](CommerceCore_Diseno_Tecnico_EP09_003.md).

Actúa como Senior Backend Engineer en el repositorio existente `commercecore-backend` (Java 21, Quarkus, PostgreSQL, Flyway, OIDC/Keycloak, Maven). Implementa, prueba y documenta todo el alcance autorizado de esta especificación mediante incrementos verificables. No es una solicitud de diagnóstico, de plan sin ejecución ni de implementación desde cero.

Esta especificación reúne las reglas confirmadas y prevalece sobre estados funcionales obsoletos de documentos anteriores. Las decisiones arquitectónicas se mantienen bajo responsabilidad del Líder Técnico. No inventes nuevas reglas comerciales, permisos ilimitados, contratos incompatibles ni datos de producción.

### 1.1 Modo de trabajo y persistencia

1. Lee las instrucciones AGENTS.md aplicables y la configuración, código, migraciones, pruebas y documentación existentes. Inspecciona el estado de Git sin revertir cambios. Confirma el último punto de ejecución mediante evidencia, no solo mediante el texto de informes anteriores.
2. Conserva este documento en `docs/refinamiento/CC-REF-MASTER_2026-11-17.md` si todavía no está en el repositorio. Crea o actualiza de forma conservadora un plan persistente de ejecución en `docs/refinamiento/plan-ejecucion.md` con tareas A–I y QA, dependencias, criterios, riesgos, estado y próximo paso. Si ya existe un plan equivalente, reutilízalo.
3. Trabaja secuencialmente por incrementos; contrasta cada cambio con la matriz de requisitos, implementa, ejecuta pruebas focalizadas, corrige fallos, registra evidencia y continúa al siguiente incremento autorizado. No vuelvas a implementar código que ya cumple los criterios.
4. Si se alcanza un límite de turno, contexto o presupuesto, deja el punto de continuación exacto en el plan: cambios realizados, pruebas realmente ejecutadas, pendientes, bloqueos y primer comando o archivo a revisar. Reanuda desde ahí en la siguiente iteración. No repitas cambios ni reinicies el proyecto.
5. Si un requisito presenta una decisión funcional genuinamente no resuelta, registra la pregunta concreta y su impacto, no inventes la respuesta. Continúa los incrementos independientes que no dependan de ella. Detente ante un bloqueo real, una restricción de autorización o un riesgo de integridad que no se pueda resolver dentro del alcance.
6. Actualiza `docs/security/trazabilidad-refinamiento.md` y los documentos API pertinentes en cada punto de control. Conserva los informes históricos; corrige estados actuales contradictorios, sin presentar resultados previos como pruebas de cambios posteriores.
7. Diferencia: pendiente, en implementación, implementado sin verificar, pruebas aprobadas, bloqueado, y aceptado por QA independiente. Codex puede informar la finalización técnica, no aprobarse a sí mismo como PO/QA.

### 1.2 Restricciones no negociables

- Preservar cambios existentes (incluidos los no confirmados en Git). No hacer reset, checkout destructivo, commits, push ni despliegues.
- No modificar V1–V5 ni las migraciones posteriores ya aplicadas. Crear migraciones Flyway nuevas correlativas y validar tanto instalación desde cero como actualización desde la versión previa.
- No conectarse a `commercecore_dev`, Neon ni otras bases persistentes/productivas. Usar PostgreSQL y Keycloak temporales para pruebas.
- No exponer secretos, credenciales, tokens reales, datos de otras empresas ni información privada.
- Mantener arquitectura modular, convenciones de código, Java 21 y seguridad existente. Evitar reescrituras generales.
- No ampliar automáticamente `TENANT_ADMIN`. Conservar sus permisos existentes exactos (`TENANT_READ`, `TENANT_MANAGE`, `USER_MANAGE`); verificar la nomenclatura real en el código.
- No incorporar inventario, existencias, compras, órdenes de compra, recepciones automáticas, movimientos, gestión tributaria, ventas multimoneda ni facturación de servicios adicionales. El perfil INVENTORY_MANAGER se definirá en futuros sprints.
- No eliminar físicamente productos, variantes ni sus referencias históricas.
- No debilitar validaciones, omitir pruebas ni modificar expectativas para conseguir resultados verdes artificiales.
- No bloquear desarrollo por falta de la skill de exportación; realizar el procedimiento alternativo de la sección 12 al final.

## 2. Estado inicial conocido y diagnóstico

El último informe de Codex indica cambios parciales en OpenAPI de precios, no la implementación integral. Los incrementos de cantidades, moneda, familias/variantes, estados, publicación, catálogo, ciclo empresarial y perfiles seguían pendientes según dicho informe. Verificar el estado real antes de tocar código.

- A.1–A.3: reportados ensayos de concurrencia con dos configuraciones diferentes, concurrencia venta/costo con la misma versión (un éxito y un conflicto, un incremento, datos del ganador y una auditoría), permisos separados sobre producto editable, cotización concurrente, rollback real por fallo de auditoría y aislamiento/confidencialidad. Confirmar su vigencia.
- Última regresión reportada antes de posteriores cambios: 90 Surefire y 3 Failsafe sin fallos ni omisiones. No asumir que ese resultado corresponde al estado actual.
- A.4: comprobar exhaustivamente el OpenAPI generado, incluida respuesta/error, tipos, obligatoriedad, nulabilidad y seguridad de seis rutas de precios; la última prueba focalizada no lo cubría completamente.
- Diagnósticos previos: `minimum_quantity numeric(18,3)` frente a `long`/ `longValueExact()`; discrepancia potencial entre moneda de empresa y valor PEN del producto; nuevos permisos no alcanzables por aprovisionamiento regular; posible carrera de cambios de autorización/suspensión con operación de negocio; mensaje conocido de cierre de Failsafe.
- Referencias de código reportadas: `PriceSchedule`, `ProductPriceAdministration`, `JdbcProductPriceStore`, `ProductPriceResource`, `OidcPlatformAuthorizationTest`, `SprintOnePackagedIT`, `TenantStatusQuery`, `CommercialProfile`. Validar nombres y evolución en el repositorio.

## 3. Precios, impuestos y cotización (DF-006, DF-007, DF-008, DF-017, DF-022, DF-027, DF-028)

### 3.1 Precios minoristas y mayoristas

- Precio de lista = precio minorista. El costo de adquisición es privado, separado del precio comercial y sujeto a permisos específicos.
- Escalones por producto vendible/SKU/variante; número flexible, se permite la lista vacía. No imponer un máximo comercial nuevo sin aprobación; un límite técnico defensivo debe explicarse y documentarse.
- Si la cantidad solicitada es inferior al primer umbral, utilizar el precio de lista.
- Desde un umbral inclusive, seleccionar el mayor umbral alcanzado y aplicar ese precio unitario a TODA la cantidad. No cobrar por tramos acumulativos.
- Cada variante tiene configuración de precios, costo y escalones independiente. No agrupar cantidades entre variantes o SKU, aunque pertenezcan al mismo agrupador.
- Los precios mayoristas no superarán el precio de lista ni aumentarán a medida que crece la cantidad. Mantener validaciones monetarias compatibles, precio cero permitido, umbrales válidos y únicos.
- Un salto de umbral puede reducir el importe total; no prohibirlo ni aplicar recargos compensatorios.
- El precio de venta representa el precio final al cliente e incluye los impuestos aplicables. No calcular IGV automáticamente ni implementar cupones, descuentos adicionales, promociones o gestión tributaria en el MVP.

| Cantidad | Precio de lista S/ 100, desde 5 S/ 90, desde 10 S/ 80 | Total |
|---:|---:|---:|
| 1 | 100 | 100 |
| 4 | 100 | 400 |
| 5 | 90 | 450 |
| 9 | 90 | 810 |
| 10 | 80 | 800 |
| 12 | 80 | 960 |

### 3.2 Sin precio de lista (DF-022)

- Se permite publicar una entidad vendible sin precio de lista configurado (NULL). El catálogo indicará «Consultar precio».
- NULL no equivale a cero; un precio de cero configurado se muestra como cero.
- Sin precio de lista, informar que no se puede efectuar una cotización automática. No sustituir NULL por cero ni revelar valores privados como alternativa.
- El producto agrupador no vendible no tiene precio propio: la información pública de precio corresponde a variantes efectivamente visibles.

### 3.3 Seguridad y consistencia

- Mantener lectura/escritura separadas de precio minorista, escalones, cotización y costo de acuerdo con sus permisos. No revelar el costo en respuestas de venta, cotización, errores, auditoría accesible sin permiso o catálogo público.
- Escrituras y auditoría transaccionales con control de concurrencia consistente. Una modificación rechazada no cambia precios, costo, escalones, versión ni auditoría exitosa.
- Probar cantidades inferiores, exactas y superiores a umbrales, lista vacía, límites monetarios, precio cero, ausencia de precio, SKU aislados y carreras de modificaciones distintas.

## 4. Cantidades, medidas y control de cambios (DF-016, DF-031, DF-034)

### 4.1 Cantidades fraccionadas

- Permitir cantidades fraccionadas bajo doble habilitación: configuración general de empresa y configuración individual del producto vendible/variante. Si una está deshabilitada, solo cantidades enteras.
- Cada producto vendible dispone de unidad de medida base; su costo, precio de lista, umbrales y cotización se interpretan en dicha unidad.
- Máximo tres decimales de cantidad. Punto como separador decimal (150 cm = 1.5 metros). No confundir separador decimal y miles.
- Usar BigDecimal en Java y NUMERIC(18,3) en PostgreSQL para cantidades; no double/float ni conversiones a long que pierdan fracciones.
- Aceptar cantidades válidas dentro de los límites de precisión y rango aprobados; rechazar precisión excesiva o valores inválidos sin redondeos silenciosos. Mantener compatibilidad con cantidades enteras (5 y 5.000 representan la misma cantidad).
- Los umbrales mayoristas se expresan en la unidad base y respetan las mismas reglas de fraccionamiento. La comparación a igualdad debe ser numérica, no depender de escala de BigDecimal.
- Preparar los contratos para el futuro inventario en unidad base, sin implementar inventario ni conversiones de compras/movimientos en este MVP.

### 4.2 Configuración empresarial: única durante el alta

- La empresa define la modalidad de cantidades al inicializarse mediante análisis previo de negocio.
- Después del alta, rechazar modificaciones ordinarias de la configuración empresarial, incluso mediante API, edición genérica o perfil de administración empresarial. No abrir un simple interruptor de cambio posterior.
- Solo el superadministrador podrá autorizar y ejecutar una modificación excepcional. Habilitar posteriormente es más sencillo; deshabilitar requiere acta y análisis de impacto.
- Deshabilitar el fraccionamiento en un producto/variante por vía ordinaria no puede dejar umbrales fraccionados incompatibles. Si los hay, exigir corrección autorizada antes; conservar históricos.
- No convertir, truncar ni redondear cantidades históricas en migraciones o cambios de configuración.

### 4.3 Procedimiento obligatorio de deshabilitación excepcional (CC-PROC-001)

1. El administrador empresarial solicita el cambio y justifica su necesidad.
2. El superadministrador/soporte analiza impacto, identifica y contabiliza productos y variantes afectados, unidades, configuraciones y escalones fraccionados incompatibles.
3. Se genera un acta de cambio con identificación de empresa, solicitante/fecha, motivo, modalidad anterior/nueva, número y relación de afectados, criterio de corrección, compromiso del cliente y responsable de corregir.
4. El cliente se compromete a corregir los productos y los usuarios autorizados realizan correcciones auditadas sin alterar históricos.
5. Se verifica nuevamente toda la empresa. Si permanecen incompatibilidades, rechazar el cambio y mostrar los productos afectados y sus motivos.
6. Solo el superadministrador aprueba y ejecuta el cambio excepcional, vinculado al acta; el registro y la auditoría se confirman conjuntamente.
7. Conservar evidencias, resultado, actor, fecha/hora, valores previos/nuevos y referencia al acta. Registrar el cierre.

Este servicio podrá cobrarse por separado; NO se implementa su facturación. Documentar íntegramente el proceso en `docs/operations/deshabilitacion-fraccionamiento.md`. No se requiere un sistema general de gestión documental; un mecanismo mínimo de referencia/registro de control de cambios es suficiente si el Líder Técnico confirma su diseño. Impedir una carrera que introduzca nuevos umbrales incompatibles entre verificación y cambio.

### 4.4 Cambio de unidad de medida (DF-034)

- Permitir modificación ordinaria de unidad solo mientras no existan precios, costos, escalones ni historial comercial asociado, con autorización y auditoría.
- Si existe alguno, exigir informe de impacto, control de cambios y aprobación del superadministrador.
- No reinterpretar automáticamente importes o cantidades (S/ 20 por metro no equivale a S/ 20 por centímetro).
- Conservar históricos y evidencia de la conversión/corrección expresamente autorizada; no inventar factores ni políticas de conversión.
- Si el flujo completo de cambio excepcional requiere definición de migración histórica, mantener el rechazo seguro hasta contar con el diseño aprobado.

## 5. Moneda comercial y tipos de cambio (DF-017, DF-032, DF-033)

- Cada empresa elige su moneda comercial al inicializarse; por defecto sol peruano (PEN, símbolo S/). Todos los precios de venta y escalones de la empresa utilizan esta única moneda.
- Una vez inicializada, la moneda queda fija en mantenimiento ordinario. Cualquier cambio posterior requiere control formal de cambios, análisis de impacto y autorización del superadministrador. No relabelar ni convertir importes históricos de forma automática. No implementar ventas multimoneda.
- Los productos nuevos utilizan la moneda comercial empresarial; evitar la discrepancia con PEN por defecto del producto cuando el tenant tiene otra moneda.
- Los costos de adquisición pueden originarse en moneda extranjera. Registrar manualmente tipos de cambio diarios por empresa, fecha y par de monedas (origen/destino), con permiso y auditoría. La tasa expresa cuántas unidades de moneda local corresponden a una unidad de moneda origen.
- **Antecedente sustituido por PT-05 (22/11/2026):** anteriormente se admitía seleccionar la última tasa no posterior a la operación. La regla vigente exige tasa de la fecha de operación, tenant, par y tipo seleccionado; una tasa anterior solo puede ofrecerse para copia autorizada y auditada a esa fecha. Véase [EP09-001](CommerceCore_Acta_Refinamiento_EP09_001.md).
- Si no existe ninguna tasa aplicable, rechazar el registro de costo extranjero. No inventar una tasa, buscar una fuente automática ni usar una tasa de otra empresa. Costo en moneda local no requiere conversión extranjera.
- Conservar importe original, moneda original, fecha de operación, identificador y tipo de la tasa seleccionada, fecha y valor exacto aplicado, importe convertido a moneda local, actor y auditoría. El vínculo de registros anteriores sin identificador no debe inventarse. Corregir una tasa no recalcula costos históricos.
- Ejemplo actualizado por PT-05: para operación 17/11/2026 de USD 100 con última tasa del 16/11 de 3.730, primero se requiere registrar para el 17/11 la tasa del tipo elegido, manualmente o mediante copia autorizada de la anterior. Solo después puede resultar S/ 373.00. Se conserva la procedencia de la copia; no se aplica directamente la tasa del 16/11.
- Aislar mantenimiento y lectura de costos/tasas según autorización. Usar precisión decimal y política monetaria coherente con contratos existentes; documentar cualquier criterio de redondeo técnico y escalar cambios comerciales no aprobados.
- Analizar registros monetarios históricos discrepantes antes de migrar; no cambiar su significado.

## 6. Productos, variantes y atributos (DF-007, DF-010, DF-018, DF-021)

Tipos funcionales:

| Tipo | Función |
|---|---|
| SIMPLE | Producto vendible por sí mismo, con SKU, precio y configuración propios. |
| VARIABLE | Producto principal agrupador; no vendible, sin precio, costo o inventario propios. |
| VARIANT | Producto vendible perteneciente a un VARIABLE, con SKU, atributos y configuración propios. |
| COMPOSITE | Producto vendido como conjunto; respetar el alcance ya existente. No implementar BOM/inventario nuevos. |

- Evaluar y reutilizar el modelo de producto existente y la relación autorreferenciada `parent_id`, propuesta para compartir infraestructura de precios, auditoría y seguridad. El diseño definitivo corresponde al Líder Técnico.
- Cada variante posee SKU, atributos, descripción/datos comerciales pertinentes, unidad, configuración fraccionada, precios, costo, escalones, estado, publicación e historial independientes.
- Atributos extensibles (por ejemplo talla y color) sin multiplicar columnas específicas de cada rubro. Aplicar restricciones coherentes de unicidad de SKU y combinaciones de atributos dentro del alcance de empresa/producto.
- Solo un agrupador válido de la misma empresa puede ser padre de una variante. Impedir relaciones cruzadas entre empresas, ciclos, padres inexistentes y relaciones incompatibles; no crear nuevas variantes bajo un agrupador archivado.
- Si un VARIABLE carece de variantes visibles, permanece oculto en catálogo, sin cambiar su indicador. Si vuelve a existir al menos una variante visible, recupera la visibilidad automáticamente siempre que se mantengan las demás condiciones.
- Conservar la información de productos existentes en migraciones, sin inventar familias o reinterpretar SKU históricos.

## 7. Ciclo de vida, archivado y operaciones masivas (DF-009, DF-011–DF-014, DF-019, DF-025, DF-025A, DF-029, DF-030)

### 7.1 Estados aprobados y matriz de transición

| Estado | Significado | Destinos permitidos |
|---|---|---|
| DRAFT | Borrador; inicial | PENDING_RECEIPT, ACTIVE, ARCHIVED |
| PENDING_RECEIPT | Solicitado al proveedor, aún no recibido, estado manual | ACTIVE, INACTIVE, ARCHIVED |
| ACTIVE | Comercializable | INACTIVE, PENDING_RECEIPT, ARCHIVED |
| INACTIVE | Deshabilitado | ACTIVE, PENDING_RECEIPT, ARCHIVED |
| ARCHIVED | Archivado definitivo, borrado lógico | Ninguno |

- No regresar a DRAFT. ARCHIVED es terminal; no restaurar ni eliminar físicamente. Conservar relaciones y datos históricos. No usar ARCHIVED como estado de ocultamiento temporal.
- Solo ACTIVE puede habilitar publicación. Toda salida de ACTIVE deshabilita su propio indicador en la misma transacción. Volver a ACTIVE no publica automáticamente.
- El estado pendiente es manual; no representa pedidos de compra/recepciones automáticas ni obliga a registrar stock.
- Prohibir bypass de estado o archivado mediante actualización genérica, importación u otros endpoints.
- Auditar cada transición: empresa, producto/variante, usuario, estado anterior/nuevo, fecha/hora, motivo cuando sea exigible, cambio del indicador de publicación y correlación de operación.

### 7.2 Archivado de agrupadores (DF-029)

- No realizar archivado implícito en cascada.
- Archivar un VARIABLE es permitido solo si todas sus variantes están archivadas o quedarán archivadas explícitamente en la misma operación masiva válida.
- Si queda alguna no archivada, rechazar e identificar las variantes que bloquean la operación, sin revelar datos de terceros.
- Se permite archivar simultáneamente agrupador y todas sus variantes mediante selección explícita, con auditoría individual.
- Ningún registro archivado se reactiva. Mantener datos para consultas históricas autorizadas.

### 7.3 Operaciones masivas atómicas (DF-025A)

- Soportar individual y masivamente: activar, inactivar, cambiar a pendiente de recepción, publicar, ocultar, republicar y archivar.
- Selección explícita de productos/variantes y confirmación de acción. Validar todas las entidades, estados, pertenencia, permisos, restricciones de padre/hijo y versiones cuando corresponda.
- Motivo común obligatorio cuando aplique. Identificador de lote común (batch_id o equivalente) más auditoría individual por cada entidad.
- Alternativa aprobada: todo o nada. Si 1 de 20 no cumple, no se modifica ninguno. Informar cada producto que impide ejecutar y el motivo, sin exponer recursos de otra empresa.
- Validar el estado final conjunto al archivar un padre y sus variantes seleccionadas. Impedir que carreras concurrentes invaliden la comprobación. Ejecutar cambios y auditorías en una sola transacción; fallo de cualquier modificación o auditoría implica rollback total.
- No introducir ejecución parcial como modalidad alternativa del MVP.

### 7.4 Motivos requeridos (DF-025)

| Operación | Motivo |
|---|---|
| Suspender empresa | Obligatorio |
| Reactivar empresa | Obligatorio |
| Aprobar/rechazar exportación excepcional | Obligatorio |
| Archivar producto/variante | Obligatorio |
| Inactivar producto/variante | Obligatorio |
| Republicar producto/variante | Obligatorio |
| Ocultar voluntariamente producto/variante | Obligatorio |
| Primera publicación | No obligatorio |
| Primera activación | No obligatorio |

Todas las operaciones se auditan y requieren su autorización correspondiente, aun cuando el motivo no sea obligatorio. No exigir un flujo de doble aprobación en estas operaciones de producto: basta el permiso funcional adecuado.

## 8. Publicación y catálogo público (DF-008–DF-014, DF-020–DF-023)

**OBS-003 — arquitectura aprobada para G, pendiente de implementación.** Tablas independientes de publicación almacenarán la información comercial autorizada para exposición pública, separadas de la información editable del backoffice. Editar no actualiza la representación pública; publicar o republicar requiere autorización explícita y la actualiza. Retirar impide la exposición sin borrar el producto administrativo. La API pública consultará dicha representación y aplicará visibilidad empresarial, estados, variantes y auditoría. Costos, márgenes y datos privados no se copiarán. Excel no publica automáticamente. F conserva su evidencia histórica y no acredita esta arquitectura.

El diseño de G deberá resolver modelo y migración, historial/versionado, consistencia transaccional con F, productos, variantes, atributos e imágenes, precios publicados, aislamiento por tenant, caché y concurrencia. H condiciona la visibilidad al estado empresarial; I debe proveer permisos explícitos. No se aprueba implementación por este registro.

### 8.1 Indicadores y acciones

- Estado y publicación son conceptos independientes. Persistir indicador individual de publicación e información suficiente para distinguir primera publicación de republicación (el modelo exacto es decisión técnica).
- Primera publicación de entidad activa exige PRODUCT_PUBLISH; ocultamiento voluntario apaga indicador, mantiene estado activo y exige PRODUCT_UNPUBLISH; republicar una entidad anteriormente publicada, ocultada o desactivada exige PRODUCT_REPUBLISH. Cambiar estado requiere PRODUCT_STATUS_UPDATE o su equivalente aprobado.
- La publicación inicial no puede utilizarse para evadir la autorización especial de republicación. Crear o editar tampoco permite eludir controles. Las mismas reglas se aplican a productos y variantes.
- Inactivar un VARIABLE apaga únicamente su propio indicador; ocultar el principal tampoco altera los indicadores de variantes. Variantes conservan sus estados e indicadores, ocultas efectivamente mientras el principal no cumpla. Republicar el principal recupera visibilidad de las variantes activas/publicadas conservadas; no republicar cada variante por separado si nunca se apagó su propio indicador.
- Inactivar una variante apaga su indicador propio; reactivar no publica; si ya se publicó anteriormente, exige republicación explícita.
- Auditar cambios directos de estado/publicación, actor, valores anterior/nuevo, fecha/hora, motivo y correlación. No registrar falsa modificación individual de indicadores que solo se ocultan por visibilidad derivada.
- Publicar sin stock registrado está permitido; no presentar afirmaciones de existencias no verificadas.

### 8.2 Visibilidad efectiva

| Entidad | Condiciones |
|---|---|
| SIMPLE/COMPOSITE | Empresa habilitada, entidad ACTIVE y publicada. |
| VARIANT | Empresa habilitada; padre ACTIVE y publicado; variante ACTIVE y publicada. |
| VARIABLE | Empresa habilitada; principal ACTIVE y publicado; al menos una variante cumple su propia visibilidad. |

Todas las condiciones son simultáneas. Si alguna no se cumple, el registro no es visible en listados, filtros, búsquedas ni acceso directo.

- Cuando el principal se oculta únicamente por falta de variantes visibles, conservar su indicador; recupera visibilidad automáticamente al aparecer una variante válida. No exigir republicación del principal si su indicador nunca cambió.
- Las consultas públicas usan DTO/proyecciones de lista blanca; no reutilizar serialización de modelos administrativos. Mostrar exclusivamente datos autorizados y precio minorista (o «Consultar precio»). Excluir costo, escalones, proveedores, tasas de adquisición, datos internos y otros sensibles también de respuestas API y errores. No exponer una cotización mayorista mediante API pública.

### 8.3 Identificador público de empresa (DF-023)

- Slug globalmente único, solo minúsculas, dígitos y guiones; independiente de UUID interno y razón social.
- Ejemplos: `/catalogo/motorepuestos-diaz`, `/catalogo/bellas-sorpresas`.
- Fijo en el MVP, no cambia cuando cambia la razón social, suspensión o reactivación. No reasignarlo a otras empresas.
- Resolver catálogo por slug, aplicando los mismos controles de seguridad/visibilidad en todas las rutas públicas. Evitar colisiones concurrentes.
- Prever asignación controlada para empresas existentes sin publicar automáticamente registros ni sobrescribir identificadores históricos. Si se requiere una decisión sobre un slug histórico específico, documentar y pedir autorización.

### 8.4 Decisiones aprobadas en F.0 (DF-037–DF-046)

| Decisión | Regla aprobada |
|---|---|
| DF-037 | Un agrupador `ACTIVE` puede publicarse aunque ninguna variante esté visible. G aplica las condiciones de visibilidad efectiva de §8.2. |
| DF-038 | Una variante `ACTIVE` puede publicarse con independencia del estado o indicador de publicación del agrupador. Se conservan las restricciones de archivado de DF-029. |
| DF-039 | Las operaciones repetidas o incompatibles con el historial responden HTTP 409. La versión permanece intacta y no se genera auditoría exitosa. Se conserva la separación entre primera publicación, ocultamiento y republicación de §8.1. |
| DF-040 | Cada lote contiene una sola acción: `PUBLISH`, `UNPUBLISH` o `REPUBLISH`. La ejecución es atómica y usa un motivo común cuando corresponda. |
| DF-041 | La empresa configura cuatro límites independientes: cambios masivos de estado, primera publicación, ocultamiento y republicación. Cada límite tiene un valor por defecto de 100 y un mínimo de 1. Los valores iniciales se definen en el alta según la empresa y un administrador autorizado puede modificarlos. Sigue sin aprobarse un techo global de negocio. Se conserva el lote completo sin división automática. El exceso devuelve HTTP 422 con `BATCH_LIMIT_EXCEEDED`, el límite y la cantidad solicitada. La configuración se revela únicamente a usuarios autorizados. |
| DF-042 | El modo presentación combina campos ocultables configurados por empresa, activación individual por sesión y filtrado en backend, con RBAC vigente. Su implementación corresponde a una historia independiente fuera de F. |
| DF-043 | Los motivos de E y F se recortan en ambos extremos y admiten hasta 500 caracteres. Un motivo vacío tras el recorte es inválido si es obligatorio. El incumplimiento devuelve HTTP 400. La obligatoriedad se rige por §7.4. |
| DF-044 | `PATCH /api/v1/tenants/{tenantId}/products/{productId}/publication` y `POST /api/v1/tenants/{tenantId}/products/publication-changes` reciben acciones explícitas `PUBLISH`, `UNPUBLISH` o `REPUBLISH` y control optimista de versiones. El éxito devuelve HTTP 200 con `correlationId`. Se usa HTTP 409 estructurado para conflictos y HTTP 422 ante exceso del límite. |
| DF-045 | `GET` y `PATCH /api/v1/tenants/{tenantId}/catalog-settings` requieren `CATALOG_SETTINGS_READ` y `CATALOG_SETTINGS_UPDATE` respectivamente. Los valores se inicializan en el alta. La modificación posterior por un administrador autorizado usa control de versiones y auditoría antes/después. El fraccionamiento mantiene el procedimiento excepcional de §4.2–4.3. |
| DF-046 | Los cambios de configuración y los lotes usan el mismo bloqueo transaccional por empresa. El orden depende de quién adquiere el bloqueo primero. Bajo el bloqueo se lee y valida la configuración vigente. Se mantiene la autorización antes y después del bloqueo conforme a QA-E-001. |

DF-044 fija los códigos `PRODUCT_NOT_ACTIVE`, `ALREADY_PUBLISHED`, `NEVER_PUBLISHED`, `REPUBLISH_REQUIRED`, `ALREADY_UNPUBLISHED`, `VERSION_CONFLICT` y `CONCURRENT_MODIFICATION`. Su asignación por acción y la precedencia cuando concurren varias causas se detallarán en F.1.4 con aprobación del arquitecto. La respuesta debe preservar el 404 para solicitudes denegadas o referencias ajenas o inexistentes y la confidencialidad del límite.

La arquitectura de configuración tipada por dominio, la tabla propuesta y el plan de corte del fraccionamiento se registran en [ADR-018](../adr/ADR-018-configuracion-tipificada-de-catalogo.md). Los hitos y dependencias se registran en el [plan F.0](plan-ejecucion.md#f0--consolidación-del-refinamiento).

### 8.5 Administración de configuración (DF-047 y DF-048)

- **DF-047.** `GET /api/v1/tenants/{tenantId}/catalog-settings` exige `CATALOG_SETTINGS_READ`. `PATCH` exige simultáneamente la condición de administrador activo de la empresa, `CATALOG_SETTINGS_UPDATE`, empresa activa y cuenta activa. Registrar ambos permisos en una nueva migración del catálogo de permisos, sin concesiones automáticas a TENANT_ADMIN. El aprovisionamiento definitivo corresponde a I. El PATCH exitoso devuelve un comprobante de la operación que permite correlacionar la auditoría. La configuración se consulta mediante GET con permiso de lectura.
- **DF-048.** PATCH modifica únicamente `maxBatchStatusChanges`, `maxBatchPublish`, `maxBatchUnpublish` y `maxBatchRepublish`. Los límites son enteros positivos y los campos omitidos se conservan. `version` y `reason` son obligatorios. El motivo se recorta, debe contener texto y admite hasta 500 caracteres. Se rechazan solicitudes vacías, valores inválidos, campos desconocidos y cambios de fraccionamiento o modo presentación. La autorización se comprueba antes y después del bloqueo empresarial de Catalog. Bajo el bloqueo se lee la configuración vigente, se verifica la versión y se actualizan los parámetros solicitados de forma atómica con un único incremento de versión. Actor, empresa, motivo, valores anterior y posterior y correlación se registran en la misma transacción. La API devuelve 200 por éxito, 400 por entrada inválida, 401 por autenticación inválida, 404 por ausencia o denegación y 409 por versión obsoleta, falta de cambio efectivo o conflicto concurrente. Se conservan Problem Details y OpenAPI.

### 8.6 Límites, motivos y errores de cambios de estado (DF-049 y DF-050)

- **DF-049.** En E, la autenticación precede a la validación de estructura y motivo. El orden de respuesta es 401 por autenticación, 400 por estructura inválida, 404 por denegación o falta de pertenencia, 422 por exceso del límite y 409 por conflictos de versión o estado. Se conservan los conflictos agrupados de E y el 404 indistinguible para productos ajenos o inexistentes. Los lotes usan `max_batch_status_changes` vigente, leído bajo el bloqueo de Catalog tras revalidar autorización y pertenencia. El lote se procesa sin división automática. DF-043 se aplica a los cambios de estado individuales y masivos con la obligatoriedad de motivo ya aprobada.
- **DF-050.** El mecanismo centralizado devuelve `title` y `message` para frontend y conserva Problem Details, incluidos `detail`, `status`, `correlationId` y los demás campos existentes. `message` es coherente con `detail` y excluye datos sensibles. El HTTP 422 de límite incorpora `code: BATCH_LIMIT_EXCEEDED`, `maxAllowed` y `requestedCount` únicamente tras verificar autorización y pertenencia. Se conserva el desafío Bearer en 401. Las respuestas que se produzcan fuera de los manejadores centrales y requieran cambios más amplios quedan sujetas a seguimiento transversal.

### 8.7 Matriz de publicación (DF-051 y DF-052)

DF-051 establece para `ACTIVE` las siguientes decisiones según los indicadores `published` y `ever_published`:

| Acción | Nunca publicado | Publicado | Publicado anteriormente y oculto |
|---|---|---|---|
| PUBLISH | Permitido | ALREADY_PUBLISHED | REPUBLISH_REQUIRED |
| UNPUBLISH | NEVER_PUBLISHED | Permitido | ALREADY_UNPUBLISHED |
| REPUBLISH | NEVER_PUBLISHED | ALREADY_PUBLISHED | Permitido |

Para todo estado distinto de `ACTIVE`, la acción produce `PRODUCT_NOT_ACTIVE`. `VERSION_CONFLICT` y `CONCURRENT_MODIFICATION` se reservan para las comprobaciones transaccionales de F.2. DF-052 exige una acción explícita común, identificadores y versiones válidos sin duplicados, motivo obligatorio para ocultar y republicar, y motivo opcional para la primera publicación. Los motivos se recortan y se limitan a 500 caracteres conforme a DF-043. Se conservan DF-037 y DF-038.

### 8.8 Cierre técnico de F

F.0–F.4.2 y F.5 están cerrados técnicamente para DF-037–DF-052. La evidencia consolidada y la trazabilidad por subhito constan en el [plan de ejecución](plan-ejecucion.md#f5--cierre-técnico-del-incremento-f) y la [matriz de trazabilidad](../security/trazabilidad-refinamiento.md). La cobertura comprende configuración de Catalog y su inicialización, V11–V13, permisos sin concesiones automáticas, PATCH de publicación individual, POST de cambios masivos, contratos de error/OpenAPI, reglas de publicación, aislamiento, auditoría, atomicidad y las pruebas concurrentes focalizadas de F.4.2. La última ejecución concurrente acreditó siete pruebas aprobadas con PostgreSQL y Keycloak temporales.

El cierre es técnico y no constituye aceptación independiente ni certificación de producción. Siguen pendientes la regresión integral, QA-E-004, la comprobación del logging efectivo en producción y la coordinación transversal de suspensión/revocación hasta el commit en H e I. G debe resolver visibilidad pública efectiva; el modo presentación de DF-042 permanece en una historia independiente. No iniciar G por este cierre.

## 9. Ciclo de empresa y exportaciones excepcionales (DF-015, DF-024, DF-025)

### 9.1 Suspensión y reactivación

- Solo un superadministrador de plataforma puede autorizar y ejecutar suspensión/reactivación en el MVP. Un único superadministrador es suficiente; no se exige segundo aprobador.
- Motivo obligatorio y auditoría administrativa, con estado previo/nuevo, actor, fecha/hora y empresa. No alterar destructivamente información.
- La suspensión deshabilita el catálogo público completo, incluidas búsquedas y acceso directo. Actúa por encima de los indicadores individuales de publicación. Conservar estados e indicadores, no ejecutar cambios masivos de productos.
- Usuarios operativos no administradores pierden acceso al contexto de la empresa suspendida, incluso con sesiones/tokens previamente emitidos. El administrador de empresa con membresía y cuenta válidas conserva exclusivamente lecturas autorizadas; los permisos de escritura que posea no anulan el modo lectura.
- Al reactivar, restablecer automáticamente catálogo y accesos permitidos según estados, indicadores, membresías y permisos vigentes. No recuperar permisos revocados ni indicadores individuales ya apagados. No exigir republicación masiva.
- No afectar otras empresas del mismo usuario. Validar el estado y autorizaciones actuales al ejecutar operaciones; evitar carreras de suspensión/revocación con escrituras en curso, coordinando las transacciones sin debilitar seguridad.

### 9.2 Modo lectura del administrador suspendido

| Operación | Regla |
|---|---|
| Consultar productos y variantes, incluidos históricos autorizados | Según permiso de lectura |
| Consultar precios y escalones | Según permisos correspondientes |
| Consultar costos privados | Solo con permiso explícito de costo |
| Consultar usuarios y roles | Según permisos de consulta |
| Consultar auditoría | Según permiso de lectura de auditoría |
| Crear, editar, archivar, cambiar estado, publicar, republicar, importar | Denegado |
| Administrar usuarios, membresías y permisos | Denegado |
| Exportar información | Denegado por defecto; solo excepción definida abajo |
| Acceder al catálogo público | Denegado |

No habilitar lectura a operadores por tener permisos de consulta. La excepción de solicitud y exportación autorizada no habilita modificaciones empresariales; las actuaciones de plataforma y auditorías propias del flujo son independientes.

### 9.3 Exportación excepcional de empresa suspendida (DF-024)

- El administrador solicita una exportación específica. Cada exportación requiere aprobación individual de un superadministrador. No es un permiso general de exportaciones ilimitadas.
- Autorización temporal vinculada a solicitante, empresa y solicitud; mínimo 1 hora, máximo 3 horas, inicio/vencimiento explícitos. El permiso funcional propuesto es TENANT_SUSPENDED_EXPORT, con grant temporal específico y control de uso; nunca basta un permiso permanente.
- La aprobación sirve para esa exportación: una vez utilizada no permite otra. Revocable antes de utilizarse; vencimiento automático. Verificar vigencia y consumo en backend y manejar carreras de consumo para impedir duplicación.
- La autorización no reactiva la empresa, no habilita escritura ni otorga lecturas sensibles adicionales. Comprobar membresía, cuenta, contexto y permisos vigentes; no permitir que otra persona o empresa use el grant.
- Solo exportar nombre del producto, precio de lista y características comerciales expresamente permitidas. Aplicar lista blanca también en variantes, columnas, metadatos y respuestas; no incluir SKU u otros campos no aprobados como columnas adicionales, ni atributos privados disfrazados de características.
- Prohibidos: costo de adquisición, proveedores, escalones mayoristas, inventario y cualquier otro dato sensible, incluso si el administrador está autorizado a consultarlo por otras vías.
- Auditar solicitud, aprobación, rechazo, revocación y exportación/consumo; motivos obligatorios en aprobación/rechazo. Registrar identidad de solicitante y superadministrador, empresa, timestamps, alcance autorizado e identificador de solicitud, sin volcar datos sensibles.
- No implementar exportación general sin aprobación ni permitir reutilización del archivo mediante un endpoint de descarga sin control de autorización. Definir el formato técnico y manejo de reintentos de forma segura, sin ampliar datos/alcance.

## 10. Perfiles, permisos y delegación (DF-026, DF-035, DF-036)

**OBS-002:** la plantilla funcional Administrador incluye `PRODUCT_COST_READ` y `PRODUCT_COST_UPDATE` mediante asignaciones explícitas RBAC. Ser administrador o tener `TENANT_ADMIN` no otorga implícitamente costos. Lectura y escritura son independientes; las asignaciones a otros roles respetan delegación y el backend verifica el acceso. El aprovisionamiento definitivo corresponde a I.

### 10.1 Perfiles históricos y plantillas vigentes

La tabla siguiente conserva nomenclatura histórica, no define las plantillas funcionales ni grants actuales. La matriz vigente de Administrador, Gestor, Editor y Consulta interna consta en EP02-002 y EP09-001; el mapeo a perfiles técnicos y su aprovisionamiento requieren diseño. No se conceden permisos implícitos.

| Perfil | Responsabilidad funcional |
|---|---|
| TENANT_ADMIN | Administrar empresa y usuarios; delegar permisos autorizados; conservar exactamente permisos base existentes. |
| CATALOG_MANAGER | Crear/editar y consultar productos/variantes; estados, archivado y operaciones masivas del ámbito catálogo. |
| PRICING_MANAGER | Consultar/modificar precios de venta, administrar escalones mayoristas. |
| COST_MANAGER | Consultar/modificar costos y registrar/corregir tipos de cambio. |
| PUBLICATION_MANAGER | Publicar, ocultar y republicar con los permisos separados correspondientes. |
| SALES_OPERATOR | Consultar productos y realizar cotizaciones autorizadas; no administra precios ni costos. |
| INVENTORY_MANAGER | Reservado para futuro sprint, sin privilegios ni funcionalidades de inventario en este desarrollo. |

- Se pueden combinar perfiles. Segregar lectura y escritura de costos respecto de ventas. TENANT_ADMIN no obtiene acceso automático a costos ni nuevos permisos comerciales.
- Mantener los cinco permisos de precios reportados: PRODUCT_READ, PRODUCT_PRICE_TIER_READ, PRODUCT_COST_READ, PRODUCT_PRICE_UPDATE, PRODUCT_COST_UPDATE. Verificar su implementación exacta y asignar únicamente lo necesario para cada responsabilidad. La cotización debe entregar el resultado comercial autorizado sin costos y sin ampliar acceso no aprobado a configuración de escalones.
- Permisos de estado/publicación propuestos: PRODUCT_STATUS_UPDATE, PRODUCT_PUBLISH, PRODUCT_UNPUBLISH, PRODUCT_REPUBLISH. Implementar nomenclatura coherente con RBAC existente; separar otras capacidades sensibles según responsabilidad y documentar matriz acción-permiso-perfil.
- No inventar permisos globales o wildcard. Las pruebas deben demostrar autorización positiva y negativa por permiso, no solo por rol amplio.

### 10.2 Aprovisionamiento y delegación

1. El superadministrador habilita explícitamente para cada empresa los perfiles comerciales preaprobados/contratados.
2. El superadministrador concede inicialmente los perfiles autorizados a usuarios designados, tanto para empresas nuevas como existentes, mediante operación de plataforma limitada y auditada. No utilizar SQL manual como solución regular.
3. El administrador empresarial solo delega permisos que posee y está autorizado a conceder, para la misma empresa; no puede habilitar perfiles no autorizados, escalar a superadministrador ni autoasignarse permisos que no posee.
4. Revocaciones y concesiones se auditan. Verificar estado/membresía/permiso vigente en cada operación; tokens previos no prevalecen sobre revocación/suspensión.
5. Superadministrador y permisos de plataforma son distintos de la autorización en contexto empresarial. No permitir al administrador suspender o reactivar su empresa ni gestionar excepciones de exportación como aprobador.

Pruebas: provisionamiento real de una empresa existente y una nueva, concesión inicial auditada, delegación válida e inválida, revocación con sesión previa, aislamiento, perfiles separados, suspensión de empresa y conservación de los tres permisos exactos de TENANT_ADMIN. Fixtures solo para pruebas temporales, no mecanismo comercial.

## 11. Plan de ejecución y criterios de aceptación (actualizar según estado real)

| Incremento | Trabajo concreto | Evidencia mínima de cierre |
|---|---|---|
| A.4 | Cierre de precios existentes y contrato OpenAPI | Seis operaciones, esquema servido exhaustivo de solicitudes/respuestas/errores, seguridad, tipos/formatos/obligatoriedad/nulabilidad/$ref, pruebas HTTP y regresión. |
| B | Cantidades fraccionadas, medidas y configuración inicial/control de cambios | Tenant y SKU ambos habilitados, validaciones BigDecimal, umbrales decimales, compatibilidad enteros, bloqueo de cambios ordinarios, procedimiento CC-PROC-001, autorización/acta e incompatibilidades. |
| C | Moneda y tipos de cambio | Evidencia histórica: moneda fija, PEN, TC vigente o último anterior e instantánea. PT-05 sustituye funcionalmente el uso directo de tasa anterior; su adecuación técnica está pendiente según EP09-001. |
| D | Productos y variantes | Migración conservadora, agrupador no vendible, SKU y atributos independientes, aislamiento y cotización por SKU. |
| E | Estados, archivado y operaciones masivas de estado | Matriz completa DF-030, terminal ARCHIVED, padre/variantes, motivos, rollback atómico y auditoría individual/lote. |
| F | Configuración de Catalog y publicación individual/masiva | DF-037–DF-052. Cerrado técnicamente según §8.8. Permisos distintos, historial persistente, lotes atómicos con límites por empresa y motivos. Visibilidad efectiva en G y modo presentación en historia independiente. Aceptación independiente y controles pendientes según el plan. |
| G | Catálogo público | Slug único/inmutable, matriz de visibilidad, padre sin variantes visibles, precio NULL vs cero, lista/búsqueda/directo, lista blanca de datos. |
| H | Suspensión/reactivación, lectura y exportación excepcional | Sesiones previas, admin solo lectura, operador bloqueado, catálogo restaurado automáticamente, autorización de 1–3h por exportación, consumo/caducidad/revocación, datos permitidos exclusivamente. |
| I | Perfiles y concesión de plataforma | Aprovisionamiento real, permisos exactos por perfil, prueba positiva/negativa, no escalada ni ampliación de TENANT_ADMIN, revocación y auditoría. |
| QA | Regresión integral y entrega | Migraciones desde cero y actualización, pruebas unitarias/integración/empaquetado, contratos vigentes, trazabilidad completa, exportación sanitizada. |

Se permite adelantar componentes técnicos estrictamente necesarios de un incremento dependiente (por ejemplo, permisos base para probar una capacidad) sin expandir alcance ni perder la trazabilidad. Registrar el motivo y no duplicar trabajo. Los estados de las fases anteriores no son prueba de que hayan sido aceptadas.

### 11.1 Cierre preciso de A.4

Rutas relativas al producto: GET /prices, GET /prices/tiers, GET /prices/quote, GET /prices/cost, PUT /prices/sale y PUT /prices/cost.

Comprobar OpenAPI servido real: método/ruta/parámetros, request, éxito, errores, media types, HTTP aplicables, tipos, formato, campos requeridos, nulabilidad, restricciones, seguridad Bearer, referencias de esquema resueltas y ausencia de información no autorizada. Contrastar contra expectativas explícitas independientes del documento generado; no limitarse a comprobar existencia de rutas. No inventar contratos.

Mantener evidencia anterior de carreras distintas, venta/costo, rollback auditoría y permisos. No declarar el contrato cerrado por añadir únicamente anotaciones. Actualizar y repetir verificaciones si B–I cambian dichos contratos.

### 11.2 QA transversal obligatorio

- Dos empresas y usuarios con perfiles distintos; comprobar aislamiento de todas las rutas, operaciones masivas, tipos de cambio y exportaciones.
- Probar accesos directos, sesiones previas y permisos revocados, no confiar en ocultar botones ni en claims obsoletos.
- Validar frontera de escalones enteros/decimales (debajo, exactamente, por encima), lista vacía, no agrupación por SKU, precio cero, ausencia de precio de lista, no exponerse costo ni escalones públicamente.
- Validar concurrencia de precio/costo, configuración/umbrales, publicación/estados, suspensión/revocación y consumo de exportaciones según el diseño. Confirmar un único ganador, datos persistidos y auditoría; no solo códigos HTTP.
- Validar rollback por fallo de auditoría, operación masiva con un elemento inválido, cruce de empresas, empresa suspendida y versiones incompatibles. Nunca una actualización parcial no autorizada.
- Verificar todas las transiciones DF-030 (positivas y negativas), archivado sin cascada, ausencia de borrado físico, recuperación del catálogo con indicadores conservados, producto sin variantes visibles y publicación sin stock.
- Pruebas de exportación: sin aprobación, intento por otra persona/empresa, duración <1h o >3h, antes de vigencia, al vencimiento, revocación, doble consumo concurrente, aprobación única, exclusión de cada campo privado y auditoría.
- Validar migraciones nuevas, restricciones, datos anteriores y compatibilidad de API. No alterar V1–V5.

Ejecutar las pruebas focalizadas durante cada incremento; al completar el alcance ejecutar desde el último estado real:

```text
mvn clean test
mvn clean verify "-DskipITs=false"
git diff --check
```

Usar el comando Maven equivalente que ya funcione en el entorno del usuario, respetando las configuraciones de tests. Informar resultados reales: número de tests Surefire y Failsafe, fallos, errores, omitidos, código de salida y evidencia de la última ejecución. Si se modifica código después, repetir la verificación pertinente y regresión final.

Investigar el mensaje conocido de cierre de Failsafe. BUILD SUCCESS por sí solo no demuestra que se resolvió. Si permanece, registrar evidencia, diagnóstico, impacto y siguiente acción; no ocultarlo ni fabricar un conteo.

## 12. Entrega y exportación independiente

Actualizar documentación de precios, API administrativa, seguridad, control de cambios, catálogo público y concesión de perfiles. Registrar por DF/HU/CA la regla, implementación (archivo/migración/contrato), prueba, resultado actual, pendiente y estado de aceptación. Usar nombres y convenciones reales del repositorio.

Al finalizar, generar una exportación integral del estado actual del repositorio (no confundir con el compendio anterior a cambios). Utilizar commercecore-audit-export si está instalada; si no, proceder con la alternativa sin detener la tarea:

- Un único Markdown sanitizado con fecha/corte, rama/HEAD, estado Git, árbol/manifiesto, archivos completos y separadores por ruta, evidencia de pruebas y exclusiones.
- Incluir pom.xml, archivos properties/configuración, src/main y src/test completos, migraciones Flyway, archivos relevantes de Docker/CI, .gitignore, AGENTS.md y documentación/backlog/ADR/contratos. Incluir cambios no confirmados y archivos nuevos relevantes.
- Excluir .git, .idea, .mvn según alcance solicitado, target, binarios, archivos temporales, caches, compendios anteriores, credenciales y datos sensibles reales. Mantener placeholders de configuración y declarar exclusiones/redacciones. No copiar claves/tokens/passwords reales. Evitar que el compendio se incluya a sí mismo.
- No alterar el código para producir la exportación, ni agregar commits. Informar ruta del archivo, número de archivos y advertencias de cobertura. Etiquetar como parcial si existen pendientes; nunca presentar una instantánea parcial como aceptación definitiva.

## 13. Criterio global de finalización

El objetivo se considera técnicamente completo únicamente si:

1. Todas las reglas DF-006 a DF-050 y DF-025A aplicables al backend actual están implementadas o se ha respetado explícitamente su alcance diferido aprobado (inventarios, modo presentación y demás no objetivos).
2. Cada incremento A.4–I tiene evidencia de verificación y trazabilidad; los contratos vigentes se corresponden con la API real.
3. Regresión final ejecutada después del último cambio, sin fallos ni omisiones no justificadas.
4. Las restricciones de seguridad, auditoría, aislamiento, migraciones, privacidad y no borrado físico están verificadas.
5. El compendio integral sanitizado está disponible para QA independiente.

Si hay un bloqueo real, informar alcance exacto, evidencia, intento realizado, impacto y decisión necesaria. Continuar tareas independientes mientras sea seguro. No usar un informe parcial como sustituto de desarrollo y verificación.

Formato de entrega: estado COMPLETADO / INCOMPLETO / BLOQUEADO, incrementos y DF, archivos y migraciones cambiados, pruebas reales, incidencias/riesgos, enlaces o rutas de documentación y compendio, confirmación de restricciones, siguiente paso. La aceptación técnica y funcional independiente corresponde a Miguel Díaz y al PO/QA, no a Codex.


> **Actualización CODEX-REF-EP02-002:** La [matriz canónica y acta de las 25 definiciones](CommerceCore_Acta_Refinamiento_EP02_002.md) prevalecen sobre redacciones funcionales anteriores incompatibles. Definiciones 01–24 aprobadas; 25 mantiene principios aprobados y detalle pendiente dentro de HU-030. MFA TOTP es obligatorio para administradores empresariales y opcional para otros usuarios; WebAuthn sigue obligatorio para ambos superadministradores. OBS-001 conserva tres permisos de publicación; OBS-002 exige asignación explícita de costos; DIF-001–005 está resuelto. EP-02 sigue abierta. F conserva cierre técnico histórico, sin aceptación independiente.


### CODEX-REF-EP03-001 — estado funcional

EP-03 (HU-007–HU-010) queda en **REFINAMIENTO FUNCIONAL APROBADO**. El [acta con reglas, criterios y brechas](CommerceCore_Acta_Refinamiento_EP03_001.md) incorpora EP03-002 y resuelve la recuperación individual de 11–20 y campos de categoría. OBS-003 y representación pública independiente corresponden a G; PENDIENTE_PUBLICACION es un estado funcional de publicación, no del ciclo operativo. Su coexistencia con despublicación requiere diseño. EP-04 (HU-011, HU-012, HU-013 y HU-021) sigue para refinamiento. No se modifica el alcance histórico verificado de D/E/F ni se declara aceptación independiente.


### CODEX-REF-EP04-001 — estado funcional

EP-04 y HU-011, HU-012, HU-013, HU-021: **REFINAMIENTO FUNCIONAL APROBADO, 43/43**. El [acta canónica](CommerceCore_Acta_Refinamiento_EP04_001.md) registra contraste, criterios futuros, diferencias y dependencia OBS-003. Cierre técnico y aceptación independiente pendientes. DIF-006/007 registran futuras capacidades de composición. EP-09 es la siguiente épica para refinamiento. Los cierres D/E/F conservan su alcance histórico.

EP04-002 registra en el [acta](CommerceCore_Acta_Refinamiento_EP04_001.md#registro-de-observaciones-obs-006obs-010--ep04-002) la resolución documental de OBS-006–010. Permanecen pendientes el índice parcial de variantes, migración conservadora y protección histórica de BOM, regularización autorizada de STANDARD, consistencia con publicaciones vigentes y transición explícita de permisos BOM. No se modifican V1/V8; EP-09/HU-020 sigue para refinamiento.


### CODEX-REF-EP09-001 — HU-020

EP-09/HU-020: **REFINAMIENTO FUNCIONAL APROBADO, 31/31; PT-01–PT-05 aprobadas**. El [acta canónica](CommerceCore_Acta_Refinamiento_EP09_001.md) conserva matriz RBAC, criterios futuros y contraste de V5–V8. PT-05 sustituye el uso directo automático de tasa anterior por tasa de la fecha de operación y copia histórica solo con autorización. Las evidencias históricas no acreditan las nuevas reglas. Implementación, contraste técnico definitivo, regresión integral y aceptación independiente pendientes; el siguiente incremento técnico requiere Definition of Ready y autorización.

**D1–D6:** arquitectura B aprobada conceptualmente: tasas diarias tipadas y revisiones inmutables, V7 sin tipo conservada, contratos con tipo explícito, idempotencia por solicitud, zona IANA empresarial y evidencia histórica de conversiones. El [diseño físico](CommerceCore_Diseno_Tecnico_EP09_003.md) y [ADR-019](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md) están propuestos para revisión. P1 no autorizado; G e I fuera de P1.

**EP09-004:** OBS-EP09-011–019 aprobadas. OBS-013 modifica PT-03 para normalizar nuevas tasas tipadas a seis decimales HALF_UP sin alterar V7. Primera revisión y FK diferible, inmutabilidad, separación P1/P2/P3 y aviso al ingresar al módulo están documentados en el [diseño consolidado](CommerceCore_Diseno_Tecnico_EP09_003.md). ADR/diseño físico pendientes de revisión final; P1–P5 no autorizados.

### CODEX-DOC-EP09-005 — consolidación arquitectónica R1

R1-01–R1-07 fueron aprobadas conceptualmente por el Líder Técnico el 24/11/2026. El [ADR-019](../adr/ADR-019-tipos-cambio-revisiones-inmutables.md) registra las decisiones y el [diseño EP09-003](CommerceCore_Diseno_Tecnico_EP09_003.md) detalla el modelo propuesto, matriz y pruebas futuras. El [catálogo PostgreSQL](../security/postgresql-roles-privilegios-triggers.md) documenta roles, privilegios, funciones y triggers como propuestas, sin grants ni objetos creados. Se mantienen ADR-019 y diseño físico en revisión final, estrategia Flyway pendiente y P1 no autorizado. No se ejecutaron pruebas ni se modificó código, SQL, configuración o base de datos.

### CODEX-DESIGN-DB-002 — dirección vigente

Flyway A está aprobada para consolidar la nueva línea base de CommerceCore antes de su primera liberación. Sustituye la propuesta aditiva de los cortes anteriores para instalaciones nuevas. La alternativa B de datos tipados de ADR-019 y D2 se conservan. La [propuesta de reconstrucción](CommerceCore_Diseno_Reconstruccion_Flyway_DB_002.md) preserva garantías V1–V13 y legados V7 con consumidores y datos locales. La declaración del Líder Técnico sobre ausencia de versión liberada no acredita el contenido de las bases locales ni permite borrar datos.

OBS-EP09-020–025 incorporan privilegios técnicos y [Audit centralizado](../security/audit-centralizado-p1.md) a P1. El [diseño de tasas](CommerceCore_Diseno_Tecnico_EP09_003.md#consolidación-db-002--obs-ep09-020025) incluye controles propuestos para secuencia monotónica e invariantes al COMMIT. P2 conserva REST, copia, idempotencia y aviso. P3 conserva conversión e historial. G, H e I siguen separados. ADR-019 y línea base requieren revisión física. La reconstrucción y P1 esperan autorización expresa.

### CODEX-IMPL-P1-001 — aprobación física y candidata aislada

El Líder Técnico aprueba el diseño físico P1 de ADR-019, los seis bloques Flyway y los controles y roles técnicos de DB-002. P1.1 materializa y verifica la candidata fuera de la ubicación Flyway del runtime. La [evidencia y manifiesto](CommerceCore_P1_1_Linea_Base_Verificacion.md) y el [estado de épicas/HU](CommerceCore_Estado_Epicas_HU.md) registran el corte. P1.2 espera autorización y P1.3/P1.4 siguen pendientes. P2/P3 conservan contratos y autorizaciones independientes.

### CODEX-IMPL-P1-002 — Audit centralizado en candidata

El escritor JTA común de Audit y cinco recorders ya están adaptados a V5 candidato. QA-P1-001 bloquea el cierre de onboarding con `commercecore_runtime` por capacidad de bloqueo de filas de Identity. La [evidencia Audit](../security/audit-centralizado-p1.md) distingue esa brecha de los permisos de Audit y registra QA-P1-002–004. Pendientes la decisión de QA-P1-001, autorización P1.3, P1.4, promoción coordinada y aceptación independiente. HU-019 conserva pendientes funcionales y operativos.

### CODEX-IMPL-P1-002-R1 — cierre técnico P1.2 propuesto

QA-P1-001 se resolvió conforme a QA-P1-001-D01. La función Identity de V2 y su consumidor JDBC preservan el bloqueo de cuentas sin UPDATE para runtime. Alta, auditoría correlacionada y rollback integral acreditados con OIDC y PostgreSQL temporales. Las 32 pruebas focalizadas del nuevo corte pasaron. [Evidencia R1](../security/audit-centralizado-p1.md#qa-p1-001-d01--resolución-y-verificación-r1). La candidata permanece aislada. P1.3, P1.4, la activación coordinada y la aceptación independiente mantienen sus gates. QA-P1-002–004 y el alcance restante de HU-019 siguen pendientes.

### CODEX-IMPL-P1-003 — Alta y corrección internas de tasas tipadas

El Líder Técnico confirmó el cierre técnico de P1.2 y la resolución de QA-P1-001. Con el diseño físico P1 aprobado, Catalog incorpora alta manual tipada y corrección por nueva revisión. Identity y Tenant revalidan después del bloqueo Catalog. La corrección usa CAS y mantiene la revisión, el puntero y Audit en una sola JTA. El permiso efectivo es `PURCHASE_EXCHANGE_RATE_UPDATE` con asignación explícita. P2 podrá llamar a los servicios internos bajo su propia autorización. PT-05, activación coordinada, QA-P1-002–004, P1.4 y aceptación independiente conservan gates propios. [Contrato y evidencia](CommerceCore_Diseno_Tecnico_EP09_003.md#p13--contrato-interno-de-tasas-tipadas).

### CODEX-DOR-EP03-003 — HU-010 · 27/11/2026

ATTR-D01–D08 aprobadas funcionalmente y formalizadas. La inspección estática recomienda **DOR_READY_WITH_CONDITIONS**. HU-010.1, .2 y .3 se ejecutarán en WIP 1, cada uno con autorización independiente. V9 se reserva como siguiente migración incremental y su ejecución depende de las condiciones de integridad y preservación del legado. La actividad actual tiene alcance documental. HU-021, G/H/I, DIF-008 y P2–P5 conservan sus gates. [Acta](CommerceCore_Acta_Refinamiento_EP03_001.md#hu-010--decisiones-aprobadas-el-27112026) · [Dictamen y plan](plan-ejecucion.md#codex-dor-ep03-003--dictamen-y-gates-de-hu-010).
