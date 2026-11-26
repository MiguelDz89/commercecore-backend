# Acta CODEX-REF-EP04-001 — Refinamiento funcional de EP-04

Fecha del refinamiento: 21/11/2026. Aprobación funcional: Product Owner y Líder Técnico. HU-011, HU-012, HU-013 y HU-021: REFINAMIENTO FUNCIONAL APROBADO; EP-04: 43/43 definiciones aprobadas funcionalmente. El cierre técnico y la aceptación independiente están pendientes. Este documento no autoriza implementación.

## 4. HU-011 — Productos compuestos

### EP04-01. Identidad independiente

COMPOSITE es un producto comercial independiente con:

- Identificador propio.
- SKU propio.
- Nombre y descripción.
- Categorías.
- Unidad de medida.
- Atributos.
- Imágenes.
- Precios y costos propios.
- Estado operativo.
- Estado de publicación.

Aplicar las reglas generales aprobadas en EP-03.

### EP04-02. Componentes registrados

Todos los componentes deben existir previamente en el catálogo
administrativo de la misma empresa.

No permitir componentes mediante texto libre ni referencias
a productos pertenecientes a otro tenant.

### EP04-03. Tipos de componentes

Tipos permitidos:

- SIMPLE.
- VARIANT.

Tipos no permitidos:

- VARIABLE.
- COMPOSITE.

La composición recursiva de productos compuestos queda
diferida para un incremento futuro.

### EP04-04. Composición obligatoria

Un producto compuesto puede crearse en DRAFT sin componentes.

Para activarlo necesita una BOM activa y válida con al menos
un componente y cantidades mayores a cero.

### EP04-05. Independencia comercial

El precio comercial del compuesto es independiente de los
precios de sus componentes.

Los cambios de precios individuales no recalculan
automáticamente el precio del compuesto.

Mantener permisos independientes para precios y costos.

No implementar cálculos automáticos de costos derivados
de materiales sin refinamiento adicional.

### EP04-06. Estado de componentes

Los componentes pueden estar activos sin estar publicados.

Se requiere que los componentes estén activos para activar
o publicar una nueva versión del compuesto.

Si un componente se inactiva posteriormente:

- Generar una advertencia administrativa.
- Bloquear nuevas publicaciones que incluyan ese componente.
- No modificar automáticamente la publicación existente.

No interpretar el estado operativo como disponibilidad física.

### EP04-07. Visibilidad de la composición

La empresa decide si muestra la composición al público.

Debe existir un control general de visibilidad y un control
individual por cada línea de composición, conforme a la
precisión aprobada en HU-012.

Los costos e información interna no se exponen públicamente.

### EP04-08. Inmutabilidad del tipo

El tipo de producto es inmutable después de su creación
en el MVP.

No permitir conversiones directas entre SIMPLE, VARIABLE,
VARIANT y COMPOSITE.

Registrar las conversiones controladas como mejora futura.

### EP04-09. Inventario y aprovisionamiento

Registrar, activar o publicar un producto compuesto no
requiere existencias físicas.

En el MVP no generar:

- Movimientos de inventario.
- Reservas de componentes.
- Órdenes de producción.
- Solicitudes de compra automáticas.
- Consumo de materiales.

Es obligatorio registrar detalladamente en el backlog futuro
los requisitos de disponibilidad, aprovisionamiento,
reservas y producción descritos en la sección 8.

### EP04-10. Seguridad y auditoría

Aplicar:

- Aislamiento multiempresa.
- RBAC validado en backend.
- Borrado lógico.
- Auditoría.
- Control de concurrencia.
- Separación de información administrativa y publicada.

Los cambios que afecten la composición publicada requieren
republicación autorizada.

## 5. HU-012 — Composiciones y versiones BOM

BOM significa Bill of Materials: lista de materiales de un
producto compuesto.

### EP04-11. Campos de composición

Cabecera:

- Producto compuesto.
- Número de versión generado automáticamente.
- Estado de versión.
- Descripción o motivo del cambio al crear una nueva versión.
- Fecha y usuario creador.
- Fecha y usuario de activación, cuando corresponda.

Detalle:

- Producto componente.
- Cantidad requerida.
- Unidad de medida.
- Orden de presentación opcional.
- Observaciones opcionales.
- Indicador individual de visibilidad pública.

Los nombres físicos de entidades y columnas quedan sujetos
a diseño técnico.

