# Acta CODEX-REF-EP03-001 — Categorías y productos

**Aprobación funcional:** Miguel Ángel Díaz Arica, 19/11/2026. **Estado EP-03: REFINAMIENTO FUNCIONAL APROBADO** para HU-007–HU-010. Este estado no acredita diseño técnico, implementación, pruebas ni aceptación independiente. Los números siguientes son referencias de sesión, no nuevos IDs oficiales.

## HU-007 — Categorías, definiciones 01–05

**Aprobación de entrada, 26/11/2026.** El Líder Técnico aprobó expresamente CAT-D01–D06.

CAT-D01 fija código exacto e inmutable y unicidad de nombre recortado e insensible a mayúsculas, con tildes distintas y reserva tras baja. CAT-D02 fija ACTIVE de alta, DELETED terminal, orden opcional no negativo y control optimista desde 0. CAT-D03 fija secundarias para SIMPLE, COMPOSITE y VARIABLE con autorización PRODUCT_CREATE/UPDATE y conservación de asociaciones inactivas existentes. VARIANT conserva su contrato hasta EP-04. CAT-D04 protege productos no archivados y subcategorías no eliminadas; conserva referencias históricas, incluidos atributos. CAT-D05 exige los cuatro permisos explícitos, conserva CATEGORY_MANAGE y excluye concesiones automáticas. CAT-D06 autoriza V7 con diagnósticos previos, preservación de datos, valores iniciales aprobados y mínimo privilegio.

La definición 05 queda para G y la gestión de atributos vinculados para HU-010.

01. Jerarquía hasta tres niveles, sin dependencias circulares. 02. Código interno, nombre y estado son obligatorios; descripción, categoría padre y orden de presentación son opcionales. Código único por empresa y nombre único entre categorías del mismo nivel y padre. 03. Cada producto tiene una categoría principal y puede asociarse a categorías secundarias. 04. Categorías activas, inactivas o eliminadas lógicamente; una inactiva no admite nuevas asociaciones. No eliminar con productos o subcategorías vigentes ni eliminar productos en cascada. 05. La información publicada es independiente de la editable. Mostrar públicamente solo categorías asociadas a productos públicamente visibles; cambios de clasificación se reflejan mediante publicación o republicación autorizada.

## HU-008 — Productos simples, definiciones 06–10

06. Obligatorios: SKU, nombre comercial, categoría principal y unidad de medida base. Opcionales: categorías secundarias, descripción, marca, precio de compra, precio de lista, imágenes y atributos adicionales. 07. SKU alfanumérico con guiones opcionales, sin espacios ni caracteres especiales no autorizados, normalizado a mayúsculas, único por tenant y editable solo en DRAFT. Los guiones forman parte del identificador: CASCO001 y CASCO-001 son distintos; CASCO-001 y casco-001 equivalen. No reutilizar SKU archivados; se permiten nombres comerciales iguales. 08. Código de barras independiente del SKU, pendiente de otro incremento sin declararlo fuera del MVP. 09. Registro inicial DRAFT, sin publicación ni existencias; se admite no tener precio y el catálogo puede indicar «Consultar precio». 10. Edición general, precios de venta, costos, estados y publicación requieren permisos separados. Encargados de ventas consultan precios de venta sin acceso a costos o márgenes. Supervisor y Encargado de ventas pueden ser roles personalizados sin privilegios implícitos. Cambios que afectan información pública generan PENDIENTE_PUBLICACION; cambios exclusivamente internos como costos no la generan por sí mismos. Se conservan restricciones de unidad, inmutabilidad de archivados y control de tipos; conversión de tipos corresponde a EP-04.

**Aprobación de entrada de HU-008.** El Líder Técnico aprobó PROD-D01–D04.

