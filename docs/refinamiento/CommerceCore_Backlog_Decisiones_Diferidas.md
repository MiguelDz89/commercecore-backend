# CommerceCore — Registro de decisiones diferidas y pendientes

**Fecha de actualización:** 18/11/2026  
**Alcance:** conservar los diferidos post-MVP y detallar pendientes del refinamiento EP-02/EP-03/EP-07/EP-08/EP-10. Este registro no autoriza desarrollo ni declara decisiones técnicas.

## Identificadores y fuente canónica

El repositorio no contenía el archivo de registro previamente referido. Este documento se crea como registro complementario a [Definiciones Funcionales MVP v0.3](CommerceCore_Definiciones_Funcionales_MVP_v0.3.md) y al [acta del 18/11/2026](CommerceCore_Acta_Refinamiento_2026-11-18.md).

OBS-004 normaliza las decisiones diferidas como DIF-001–DIF-005. Se conservan DF-001 de precios y DF-042 de modo presentación; las referencias anteriores DF-001 y DF-004 del material de diferidas quedan como antecedentes sustituidos.

## Diferidos post-MVP

| ID canónico / referencia | Alcance diferido | Relación | Estado |
|---|---|---|---|
| DIF-001 | Perfiles que agrupan múltiples roles, distintos de asignar varios roles a un usuario. | EP-02 / HU-005 | Diferido post-MVP. Referencia histórica propuesta DF-001; DF-001 de precios se conserva. |
| DIF-002 | Cierre/notificación proactiva de sesiones en tiempo real mediante SSE/WebSockets. | EP-02 / HU-006 | Diferido post-MVP. Referencia de sesión registrada; no se encontró definición previa en los documentos del repositorio. |
| DIF-003 | Uso de dispositivos físicos FIDO2 para superadministradores. | EP-02 / HU-029 | Diferido; WebAuthn sigue obligatorio mediante mecanismo aprobado, sin exigir dispositivo físico FIDO2 en MVP. |
| DIF-004 | Modo presentación con campos ocultables, activación por sesión y filtrado backend con RBAC. | Historia independiente fuera de F | Diferido; DF-042 conserva la decisión funcional histórica y DF-004 es referencia anterior del material de diferidas. |
| DIF-005 | Transformaciones avanzadas de Excel, fórmulas personalizadas y reglas complejas. | EP-07 / HU-017/018 | Diferido post-MVP; no se encontró definición previa en los documentos del repositorio. |

## Pendientes de refinamiento dentro de historias existentes

| Historia | Pendiente | Lo ya aprobado que no debe reabrirse por inferencia |
|---|---|---|
| EP-02 / HU-005 | Matriz exacta de permisos por plantilla; permisos para crear/modificar roles; límites de permisos administrables y flujo de concesión. | Usuario → roles → permisos; cuatro plantillas; roles personalizados tenant-scoped; autorización específica; no escalamiento. |
| EP-02 / HU-006 | Diseño que aplique la revocación inmediatamente en backend y cómo se coordina con JWT/sesiones. | JWT vigente y sesión abierta no eluden revocación; no se exige polling de Angular; WebSocket/SSE diferido. |
| EP-02 / HU-004 | Detalles de verificación de correo, pantallas y reenvíos más allá de las reglas aprobadas. | Enlace de 6 horas, un uso, emisión nueva invalida anterior; cualquier correo válido; auditoría. No sustituir por 24 horas. |
| EP-02 / HU-031 | Verificación documental de identidad/relación con empresa y procedimiento excepcional paso a paso. | Autoservicio ordinario si conserva correo; un superadministrador para excepción, WebAuthn, motivo, auditoría y alerta; sin suplantación. |
| EP-02 / HU-029 | Diseñar reautenticación, vigencia y tratamiento de MFA opcional no configurado. | WebAuthn obligatorio para superadministradores y TOTP obligatorio para administradores empresariales. |
| EP-02 / HU-030 | Definición 25 pendiente de detalle dentro del MVP: persistencia, reintentos, idempotencia, fallos, canales y operación. | Clasificación, destinatarios, canales y umbral inicial 5/15/15 aprobados en acta EP02-002. |
| EP-03 / HU-010 | Preparar V9, mapeos conservadores y catálogo ATTRIBUTE_READ/CREATE/UPDATE/DELETE en HU-010.1 bajo autorización independiente. | Los códigos y reglas están aprobados por EP02-002 y ATTR-D01–D08. Las asignaciones reales corresponden a I. HU-007 acreditó el corte administrativo CATEGORY_* con V7. |
| EP-10 / HU-022A/B | Diseño de tablas públicas, historial y compatibilidad con F en G. | Tres permisos independientes por acción; edición no actualiza publicación; elegibilidad y auditoría. |
| EP-09 / HU-020 | Contrastar default de costos para Administrador con matriz técnica vigente. | `PRODUCT_COST_READ` y `PRODUCT_COST_UPDATE` separados; lectura no implica escritura; no exposición no autorizada. |
| EP-08 / HU-019 | Diseño técnico/comercial de archivo y recuperación histórica, cotización, evidencia y SLA. | `AUDIT_READ`, aislamiento por tenant, inmutabilidad, retención mínima de cinco años y ventana inicial de un año configurable. |
| EP-07 / HU-017/018 | Errores parciales, duplicados internos, variantes, múltiples hojas, concurrencia y administración de plantillas. | Motor compartido, plantilla estándar y personalizadas, mapeo reutilizable, preview/execute, aislamiento, no publicación automática. |

## Fuera del MVP, sin épica o HU asignada