### EP04-12. Cantidades, unidades y visibilidad individual

- Cantidades estrictamente mayores a cero.
- Hasta tres decimales.
- Cantidades enteras para unidades no divisibles.
- Utilizar la unidad de medida base del componente.
- Diferir las conversiones automáticas entre unidades.

PRECISIÓN APROBADA POR EL LÍDER TÉCNICO:

El usuario autorizado debe poder marcar individualmente
qué componentes se ocultan del detalle público.

Ejemplo:

Ramo de rosas con chocolate:

- 12 rosas: visible.
- 1 chocolate bitter: visible.
- 1 chocolate blanco: visible.
- 1 chocolate frutado: visible.
- 1 botella de pisco: visible.
- 0.5 metros de cinta decorativa: oculto.
- 0.25 kg de material de relleno: oculto.

Todos los componentes forman parte de la BOM interna.

Ocultar un componente no elimina su relación ni su cantidad.

En los futuros módulos de compras, costos, producción,
aprovisionamiento e inventario se considerarán todos los
componentes, incluidos los ocultos.

El backend público debe excluir los componentes ocultos.
No confiar exclusivamente en ocultamiento visual del frontend.

El desglose en facturas y guías de remisión será objeto de
refinamiento independiente en los módulos futuros de
facturación y despacho.

### EP04-13. Componentes duplicados

No permitir el mismo componente más de una vez dentro
de una versión BOM.

Ejemplo: registrar una línea de 12 rosas en lugar de dos
líneas de 6 rosas.

### EP04-14. Versionado

Modificar una composición previamente activada requiere
crear una nueva versión.

Conservar íntegramente las composiciones históricas.

### EP04-15. Estados BOM

Estados funcionales:

- DRAFT: editable.
- ACTIVE: vigente administrativamente.
- SUPERSEDED: sustituida.
- CANCELLED: borrador descartado.

Máximo una versión activa y una versión en borrador
por producto compuesto.

La activación de una nueva versión sustituye la anterior
mediante una operación atómica.

### EP04-16. Independencia BOM activa y publicada

La activación administrativa de una versión BOM no modifica
automáticamente el catálogo público.

Ejemplo:

- V1 activa y publicada.
- V2 creada como borrador.
- V2 activada administrativamente.
- V1 continúa publicada.
- Republicación autorizada sustituye V1 por V2 públicamente.

Modificar componentes o cantidades de una composición
publicada requiere revisión y republicación autorizada,
incluso si los componentes afectados están ocultos.

Conservar la referencia entre la versión comercial publicada
y su BOM correspondiente.

Los futuros pedidos deberán conservar dicha referencia histórica.

Respetar OBS-003: información pública en tablas independientes.

### EP04-17. Sustitución de componentes

En el MVP todos los componentes son obligatorios.

La sustitución de un componente requiere una nueva versión.

Diferir:

- Componentes opcionales.
- Grupos de componentes alternativos.
- Sustituciones automáticas.
- Personalización de composiciones durante pedidos.

### EP04-18. Recuperación histórica

Recuperar una composición histórica creando una nueva
versión basada en ella.

Ejemplo: recuperar V1 cuando está activa V3 genera V4.

No modificar ni reactivar directamente registros históricos.

### EP04-19. Eliminación y dependencias

- No eliminar versiones históricas.
- Descartar borradores conservando auditoría.
- Impedir eliminación lógica de componentes referenciados
  por composiciones activas o en borrador.
- Conservar referencias exclusivamente históricas.

La protección de componentes referenciados por una BOM sustituida que todavía corresponde a una publicación vigente se resuelve en OBS-009. Su consistencia transaccional queda pendiente de diseño técnico.

### EP04-20. Permisos BOM

Permisos funcionales aprobados:

- BOM_READ.
- BOM_CREATE.
- BOM_UPDATE.
- BOM_ACTIVATE.
- BOM_CANCEL.

Estos permisos son independientes de la publicación
comercial y del acceso a costos.

Contrastar con la nomenclatura de permisos existente.

No otorgar permisos implícitos por ser TENANT_ADMIN.
Actualizar la trazabilidad de RBAC sin implementar grants.

### EP04-21. Auditoría y concurrencia

Registrar:

- Actor.
- Fecha.
- Operación.
- Motivo.
- Versión anterior y nueva.
- Componentes agregados y retirados.
- Cantidades anteriores y nuevas.