- **PROD-D01** exige SKU ASCII de 1–80 caracteres, validado antes de normalizar con `Locale.ROOT`. El patrón normalizado es `[A-Z0-9]+(?:-[A-Z0-9]+)*`. Solo SIMPLE en DRAFT admite cambio con `PRODUCT_UPDATE`, versión y Audit. El SKU anterior se libera cuando deja de estar reservado y los SKU archivados se mantienen reservados. V8 conserva existencias compatibles, incluidas minúsculas, y diagnostica y rechaza incompatibles sin regularización automática.
- **PROD-D02** exige `baseUnit` explícita en toda alta SIMPLE, incluido el tipo implícito. El cliente envía `UNIT` cuando corresponda. Se preservan las unidades históricas, los contratos de otros tipos y las restricciones de cambio por historial comercial o fraccionamiento.
- **PROD-D03** incorpora `brand` temporal, texto nullable de hasta 160 caracteres en SIMPLE. Se recorta, preserva mayúsculas y tildes, rechaza vacío, admite repetición y permite limpiar con `null`. Se incluye en la API administrativa y Audit. La evolución independiente a BRAND se registra en [DIF-008](CommerceCore_Backlog_Decisiones_Diferidas.md#dif-008--administración-de-marcas).
- **PROD-D04** mantiene el alta DRAFT con precio y costo ausentes, diferenciados del cero configurado. Las escrituras posteriores usan los permisos monetarios independientes. Los importes quedan fuera del alta y PATCH generales y la activación no exige precio o costo por sí mismos. «Consultar precio» corresponde a G.

## HU-009 — Consulta, actualización y estados, bloque 11–20

El bloque 11–20 está aprobado funcionalmente. Se dispone del siguiente contenido confirmado, sin atribuir arbitrariamente cada regla a un numeral: `PRODUCT_READ` permite listar, buscar, filtrar y consultar detalle administrativo; las autorizaciones de edición general, precios, costos, estado y publicación son independientes; rige la matriz DF-030; ARCHIVED es terminal y constituye eliminación lógica; el PATCH ordinario no elude transiciones ni publicación; auditoría, aislamiento por empresa y atomicidad de lotes se conservan; el backend omite datos restringidos para usuarios no autorizados.

El backend devolverá indicadores independientes `salePrices`, `wholesalePrices`, `purchaseCosts`, `profitMargins` y `audit` para que Angular controle la visibilidad de secciones. No sustituyen la autorización ni permiten enviar información restringida. Los costos requieren permisos RBAC explícitos; pertenencia y TENANT_ADMIN no los conceden implícitamente.

Las definiciones individuales fueron recuperadas mediante CODEX-REF-EP03-002:

11. Búsqueda administrativa por SKU, nombre comercial, marca y descripción; código de barras en su incremento. 12. Filtros combinables por categoría/subcategoría, estado operativo, publicación, tipo, marca, rango de precio de venta y fechas de creación/modificación.

13. Listado con SKU, nombre, categoría principal, tipo, precio de lista, estados operativo y de publicación y última modificación bajo `PRODUCT_READ`. Costo requiere `PRODUCT_COST_READ`; margen requiere autorización de consulta de costos. Backend omite campos no autorizados y devuelve independientemente los cinco indicadores de sección enumerados arriba; Angular los usa para ocultar secciones, sin sustituir autorización.

14. Búsqueda, filtros, paginación y ordenamiento se ejecutan en backend. Tamaños aprobados: 20 por defecto, 50 y 100 máximo. Ordenar por SKU, nombre, categoría, precio de venta y fecha de modificación. 15. Detalle administrativo en secciones General, Características, Precios, Costos, Multimedia, Variantes o composición, Compatibilidad vehicular, Publicación y Auditoría, sujetas a permisos y visibilidad.

16. Estados funcionales de publicación, independientes del ciclo operativo: NO_PUBLICADO, PUBLICADO, PENDIENTE_PUBLICACION y DESPUBLICADO. La edición pública no reemplaza automáticamente la versión publicada. Contrastar su representación con flags e historial de F y OBS-003; no se crea enum ni migración. La representación simultánea de cambios pendientes y despublicación queda pendiente de diseño. 17. Usuario autorizado compara versión publicada y editable antes de republicar; si precio publicado es S/ 150 y editable S/ 180, el público conserva S/ 150 hasta republicación autorizada.

18. Operaciones masivas: activar, inactivar, archivar, pasar a pendiente de recepción, publicar, retirar y republicar, preservando atomicidad, permisos, límites, motivos y auditoría de E y F. 19. Archivados se omiten del listado operativo por defecto; consulta mediante filtro específico autorizado. No editar, reactivar ni publicar. 20. Control optimista rechaza versiones obsoletas; el usuario consulta la versión vigente antes de continuar.

## HU-010 — Atributos, definiciones 21–31

21. Cada empresa administra sus propios atributos. 22. Cada definición incluye código, nombre, tipo, visibilidad pública y disponibilidad como filtro. 23. Tipos: texto, entero, decimal, booleano, selección única, selección múltiple y fecha; backend valida valores según tipo. 24. Se asocian a categorías y se heredan desde categorías superiores. 25. Los obligatorios pueden faltar en borrador, pero deben validarse antes de activar. 26. Las selecciones usan opciones administradas previamente; asignar valores no autoriza crear opciones. 27. Pueden usarse para variantes; combinaciones y comportamiento completo corresponden al refinamiento de EP-04. 28. Se impiden cambios de tipo incompatibles con datos existentes; cuando corresponda, nuevo atributo y migración de valores controlada. 29. Inactivación y eliminación lógica conservan valores y referencias históricas; un atributo inactivo no admite nuevas asignaciones. 30. Visibilidad pública y uso como filtro se configuran independientemente; atributos internos no se exponen y cambios que afectan publicación esperan publicación autorizada. 31. `ATTRIBUTE_READ`, `ATTRIBUTE_CREATE`, `ATTRIBUTE_UPDATE`, `ATTRIBUTE_DELETE` son permisos separados. `PRODUCT_UPDATE` permite modificar valores autorizados en el producto, no administrar definiciones ni opciones.

Complemento EP03-002: 22. Código interno único por tenant, nombre, tipo, estado, indicador de publicación e indicador de filtro son obligatorios; descripción y orden son opcionales. 23. Los atributos numéricos pueden asociarse a unidades de medida. 24–25. Un atributo puede asociarse a varias categorías; la obligatoriedad se define por asociación atributo-categoría. Las categorías secundarias aportan atributos opcionales sin nuevas obligaciones automáticas. 28. Con valores existentes se permiten cambios de nombre, descripción y orden, no el cambio directo de tipo ni eliminar opciones utilizadas ni alterar automáticamente valores históricos; un cambio incompatible requiere nuevo atributo y reasignación controlada. 29. Activo, inactivo y eliminado lógicamente; no eliminar con asociaciones o valores vigentes. 30. Nuevos atributos internos por defecto; solo un atributo público puede ser filtro público. Los valores públicos pasan a tablas de publicación mediante operación autorizada; editarlos genera PENDIENTE_PUBLICACION.

La matriz de plantillas y permisos de categorías y atributos ya aprobada se conserva en el [acta EP02-002](CommerceCore_Acta_Refinamiento_EP02_002.md). Los nombres funcionales `CATEGORY_READ/CREATE/UPDATE/DELETE` y `ATTRIBUTE_READ/CREATE/UPDATE/DELETE` requieren contraste con la nomenclatura efectivamente implementada. Publicación conserva `PRODUCT_PUBLISH`, `PRODUCT_UNPUBLISH` y `PRODUCT_REPUBLISH` independientes.

### HU-010 — Decisiones aprobadas el 27/11/2026

El responsable de CommerceCore aprobó **ATTR-D01–ATTR-D08** el 27/11/2026. Estas precisiones prevalecen en HU-010. El tipo queda inmutable desde el alta, la obligatoriedad se valida en toda mutación que afecte a activos y la baja depende de la vigencia de las referencias. Las formulaciones anteriores quedan como antecedente. La autorización de este corte es documental. [DoR y gates](plan-ejecucion.md#codex-dor-ep03-003--dictamen-y-gates-de-hu-010).

#### ATTR-D01 — Persistencia y legado · 21–24, 26, 29

Valores tipados relacionales, con claves compuestas por tenant entre definiciones, opciones, asociaciones, categorías, productos y valores. Preservar UUID y referencias históricas. Opciones y selecciones múltiples tienen relaciones propias. Se permiten definiciones sin categorías, que quedan sin aplicabilidad automática. JSONB queda como legado, fuera del almacenamiento principal de nuevos valores.

| Legado V4 | Regla para la futura V9 |
|---|---|
| TEXT, BOOLEAN, DATE | Migrar únicamente valores compatibles. |
| NUMBER | Mapeo autorizado a INTEGER o DECIMAL, sin inferirlo de los valores. |
| OPTION | Mapeo autorizado a SINGLE_SELECT o MULTI_SELECT, con referencias verificables. |
| Definición sin categoría con valores u obligatoriedad | Exigir mapeo autorizado cuando el alcance sea ambiguo. |
| JSONB incompatible, código duplicado por tenant o ACTIVE incompatible | Abortar con diagnóstico identificable y revertir. |
| UUID, vínculos e historial | Preservar datos compatibles. Las migraciones previas se conservan. |

La transición verifica la invariante de ACTIVE y preserva el contrato VARIANT de ATTR-D08. Toda incompatibilidad exige revisión explícita, sin corrección, transformación o descarte silenciosos.

#### ATTR-D02 — Identidad y alta · 22, 28–30

UUID estable. Código obligatorio ASCII en minúsculas, máximo 80 caracteres, único por tenant, inmutable y reservado tras baja. Reusar el patrón vigente de variantes `[a-z][a-z0-9_-]{0,79}`. Nombre obligatorio, máximo 140 caracteres, editable y repetible. Descripción opcional y orden opcional entero no negativo. Alta ACTIVE, versión 0, visibilidad pública false y filtro false. Tipo inmutable desde el alta, incluso sin valores. La conversión de tipos queda fuera de HU-010. El filtro público requiere visibilidad pública y su aplicación corresponde a G.

#### ATTR-D03 — Tipos y precisión · 23

| Tipo | Java | PostgreSQL y contrato |
|---|---|---|
| TEXT | String | VARCHAR(2000), valor efectivo no vacío. |
| INTEGER | Long | BIGINT con signo. API como cadena numérica exacta. |
| DECIMAL | BigDecimal | NUMERIC(18,6), hasta 12 dígitos enteros y 6 decimales. API como cadena numérica exacta. |
| BOOLEAN | Boolean | BOOLEAN. |
| DATE | LocalDate | DATE, con rechazo de fechas inválidas. |
| SINGLE_SELECT | UUID | Referencia a opción mediante UUID. |
| MULTI_SELECT | Set de UUID | Relación independiente mediante UUID. |

Unidad opcional solo para INTEGER y DECIMAL, sin conversión automática. Validar rangos y escala antes del bind y rechazar NaN, infinitos, redondeos y pérdida silenciosa de precisión. Las cadenas numéricas preservan exactitud en JavaScript/Angular. El mapa textual de combinaciones VARIANT conserva su contrato.

#### ATTR-D04 — Opciones · 26, 28–29

UUID estable e inmutable. Etiqueta obligatoria y editable, recortada y de hasta 140 caracteres, única por atributo sin distinguir mayúsculas y con distinción de tildes. Orden opcional y alta ACTIVE. Se permite editar etiqueta y orden, inactivar y reactivar con o sin usos previos. La baja lógica exige que la opción nunca se haya utilizado. Conservar la evidencia de uso tras retirar una selección. Una opción inactiva se conserva en asignaciones existentes y queda vedada para nuevas asignaciones y para reselecciones después de retirarla. La selección múltiple es un conjunto sin duplicados ni orden funcional. Un conjunto vacío retira el valor.

#### ATTR-D05 — Herencia · 24–25

Combinar categoría principal, secundarias y sus respectivos ascendientes por `attribute_id`, con una sola entrada efectiva. La obligatoriedad se acumula por la línea principal y una hija no puede reducirla. Las secundarias y sus ascendientes aportan solo opcionales. Para clasificaciones existentes, las categorías inactivas conservan reglas y las eliminadas conservan referencias y quedan fuera del cálculo.

| Línea principal efectiva | Línea secundaria | Resultado |
|---|---|---|
| Obligatoria | Opcional | Obligatoria |
| Opcional | Obligatoria en su asociación | Opcional |
| Sin asociación | Obligatoria en su asociación | Opcional |
| Obligatoria | Sin asociación | Obligatoria |

Si el nivel 1 exige material, el nivel 2 lo deja opcional y el producto se clasifica en el nivel 3, material sigue obligatorio. Si dos secundarias también lo aportan, aparece una sola vez. Si solo lo aporta un ascendiente de secundaria, queda opcional.

#### ATTR-D06 — Integridad de activos · 25

Todo ACTIVE satisface los obligatorios efectivos. DRAFT e INACTIVE pueden guardarse incompletos. Rechazar activaciones y reactivaciones incompletas, retirada de un valor obligatorio de un activo y cualquier cambio que deje un activo incompleto. Reclasificar y completar juntos está permitido. Evaluar el resultado de activación individual y masiva, cambios y retiradas de asociaciones, cambios de obligatoriedad, reclasificación principal y secundaria, traslados de categorías, reactivación de definiciones y actualización o retirada de valores. Tras el advisory lock de Catalog, validar todos los afectados en la misma transacción y revertir integralmente ante error. Para incorporar un obligatorio, crear la definición, asociarla como opcional, completar valores, marcarla obligatoria y validar los activos afectados. La regularización masiva y la desactivación automática quedan fuera del alcance.

#### ATTR-D07 — Ciclo de vida e historia · 28–30

Distinguir estado, aplicabilidad, vigencia e historia. Estados ACTIVE, INACTIVE y DELETED, con DELETED terminal. Inactivar impide nuevas asignaciones y obligaciones, conserva los valores y mantiene vigentes las referencias para controlar la baja. Reactivar exige validar los activos. Un valor que pierde aplicabilidad permanece en el historial, sale de las características vigentes y deja de satisfacer obligatorios. Si vuelve a ser aplicable, se reasigna explícitamente con la definición y opciones vigentes.

| Dependencia | Permite baja lógica |
|---|---|
| Asociación a categoría no eliminada | No |
| Valor vigente de producto no archivado | No |
| Valor exclusivamente histórico | Sí |
| Referencia exclusiva de producto archivado | Sí |
| Asociación histórica a categoría eliminada | Sí |
| Sin referencias | Sí |

Preservar vínculos e historia sin cascadas destructivas. La baja de una categoría conforme a CAT-D04 puede dejar referencias históricas de atributos.

#### ATTR-D08 — API, RBAC, versiones y Audit · 21, 26–27, 31

| Operaciones | Permiso |
|---|---|
| Consultar definiciones y opciones | ATTRIBUTE_READ |
| Crear definición | ATTRIBUTE_CREATE |
| Editar, inactivar o reactivar definición u opción; crear opción; asociar o retirar categoría | ATTRIBUTE_UPDATE |
| Baja lógica de definición u opción nunca utilizada | ATTRIBUTE_DELETE |
| Consultar características del producto | PRODUCT_READ |
| Modificar valores y seleccionar opciones configuradas | PRODUCT_UPDATE |
| Modificar estado de producto | PRODUCT_STATUS_UPDATE |

AttributeDefinition controla una versión para metadatos, estado, opciones y asociaciones. El producto mantiene la suya para datos comerciales, clasificación, valores y estado. Las modificaciones de definición no incrementan versiones de productos masivamente. Revalidar reglas efectivas bajo el lock de Catalog. Configurar valores después del alta ordinaria. La omisión conserva valores y la retirada explícita queda sujeta a invariantes. Mantener convenciones REST, errores, paginación y autorización.

Audit centralizado registra definiciones, opciones, asociaciones, valores y cambios de estado con actor, tenant, autoridad, acción, referencia, instante, correlación y snapshots pertinentes en la misma transacción. Mantener los cuatro permisos y sus plantillas funcionales sin concesiones automáticas. Conservar el mapa, la unicidad y las reglas actuales de activación de VARIANT. HU-021 conserva generación de combinaciones, valores específicos y nuevas reglas de activación. [Criterios verificables](../security/trazabilidad-refinamiento.md#criterios-hu-010).

## Criterios de aceptación para pruebas futuras

Estos escenarios son especificaciones, no ejecuciones ni resultados técnicos.

| Historia | Condición y resultado esperado |
|---|---|
| HU-007 | Dada una jerarquía de tres niveles, al solicitar un cuarto se rechaza sin escritura ni auditoría exitosa; hasta tres niveles válidos se admiten. |
| HU-007 | Un código repetido en el tenant o nombre repetido bajo el mismo padre/nivel se rechaza; valores equivalentes en otra empresa no interfieren. Las reglas de raíz se aplican con la misma unicidad por nivel y padre. |
| HU-007 | Una categoría con productos o subcategorías dependientes no se elimina lógicamente; sin dependencias se aplica la operación autorizada y se preserva historial. |
| HU-007 | Al editar una categoría publicada, su representación pública permanece igual hasta publicación autorizada; una asociación ajena se rechaza. |
| HU-008 | Un SKU válido se normaliza a mayúsculas; un duplicado del mismo tenant se rechaza y el mismo SKU en otro tenant no interfiere. Se rechazan caracteres fuera del patrón aprobado. |
| HU-008 | Un producto nuevo con campos obligatorios y sin precio se registra en DRAFT; la ausencia de cualquiera de esos campos se rechaza. El catálogo puede mostrar «Consultar precio». |
| HU-008 | Cambiar SKU en DRAFT se permite con autorización y unicidad; fuera de DRAFT se rechaza sin cambios. Editar no altera automáticamente la versión pública. |
| HU-009 | `PRODUCT_READ` permite listado, búsqueda, filtros y detalle; un usuario sin autorización o de otro tenant no recibe datos del recurso. |
| HU-009 | Transiciones permitidas y prohibidas siguen DF-030, ARCHIVED es terminal y PATCH ordinario no elude estado/publicación; un lote con conflicto no deja escrituras ni auditorías exitosas parciales. |
| HU-009 | Sin permiso de costo, respuesta y secciones omiten costos y márgenes restringidos; los cinco indicadores se calculan independientemente y no sustituyen controles de backend. |
| HU-010 | Atributos del padre se heredan en la hija dentro del mismo tenant; referencias de otra empresa se rechazan. |
| HU-010 | Un valor incompatible con su tipo u opción no administrada se rechaza. Un obligatorio incompleto puede guardarse en DRAFT, pero impide activar; completarlo permite validar activación. |
| HU-010 | Un atributo inactivo no admite nuevas asignaciones; una eliminación lógica autorizada conserva valores e historial. Un cambio incompatible de tipo se rechaza. |
| HU-010 | `PRODUCT_UPDATE` permite editar valores autorizados pero no definiciones u opciones sin permiso; atributos internos no aparecen públicamente y los cambios públicos esperan publicación. |
| HU-007 | Se rechaza cualquier ciclo o cuarto nivel, una nueva asociación a categoría inactiva y la eliminación con dependencias vigentes; no hay borrado en cascada. Solo categorías de productos públicamente visibles se muestran. |
| HU-008 | `CASCO-001` y `casco-001` colisionan en el mismo tenant; `CASCO001` es distinto. SKU archivado no se reutiliza. Se rechazan espacios y cambios fuera de DRAFT; nombres iguales son admisibles. |
| HU-008/009 | Cambio de costo exclusivamente interno no genera por sí solo publicación pendiente. Un cambio público no altera la versión publicada hasta operación autorizada. Roles de ventas no reciben costos ni márgenes implícitamente. |
| HU-009 | Búsqueda, filtros combinados, páginas de 20/50/100 y ordenamientos aprobados se aplican en backend. Archivados se ocultan por defecto y solo aparecen con filtro autorizado. |
| HU-009 | Comparación autorizada muestra diferencias publicada/editable sin modificar la pública. Un intento sin permiso no revela información restringida. |
| HU-009 | Dos escrituras con la misma versión: la confirmada incrementa versión y la obsoleta se rechaza sin escritura ni auditoría exitosa; el usuario consulta la versión vigente. |
| HU-010 | Una categoría principal hereda obligatoriedad por asociación; atributos de categorías secundarias son opcionales. Otro tenant no puede asociar ni consultar definiciones ajenas. |
| HU-010 | Atributo nuevo es interno; filtro público requiere visibilidad pública. Valores públicos editados quedan pendientes hasta publicación autorizada. |
| HU-010 | Con valores existentes se permiten nombre, descripción y orden; tipo directo y eliminación de opción usada se rechazan. No se elimina un atributo con asociaciones o valores vigentes. |

Las acciones autorizadas relevantes deben conservar actor, tenant, cambios e historial de auditoría conforme a las reglas existentes; rechazos no generan auditoría exitosa de modificación.

## Brechas y dependencias para diseño posterior

- Al refinar EP-03, `CreateCategoryRequest` exigía código y nombre. Profundidad, unicidad por padre, dependencias y categorías secundarias quedaron como brechas administrativas de HU-007. CAT-D01–D06 fijan el alcance de su adecuación. [Implementación y estado de verificación](plan-ejecucion.md#codex-impl-ep03-001--entrega-administrativa-hu-007).
- El plan D registra atributos de variantes como códigos y valores textuales libres, por lo que tipos, herencia y validaciones aprobadas requieren análisis de compatibilidad. El plan F acredita indicadores de publicación y operaciones administrativas, no tablas publicadas independientes ni condición PENDIENTE_PUBLICACION. G debe diseñar OBS-003; no se reabre F automáticamente.
- La mutabilidad del SKU solo en DRAFT, campos obligatorios, indicadores de secciones y autorización de cada sección requieren contraste con código, contratos y pruebas actuales. El código de barras queda para otro incremento.
- El cierre técnico histórico de D/E/F conserva el alcance de sus evidencias y sigue sujeto a aceptación independiente y regresión integral. No se declara implementada una regla nueva por la existencia de esos cierres.
- EP-04 es la siguiente épica para refinamiento: HU-011 productos compuestos, HU-012 composiciones y versiones BOM, HU-013 modalidades de preparación y HU-021 variantes. No se inicia su implementación ni se anticipan decisiones.