Compras transaccionales e inventario físico siguen fuera del MVP. Para una fase futura se registran como decisiones funcionales en principio, sin crear una nueva épica ni asignar historias: permisos separados para consultar/ajustar existencias y para consultar/registrar/aprobar compras; una persona puede registrar y aprobar una compra si cuenta con ambos permisos; una aprobación bajo el umbral configurable por empresa y dos aprobadores distintos para importe mayor o igual al umbral; el creador puede ser uno de ellos si está autorizado; todas las aprobaciones se auditan. El umbral y el flujo detallado requieren refinamiento antes de planificar implementación.

## Decisiones funcionales aprobadas que no son diferidas

La revocación inmediata backend, activación de seis horas, política MFA base, flujo ordinario/excepcional de recuperación, canales generales de alertas, permisos de producto/costo/auditoría/importación y permisos independientes de publicación están aprobados en el acta 18/11 y se mantienen en MVP donde corresponda. Los pendientes técnicos no cambian su estado funcional aprobado.


> **Actualización CODEX-REF-EP02-002:** La [matriz canónica y acta de las 25 definiciones](CommerceCore_Acta_Refinamiento_EP02_002.md) prevalecen sobre redacciones funcionales anteriores incompatibles. Definiciones 01–24 aprobadas; 25 mantiene principios aprobados y detalle pendiente dentro de HU-030. MFA TOTP es obligatorio para administradores empresariales y opcional para otros usuarios; WebAuthn sigue obligatorio para ambos superadministradores. OBS-001 conserva tres permisos de publicación; OBS-002 exige asignación explícita de costos; DIF-001–005 está resuelto. EP-02 sigue abierta. F conserva cierre técnico histórico, sin aceptación independiente.


EP03-001 aprueba funcionalmente HU-007–HU-010; el código de barras queda pendiente de otro incremento, sin excluirlo necesariamente del MVP. EP03-002 resolvió la recuperación del texto individual 11–20 y los campos de categoría. Queda pendiente diseñar la representación simultánea de cambios pendientes y despublicación y contrastar técnicamente las reglas. Ver [acta EP03-001](CommerceCore_Acta_Refinamiento_EP03_001.md).


## DIF-006 — Disponibilidad y aprovisionamiento de compuestos

Diferido fuera del MVP, sin crear épica ni historia: calcular unidades preparables desde componentes y existencias, identificar faltantes incluidos componentes ocultos, calcular necesidades de aprovisionamiento, gestionar solicitudes de compra y reservas para pedidos, producción/ensamblaje, consumo de componentes y existencias de terminados. Conservar BOM usada en cada operación, diferenciar necesidades por modalidad y coordinar compras, inventario, producción y pedidos tras refinamiento. Crear administrativamente un compuesto no genera compras automáticas.

Ejemplo: ramo con 12 rosas (120 disponibles), 1 chocolate bitter (15), 1 chocolate blanco (10), 1 chocolate frutado (0) y 1 pisco (8). El registro es válido; para preparar nuevas unidades se requiere aprovisionar chocolate frutado. Si es PREASSEMBLED, unidades terminadas pueden estar disponibles aunque falte un componente. Falta de existencias no bloquea registro, activación ni publicación en MVP.

## DIF-007 — Extensiones de composición y variantes

Diferidos: compuestos como componentes y BOM recursivas; conversiones controladas de tipos y de unidades; componentes opcionales, alternativos y sustituciones automáticas; variantes con BOM independientes; personalización en pedidos; cálculo automático de costos de materiales sujeto a refinamiento; desglose configurable en facturas y guías sujeto a reglas funcionales y normativas. Sin fechas comprometidas ni nuevas épicas. Ver [acta EP04-001](CommerceCore_Acta_Refinamiento_EP04_001.md).


## Capacidades futuras de precios y ventas — EP09-001

Sin asignar nueva épica, HU o ID: cupones/promociones, precios por cliente/temporada, descuentos personalizados, ventas multimoneda, facturación/impuestos detallados, costo automático de BOM, valoración de inventario, cotizaciones formales y reglas transaccionales de compra/venta. Una venta futura sin precio de lista requiere determinar y justificar el precio mediante procedimiento autorizado. Una venta futura con precio unitario cero requiere correo y bandeja al administrador y advertencia al vendedor; registrar precio cero en catálogo no genera esas alertas. Detalles de confirmación y ejecución se refinan en ventas. Véase [EP09-001, definición 31](CommerceCore_Acta_Refinamiento_EP09_001.md). Se conservan DIF-001–DIF-007.

## DIF-008 — Administración de marcas

Evolución posterior a la representación textual temporal de [PROD-D03](CommerceCore_Acta_Refinamiento_EP03_001.md#hu-008--productos-simples-definiciones-0610). Alcanza la administración de una entidad BRAND con identificador propio, aislamiento multiempresa, RBAC, ciclo de vida y unicidad. PRODUCT se asociará por `brand_id`. La transición deberá conciliar y migrar los valores textuales, preservar referencias históricas y contemplar búsqueda y filtrado por marca. El diseño físico, los permisos y las reglas definitivas requieren aprobación futura.

## Dependencias conservadas de HU-010

HU-021 conserva generación de combinaciones, atributos específicos y nuevas reglas de VARIANT. G conserva proyección, filtros públicos y PENDIENTE_PUBLICACION. H/I, DIF-008 y P2–P5 mantienen sus gates. La conversión posterior de tipos de atributo, la conversión automática de unidades, la regularización masiva automática y los cambios de arquitectura quedan fuera del incremento. Este registro conserva los identificadores diferidos vigentes. [DoR de HU-010](plan-ejecucion.md#codex-dor-ep03-003--dictamen-y-gates-de-hu-010).