Impedir activaciones simultáneas que produzcan más de una
versión activa.

Aplicar control de concurrencia optimista y atomicidad.

## 6. HU-013 — Modalidades de preparación

### EP04-22. Modalidades

- COMPONENT_PICK: agrupación de productos individuales.
- PREASSEMBLED: producto previamente ensamblado.
- MAKE_TO_ORDER: producto preparado bajo pedido.

Ejemplos:

- Kit de transmisión: COMPONENT_PICK.
- Caja de regalo preparada: PREASSEMBLED.
- Ramo floral bajo pedido: MAKE_TO_ORDER.

### EP04-23. Asignación

Cada COMPOSITE tiene una única modalidad vigente.

- Opcional en DRAFT.
- Obligatoria antes de activar.
- Sin valor predeterminado automático.

### EP04-24. Tiempo estimado

Permitir registrar opcionalmente el tiempo estimado de
preparación en minutos.

Ejemplos:

- COMPONENT_PICK: 10 minutos.
- PREASSEMBLED: 0 minutos.
- MAKE_TO_ORDER: 60 minutos.

Diferenciar tiempo de preparación del tiempo de despacho
o entrega.

### EP04-25. Visibilidad comercial

La empresa decide si muestra la modalidad y el tiempo
estimado al público.

Utilizar exclusivamente información comercial publicada.

### EP04-26. Cambio de modalidad

Permitir cambiar la modalidad mediante autorización
y auditoría.

Los cambios que afecten la información comercial requieren
republicación autorizada.

### EP04-27. Integración futura con inventario

COMPONENT_PICK:

- Consultar disponibilidad de componentes.
- Reservarlos para atender pedidos.
- Gestionar aprovisionamiento por faltantes.
- No necesita orden de producción.

PREASSEMBLED:

- Consultar inventario del producto terminado.
- Controlar componentes durante el ensamblaje.
- Registrar órdenes de producción y consumo.
- Gestionar aprovisionamiento de componentes.

MAKE_TO_ORDER:

- Consultar disponibilidad de componentes.
- Gestionar faltantes y aprovisionamiento.
- Reservar componentes.
- Generar órdenes de producción bajo pedido.

En el MVP administrar únicamente las configuraciones.

No implementar operaciones transaccionales de inventario,
compras ni producción.

### EP04-28. Seguridad y auditoría

La modificación de modalidad requiere PRODUCT_UPDATE.

Las operaciones de publicación requieren sus permisos
independientes.

Auditar valores anteriores y nuevos, actor y fecha.

Los futuros pedidos deben conservar la modalidad vigente
correspondiente a la operación comercial.

## 7. HU-021 — Variantes

### EP04-29. Modelo padre y variantes

Tipos:

VARIABLE:
- Producto agrupador.
- Sin SKU.
- Sin precio ni costo propio.
- No vendible directamente.

VARIANT:
- Producto vendible.
- SKU propio.
- Pertenece a un único VARIABLE.

Ejemplo:

Casco deportivo (VARIABLE).

- CAS-NEG-M: casco negro talla M.
- CAS-NEG-L: casco negro talla L.
- CAS-ROJ-M: casco rojo talla M.

### EP04-30. Atributos generadores

Los atributos generadores serán seleccionados por el usuario.

En el MVP utilizar atributos de selección única.

Ejemplos:

- Color.
- Talla.

Diferenciar atributos identificadores de atributos comunes
como marca, material o fabricante.

### EP04-31. Creación de combinaciones

Crear únicamente las combinaciones comercializadas
por la empresa.

No exigir generar el producto cartesiano completo de
las opciones disponibles.

### EP04-32. Unicidad

Impedir combinaciones duplicadas entre variantes no
archivadas del mismo producto padre.

Mantener SKU único por tenant, incluyendo SKU archivados.

### EP04-33. Independencia de información

VARIABLE:

- Nombre.
- Descripción.
- Categoría.
- Atributos comunes.
- Imágenes.
- Estado independiente.
- Publicación independiente.
- Unidad de medida no requerida.

VARIANT:

- Nombre.
- Descripción.
- Categoría heredada del padre.
- SKU propio.
- Precio de venta propio.
- Escalones mayoristas propios.
- Costo propio.
- Atributos específicos.
- Imágenes propias.
- Unidad de medida obligatoria.
- Estado independiente.
- Publicación independiente.

No heredar precios ni costos automáticamente.

### EP04-34. Imágenes

Cada variante puede tener imágenes propias.

Si no tiene imágenes propias publicadas, puede utilizar
las imágenes publicadas del padre.

No mostrar imágenes administrativas sin publicar.

### EP04-35. Registro y activación

Registrar inicialmente la variante en DRAFT.

Para activar:

- SKU válido.
- Atributos obligatorios completos.
- Combinación válida y única.
- Padre no archivado.
- Padre perteneciente al mismo tenant.

### EP04-36. Publicación independiente

Una variante será visible únicamente cuando:

- Empresa activa.
- Padre activo.
- Padre publicado.
- Variante activa.
- Variante publicada.

Mantener separados los estados operativos y los indicadores
de publicación.

### EP04-37. Padre sin variantes visibles

Si ninguna variante es elegible, ocultar al padre del
catálogo público.

El padre podrá volver a mostrarse cuando exista nuevamente
una variante elegible, siempre que conserve su publicación
habilitada y cumpla las demás condiciones.

No alterar automáticamente el indicador del padre por la
ausencia temporal de variantes elegibles.

### EP04-38. Inactivación del padre

Inactivar el padre oculta todas sus variantes.

No modificar automáticamente los estados ni indicadores
individuales de las variantes.

Para volver a mostrar el conjunto, el padre debe reactivarse
y publicarse mediante una operación autorizada.

### EP04-39. Atributos identificadores

Los atributos que identifican una variante son editables
únicamente en DRAFT.

Una vez que la variante sale de DRAFT, no modificar
directamente su combinación identificadora.

Registrar una nueva variante cuando cambie su identidad.

### EP04-40. Eliminación lógica

- Permitir archivar variantes individualmente.
- Impedir archivar el padre con variantes no archivadas.
- Admitir una operación conjunta autorizada y atómica que
  archive al padre y todas las variantes restantes.
- No eliminar físicamente.
- No realizar eliminación automática en cascada.

### EP04-41. Restricciones estructurales

- Una variante pertenece a un único padre.
- No permitir variantes de variantes.
- No permitir trasladar variantes existentes entre padres.
- No permitir asociaciones entre tenants diferentes.
- Mantener inmutabilidad del tipo de producto.

### EP04-42. Variantes de compuestos

En el MVP mantener los modelos VARIABLE/VARIANT y
COMPOSITE separados.

Ejemplo:

- Ramo de 12 rosas: COMPOSITE independiente.
- Ramo de 24 rosas: COMPOSITE independiente.

Cada compuesto tiene su propia BOM.

Diferir variantes que posean BOM independientes dentro
de un producto agrupador.

### EP04-43. Seguridad y auditoría

Reutilizar los permisos aprobados de:

- Productos.
- Atributos.
- Precios.
- Costos.
- Estados.
- Publicación.

Validar cada operación en backend.

Mantener auditoría y control de concurrencia optimista.

## 8. Backlog de decisiones diferidas

Registrar o ampliar los requisitos futuros sin colisionar
con identificadores existentes.

Utilizar la convención DIF vigente.

### 8.1 Disponibilidad y aprovisionamiento de compuestos

El futuro módulo deberá permitir:

1. Calcular la cantidad de productos compuestos que
   pueden prepararse según los componentes requeridos
   y sus existencias disponibles.

2. Identificar componentes faltantes, incluso si están
   ocultos de la descripción comercial.

3. Calcular necesidades de aprovisionamiento.

4. Gestionar solicitudes de compra.

5. Reservar componentes para pedidos.

6. Gestionar producción y ensamblaje.

7. Registrar consumo de componentes.

8. Controlar existencias de productos terminados.

9. Conservar la versión BOM utilizada en cada operación.

10. Diferenciar necesidades de aprovisionamiento por
    modalidad de preparación.

11. Evitar generar compras automáticamente por la mera
    creación administrativa de un compuesto.

12. Refinar la coordinación entre compras, inventario,
    producción y pedidos antes de implementar.

Ejemplo funcional obligatorio:

Ramo de rosas con chocolate:

- Rosas: requiere 12, existen 120.
- Chocolate bitter: requiere 1, existen 15.
- Chocolate blanco: requiere 1, existen 10.
- Chocolate frutado: requiere 1, existen 0.
- Pisco: requiere 1, existen 8.

El registro del producto es válido.

Para preparar nuevas unidades sería necesario
aprovisionar el chocolate frutado.

Si la modalidad es PREASSEMBLED y existen productos
terminados, estos pueden estar disponibles aunque
actualmente falte un componente.

La ausencia de existencias no bloquea el registro,
activación ni publicación durante el MVP.

No presentar estos requisitos como implementados.

### 8.2 Otras funcionalidades futuras

- Productos compuestos como componentes de otros compuestos.
- Composiciones recursivas.
- Conversiones controladas de tipos de producto.
- Conversiones de unidades de medida.
- Componentes opcionales y alternativos.
- Sustituciones automáticas.
- Variantes con BOM independientes.
- Personalización de composiciones durante pedidos.
- Cálculo automático de costos derivados de materiales,
  sujeto a refinamiento adicional.
- Desglose configurable en facturas y guías de remisión,
  sujeto a requisitos funcionales y normativos aplicables.

No crear nuevas épicas ni historias sin autorización.


## Contraste técnico inicial, de solo lectura

Clasificación frente a los requisitos nuevos; la evidencia histórica conserva únicamente el alcance que ejecutó. No se ejecutaron pruebas para esta acta.

| Definiciones | Estado y evidencia concreta |
|---|---|
| EP04-01–03 | Parcial: `Product.Type` y V8 declaran SIMPLE, VARIABLE, VARIANT y COMPOSITE. V8 vincula variantes a padre del mismo tenant. El tipo COMPOSITE no acredita identidad comercial completa ni validación de componentes BOM. |
| EP04-04–10 | Requiere diseño/contraste: V1 tiene tablas BOM y campos comerciales, F tiene flags y autorización de publicación, pero falta acreditar validaciones BOM, advertencias, proyección pública y flujo completo de compuesto. Sin reservas/producción en el alcance acreditado. |
| EP04-11–13 | Parcial: V1 crea `product_bom`/`product_bom_item`, cantidad `NUMERIC(18,3)` positiva, FK por tenant y unicidad de componente por BOM. No acredita unidad base, divisibilidad, ni visibilidad individual pública. |
| EP04-14–19 | Requiere diseño: V1 tiene versión, unicidad y una ACTIVE, pero sus estados son DRAFT/ACTIVE/RETIRED y el borrado de cabecera propaga a líneas; no acredita SUPERSEDED/CANCELLED, unicidad de borrador ni protección de publicación vigente. OBS-007 y OBS-009 resuelven las reglas; adecuación técnica pendiente. |
| EP04-20–21 | Parcial: V2 registra `PRODUCT_BOM_MANAGE`, no la matriz BOM_* aprobada; V1 impide dos activas con índice único. No se identificaron servicios BOM en la búsqueda acotada; auditoría/concurrencia de estos flujos requieren diseño y prueba. |
| EP04-22–28 | Parcial: V1 contiene `fulfillment_mode` con STANDARD y las tres modalidades. No acredita asignación obligatoria sin default, tiempos, publicación ni auditoría propias; integración con inventario es diferida. |
| EP04-29–32 | Parcial: V8 impone padre VARIABLE tenant-scoped, agrupador sin SKU/precio y unicidad de JSONB por padre. La regla EP04-32 limita duplicados a variantes no archivadas, pero el índice V8 carece de filtro por estado; diferencia a resolver. V1 registra SKU normalizado único por tenant. Selección única no acreditada por JSONB textual libre. |
| EP04-33–35 | Parcial: V8 y el dominio permiten atributos textuales y precios independientes. Unidad no requerida para padre, herencia de categoría, imágenes publicadas, requisitos de activación y atributos obligatorios necesitan contraste y diseño. |
| EP04-36–38 | Parcial: F acredita independencia administrativa de indicadores; visibilidad pública derivada y snapshots corresponden a G/OBS-003 y no están acreditados por F. |
| EP04-39 | Brecha: `ProductPatchRequest` admite `attributes` y `ProductAdministrationService`/`JdbcProductStore` manejan actualización de atributos; debe contrastarse la restricción después de DRAFT con el flujo completo. No se declara cumplida por pruebas anteriores. |
| EP04-40–41 | Parcial: E.4.2 acredita control de archivo de agrupadores/variantes, y V8 FK al padre del mismo tenant. Archivo conjunto, ausencia de traslado y concurrencia deben contrastarse específicamente con criterios aprobados. |
| EP04-42–43 | Parcial/diferido: tipos separados en V8 y permisos de producto, estado/publicación en F; variante con BOM propia se difiere. Falta contraste completo de RBAC, auditoría y concurrencia de nuevas reglas. |

**Resoluciones OBS-006–010:** las diferencias de V8, estados y cascada de V1, STANDARD, referencias de BOM publicada y permisos BOM tienen decisión aprobada en el registro siguiente. Permanecen pendientes su diseño detallado, contraste de datos e implementación; no se modificó ningún esquema.

## Registro de observaciones OBS-006–OBS-010 — EP04-002

Las cinco observaciones están resueltas documentalmente por el Líder Técnico y el Product Owner el 22/11/2026. Las deficiencias técnicas no se consideran corregidas. Las 43 definiciones aprobadas de EP-04 se conservan.

| ID y trazabilidad | Resolución aprobada | Pendiente técnico |
|---|---|---|
| OBS-006 · HU-021 / EP04-32 | La combinación es única entre variantes no archivadas del mismo tenant y padre. Puede reutilizarse una combinación archivada con SKU diferente; el SKU archivado nunca se reutiliza. | Se recomienda índice único parcial que excluya archivadas, aislado por tenant/padre, mediante nueva migración Flyway; no modificar V8. Validar integridad y concurrencia. |
| OBS-007 · HU-012 / EP04-14/15/19 | Estados DRAFT, ACTIVE, SUPERSEDED y CANCELLED; una activa y máximo un borrador por producto, activación atómica y conservación de versiones y auditoría. El futuro diseño no admite borrado físico o cascada que destruya historial. | Evaluar equivalencia histórica antes de migrar RETIRED a SUPERSEDED. Diseñar migración conservadora sin modificar V1. |
| OBS-008 · HU-013 / EP04-22/23 | STANDARD no es modalidad de COMPOSITE. En DRAFT puede omitirse; antes de activar se exige COMPONENT_PICK, PREASSEMBLED o MAKE_TO_ORDER. No seleccionar automáticamente. | Identificar COMPOSITE históricos con STANDARD y acordar su regularización. Preservar comportamiento de SIMPLE y VARIANT cuando corresponda. |
| OBS-009 · HU-012 / EP04-16/19 y OBS-003 | Impedir archivo lógico del componente referenciado por BOM activa, borrador o asociada a publicación comercial vigente, aun si esta BOM es SUPERSEDED. Tras republicar otra BOM o retirar esa publicación, solo se permite archivar si no quedan referencias protegidas. Conservar referencias históricas. | Diseñar consistencia transaccional entre BOM, archivo y publicación independiente. Inactivación operativa sigue reglas EP04-06: advertir y bloquear nuevas publicaciones sin modificar la existente. |
| OBS-010 · HU-012 / EP04-20 | Permisos separados `BOM_READ`, `BOM_CREATE`, `BOM_UPDATE`, `BOM_ACTIVATE`, `BOM_CANCEL`, con mínimo privilegio, asignación explícita, aislamiento tenant, auditoría de grants/revocaciones y autorización backend independiente de costos/publicación. | Diseñar sustitución controlada de `PRODUCT_BOM_MANAGE`; no conceder automáticamente los cinco permisos a sus titulares. |

**Ejemplo OBS-009:** V1 sigue publicada y contiene chocolate frutado; V2 está activa administrativamente sin ese componente. No puede archivarse el chocolate mientras V1 siga publicada. Tras publicar V2 o retirar V1, se permite solo si no existen otras referencias protegidas. Las referencias históricas se conservan.

### Criterios adicionales para pruebas futuras

- Dos variantes no archivadas con la misma combinación en un padre/tenant se rechazan, también bajo concurrencia. Una nueva variante puede reutilizar la combinación de una archivada con SKU distinto; reutilizar el SKU archivado se rechaza. Otro tenant o padre se aísla.
- Una migración de estados verifica previamente la equivalencia de RETIRED, preserva datos, referencias y auditoría y mantiene una ACTIVE y como máximo una DRAFT. Cancelar un borrador conserva auditoría; ninguna operación destruye composiciones históricas.
- STANDARD se rechaza para COMPOSITE y la activación sin modalidad válida se rechaza. DRAFT puede omitirla. Registros históricos se regularizan solo mediante procedimiento autorizado, sin asignación automática.
- Un componente de V1 SUPERSEDED aún publicada no se archiva aunque V2 activa no lo contenga. Tras republicar V2 o retirar V1, se archiva únicamente si ninguna otra BOM activa, borrador o publicación vigente lo referencia. Las carreras entre publicación y archivo conservan las referencias y atomicidad.
- Cada permiso BOM autoriza exclusivamente su operación; carecer del permiso correspondiente deniega la acción. Un titular histórico de `PRODUCT_BOM_MANAGE` no recibe automáticamente los cinco permisos. Comprobar aislamiento, auditoría y separación de costos/publicación.

Estos criterios son especificaciones futuras, no pruebas ejecutadas. EP-04 permanece con 43/43 definiciones aprobadas funcionalmente; ajustes técnicos y aceptación independiente pendientes. EP-09 / HU-020 es el siguiente refinamiento.

## Criterios de aceptación para pruebas futuras

| Historia / definiciones | Escenario y resultado esperado |
|---|---|
| HU-011 / 01–10 | Crear compuesto DRAFT sin BOM es válido. Activación o publicación sin BOM activa válida, con componente ajeno, tipo VARIABLE/COMPOSITE, cantidad inválida o componente inactivo se rechaza sin cambios. Componente activo no publicado es admisible; inactivación posterior advierte y bloquea nuevas publicaciones sin alterar la publicada. |
| HU-011 / 05,09 | Cambiar precio de componente no recalcula precio compuesto. Sin existencias el registro/activación/publicación no crea movimientos, reservas, órdenes ni compras. |
| HU-012 / 11–13 | Cantidades positivas de hasta tres decimales respetan divisibilidad y unidad base; cero, negativos, exceso de precisión o duplicar componente se rechazan. El componente de otro tenant no es accesible. |
| HU-012 / 14–19 | Cambiar BOM activada crea versión; activación atómica sustituye anterior. Recuperar V1 con V3 activa crea V4. Cancelar borrador conserva auditoría. Referencias activas/borrador impiden eliminar componente; referencias históricas se preservan. |
| HU-012 / 15,21 | Dos activaciones concurrentes no dejan más de una ACTIVE, conservan control optimista y auditoría de operaciones confirmadas; rechazo o fallo no deja cambios parciales. |
| HU-012 / 07,12,16,20 | Control general e individual ocultan líneas en backend público sin retirar componentes de BOM interna. V2 administrativa no cambia V1 pública hasta republicación autorizada; se conserva referencia BOM. Sin permisos BOM específicos se deniega y no se exponen costos. |
| HU-013 / 22–28 | DRAFT admite modalidad omitida; activación requiere exactamente una modalidad aprobada. Tiempo opcional en minutos es distinto del despacho. Cambios exigen PRODUCT_UPDATE y auditoría; información pública cambia solo al republicar. |
| HU-021 / 29–35 | Padre sin SKU/precio/costo y variante con SKU, padre del mismo tenant y atributos de selección única válidos. Combinaciones incompletas, duplicadas entre no archivadas, SKU duplicado incluido archivado, padre ajeno/archivado o combinación inválida rechazan activación. Solo crear combinaciones seleccionadas. |
| HU-021 / 34,36–38 | Una variante usa solo imágenes propias publicadas o, si no existen, imágenes publicadas del padre. Visibilidad requiere empresa, padre y variante elegibles; padre sin variante visible se oculta sin cambiar flag y reaparece al recuperar elegibilidad. Inactivar padre oculta variantes sin alterar sus estados/flags. |
| HU-021 / 39–43 | Combinación identificadora se modifica solo en DRAFT; fuera de DRAFT se rechaza. Se rechazan variante de variante, traslado o cruce de tenant. No se archiva padre con variantes pendientes salvo lote autorizado y atómico que archive todas; sin borrado físico ni cascada. Verificar permisos, auditoría y versión en éxitos y rechazos. |

## Estado y siguiente refinamiento

HU-011, HU-012, HU-013 y HU-021: REFINAMIENTO FUNCIONAL APROBADO. EP-04: 43/43 definiciones aprobadas funcionalmente. Implementación, cierre técnico y aceptación independiente pendientes para lo no acreditado. EP-09 Precios es la siguiente épica de refinamiento, sin inicio de implementación autorizado.
