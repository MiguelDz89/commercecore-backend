# CommerceCore — Consolidado funcional del MVP

**Documento:** CC-DOC-001/002-BASE-v0.3 · **Fecha de corte:** 17/11/2026 (Perú) · **Addendum funcional:** acta 18/11/2026
**Responsable técnico y arquitecto:** Miguel Ángel Díaz Arica  
**Responsable de refinamiento:** Product Owner / QA-documentador  
**Estado:** línea base funcional consolidada; contraste con código, migraciones y pruebas pendiente.  

> Propósito: entregar al chat de desarrollo una fuente de contraste de las decisiones de negocio. Las decisiones aprobadas en el acta del 18/11/2026 actualizan este consolidado y prevalecen sobre redacciones anteriores incompatibles. Este documento no certifica la implementación ni autoriza cambios de arquitectura, commits, push o despliegues. Los puntos marcados como propuesta o pendientes deben resolverse antes de implementar su detalle. EP-02 continúa abierta.

## 1. Visión y alcance

CommerceCore es una plataforma SaaS multiempresa para gestionar y publicar catálogos comerciales, con evolución posterior hacia un ERP y comercio electrónico transaccional. Las primeras referencias son Bellas Sorpresas (regalos, arreglos y productos personalizados) y Motorepuestos Díaz (repuestos, kits y compatibilidad vehicular); la solución debe admitir otras empresas sin acoplarse a estos dominios.

**Objetivo del MVP:** que una empresa autorizada gestione usuarios, permisos, categorías, productos, variantes, atributos, precios, composiciones, imágenes y compatibilidad; importe datos mediante Excel y publique un catálogo público de consulta independiente, con aislamiento y auditoría verificables.

### 1.1 Alcance vigente

| ID | Módulo | Alcance funcional |
|---|---|---|
| MVP-01 | Empresas | Alta, consulta, modificación controlada, límites, suspensión y reactivación. |
| MVP-02 | Identidad | Cuentas, membresías, autenticación y recuperación. |
| MVP-03 | Seguridad | Roles y permisos por tenant; autorización de plataforma, MFA administrativo. |
| MVP-04 | Categorías | Clasificación del catálogo. |
| MVP-05 | Productos | Productos simples y compuestos, estados y consultas. |
| MVP-06 | Atributos | Características configurables y tipadas. |
| MVP-07 | Composiciones | BOM versionada; modalidades COMPONENT_PICK, PREASSEMBLED, MAKE_TO_ORDER. |
| MVP-08 | Multimedia | Imágenes de productos y variantes. |
| MVP-09 | Compatibilidad | Modelos de vehículos y asociaciones opcionales con productos. |
| MVP-10 | Importación | Excel: previsualización, validación y confirmación. |
| MVP-11 | Auditoría | Registro de operaciones de tenant y plataforma, inmutabilidad, retención y recuperación. |
| MVP-12 | Precios | Compra, lista/minorista y escalones mayoristas configurables. |
| MVP-13 | Variantes | SKU, precios, estados y publicación independientes. |
| MVP-14 | Catálogo público | Publicación y consulta de productos elegibles por empresa, sin compras. |

**Fuera del MVP:** proveedores, compras y recepciones transaccionales, inventario físico, almacenes, movimientos de stock, pedidos, carrito, facturación, pagos en línea/pasarelas, acceso de soporte a datos privados, suplantación de usuarios, modo presentación, exportación administrativa de empresas a Excel/CSV y adquisición de llaves físicas de seguridad. La regularización de una deuda de servicio es una condición administrativa, no autorización para implementar un módulo de facturación o pagos. Los mecanismos de archivo y recuperación de auditoría tienen requisitos aprobados; su automatización y cobro deben refinarse sin ampliar implícitamente el alcance transaccional.

El registro de capacidades diferidas post-MVP y sus referencias documentales está en [CommerceCore_Backlog_Decisiones_Diferidas.md](CommerceCore_Backlog_Decisiones_Diferidas.md). Diferido no equivale a fecha comprometida. Compras e inventario se documentan como alcance futuro sin crear nuevas épicas o historias.

## 2. Actores, límites y responsabilidades

| Actor | Competencia | Restricciones |
|---|---|---|
| Superadministrador operativo | Administración de plataforma y recuperación de administración empresarial. | No accede a datos comerciales privados de ninguna empresa por su privilegio de plataforma. |
| Superadministrador de emergencia | Contingencia y recuperación de plataforma. | Uso exclusivamente de emergencia, credenciales/recuperación independientes; mismas restricciones comerciales. |
| Administrador de empresa | Administrar su tenant, usuarios y permisos delegables. | No crea empresas ni concede privilegios superiores a los propios; no opera otros tenants sin membresía autorizada. |
| Gestor de catálogo | Gestionar el catálogo y publicar según permisos autorizados. | Solo su contexto autorizado; plantilla inicial aprobada, matriz técnica exacta pendiente. |
| Editor de catálogo | Crear y editar información del catálogo según permisos autorizados. | No publica por el solo hecho de editar; plantilla inicial aprobada, matriz técnica exacta pendiente. |
| Consulta interna | Consultar operaciones expresamente autorizadas. | Sin privilegios de modificación por defecto; plantilla inicial aprobada, matriz técnica exacta pendiente. |
| Cliente público | Consultar catálogo publicado. | Solo datos explícitamente públicos, no costos, escalones ni información administrativa. |

Las cuatro plantillas iniciales aprobadas para HU-005 son Administrador de empresa, Gestor de catálogo, Editor de catálogo y Consulta interna. Son plantillas combinables y personalizables, no roles rígidos. La tabla no define una asignación técnica exhaustiva de permisos.

La identidad de la cuenta y las membresías son conceptos distintos: una persona puede pertenecer a varios tenants, pero ninguna pertenencia se deriva del DNI/RUC compartido. El rol de plataforma no es un rol empresarial y no concede acceso implícito a datos de negocio.

## 3. EP-01 — Empresas y multi-tenancy

**Estado de refinamiento:** reglas principales aprobadas; quedan detalles operativos identificados en la sección 10. **Estado de entrega:** no certificado por QA. Prioridad P0.

### 3.1 Alta e identificación (HU-002)

| Regla | Definición | Estado |
|---|---|---|
| RN-TEN-001 | Se admiten empresas formalizadas y emprendimientos sin RUC. Si hay RUC se registra; en caso contrario se exige DNI del titular. No se admite alta sin identificación válida. | Aprobada |
| RN-TEN-002 | Un DNI puede asociarse a varios emprendimientos; cada uno tendrá un tenant independiente. | Aprobada |
| RN-TEN-003 | Un RUC puede asociarse a varios tenants/marcas. DNI/RUC no son claves únicas del tenant. | Aprobada |
| RN-TEN-004 | El superadministrador asigna un administrador inicial obligatorio. Ninguna empresa activa puede existir sin al menos un administrador activo. | Aprobada |
| RN-TEN-005 | Un administrador puede crear otros administradores de su empresa y otorgar permisos iguales o inferiores a los propios, nunca superiores ni de plataforma. | Aprobada |
| RN-TEN-006 | El superadministrador configura un máximo de administradores por tenant, como mínimo uno. No se admiten nuevas altas que excedan el límite; los cambios se auditan. | Aprobada |
| RN-TEN-007 | El superadministrador puede reducir el máximo aunque haya administradores excedentes. Existe un plazo de gracia de 24 horas antes de la revocación; se audita y se emiten alertas. | Aprobada; procedimiento al vencimiento pendiente |

**Regla transversal:** solo el superadministrador de plataforma puede crear tenants; no hay registro público de empresas. Una empresa activa nunca queda sin administrador activo, incluso después de una revocación, bloqueo de cuenta o cambio de membresía. La recuperación administrativa no debe violar este invariante.

**Datos de alta propuestos (no todos validados todavía):** razón social, nombre comercial, tipo/número de documento, país, moneda principal y correo de contacto obligatorios; teléfono, dirección, logo opcionales. Para un emprendimiento sin razón social formal, falta acordar cómo registrar el nombre legal del titular. El formato, validación y unicidad del identificador público/slug de tenant son pendientes. No debe aplicarse unicidad global a DNI/RUC.

### 3.2 Consulta y mantenimiento (HU-003)

- El superadministrador podrá consultar y administrar datos propios de la plataforma: identificación, estado, límites, administradores y demás metadatos de gestión autorizados. No podrá consultar el catálogo privado, costos ni operaciones comerciales del tenant.
- Los listados mostrarán datos mínimos; no se mostrarán RUC/DNI completos en el listado. Los identificadores, correos y nombres de usuario se enmascararán según necesidad. El detalle mostrará únicamente información necesaria para el rol autorizado. Se debe cerrar el patrón exacto de enmascaramiento y los campos sensibles permitidos.
- El administrador de empresa podrá modificar nombre comercial, logo, teléfono y dirección de su propia empresa.
- Cambiar razón social, DNI o RUC requiere aprobación del superadministrador y auditoría. El flujo de solicitud/aprobación y estados se detallarán en refinamiento técnico-funcional.
- No habrá exportación administrativa de la lista de empresas a Excel o CSV en el MVP. El modo presentación queda para una fase posterior; para demos se recomienda entorno independiente con datos ficticios.

### 3.3 Ciclo de vida: suspensión y reactivación (HU-023, HU-023A, HU-024)

**RN-TEN-008 — No eliminar:** únicamente suspender/reactivar desde la aplicación; preservar datos, configuración e historial. No exponer eliminación definitiva de tenants.

**RN-TEN-009 — Motivos de suspensión:** elegir motivo obligatorio de un catálogo predefinido. Incluye falta de pago, solicitud del titular, incumplimiento contractual, incumplimiento de condiciones de uso, incidente de seguridad y otros. Para OTROS, descripción obligatoria no vacía ni compuesta solo por espacios. Para incumplimiento contractual, documento de sustento obligatorio (carta u otro documento). En los demás motivos el sustento no se declaró obligatorio. Registrar motivo, detalle, documento y cambio de estado con acceso restringido; nunca publicar la causa.

**Dos modalidades de suspensión:** se distinguen por reglas de acceso, no se impone un modelo físico de estados.

| Capacidad | Empresa activa | Suspensión ordinaria | Suspensión grave/seguridad |
|---|---|---|---|
| Administrador de empresa: lectura autorizada | Sí | Sí, solo lectura | No |
| Administrador: escrituras | Según permisos | No | No |
| Usuarios operativos | Según permisos | No | No |
| API privada del tenant | Según permisos | Solo lectura autorizada del administrador | Bloqueo total de acceso empresarial |
| Catálogo público | Según elegibilidad | No | No |
| Datos y banderas de producto | Conservados | Intactos | Intactos |
| Gestión de plataforma autorizada | Sí | Sí | Sí |

La suspensión grave es excepcional y procede únicamente por motivos graves predefinidos: incidente de seguridad confirmado (p. ej., compromiso de credenciales o fuga), orden legal válida o incumplimiento contractual grave documentado. No admite OTROS. Requiere reautenticación WebAuthn del superadministrador, motivo, auditoría y alerta. Bloquea a todos los usuarios empresariales, incluido su administrador. No se debe confundir con la suspensión ordinaria, donde el administrador conserva solo lectura. La validación legal/de evidencia corresponde al proceso administrativo; no se presupone automatización.

**Reactivación — requisitos aprobados:**

1. Únicamente el superadministrador puede reactivar.
2. Debe existir al menos un administrador activo antes de activar la empresa.
3. Si el motivo de suspensión fue falta de pago, la deuda debe haberse regularizado primero. La forma de constatarlo queda pendiente; no implementar pagos en línea por inferencia.
4. Seleccionar un motivo de reactivación predefinido o OTROS con texto obligatorio no vacío; motivos exactos de reactivación por definir.
5. Reautenticación WebAuthn obligatoria inmediatamente antes de ejecutar la reactivación.
6. Registrar transición, actor, motivo y resultado en auditoría.

**DF-016 — Catálogo durante suspensión:** bloqueo global e inmediato del catálogo público; mostrar únicamente mensaje neutro «Catálogo no disponible», sin datos de empresa ni causa. No cambiar estado, indicador de publicación ni versión comercial de cada producto/variante. Al reactivar, recuperar automáticamente la visibilidad de los registros elegibles según sus estados y banderas originales; no exigir republicación individual ni generar miles de operaciones de producto. Auditar la transición de empresa. Ejemplo: 1.000 productos, 200 inactivos, 300 activos no publicados, 500 activos publicados: vuelven a ser visibles únicamente los 500 elegibles, sujeto a reglas de variantes.

**Aislamiento aprobado:** en toda API privada dependiente de tenant, un usuario autenticado de A que intenta operar sobre B sin membresía/permisos obtiene 403 o equivalente sin datos ni metadatos de B. Probar manipulación de tenantId y de identificadores anidados, no solo endpoints de productos. Las sesiones y tokens existentes no deben eludir una suspensión o revocación. Las otras empresas continúan operando.

### 3.4 Reducción del máximo de administradores

Ejemplo acordado: de cinco administradores a tres. El cambio se permite y se concede un período de gracia de 24 horas antes de retirar privilegios excedentes. No debe darse de baja una cuenta global ni perder su historial por editar una membresía. Durante el período se debe impedir aumentar el excedente. **Pendiente de aprobación:** quién selecciona a los administradores excedentes, si puede reordenarse la selección durante el plazo, aviso antes del vencimiento, política si nadie elige y comportamiento cuando se modifica el límite nuevamente. No aplicar revocación arbitraria ni dejar el tenant sin administración. La selección explícita por el superadministrador fue propuesta, no confirmada de forma separada.

## 4. EP-02 — Identidad, seguridad, roles y permisos (refinamiento parcial adelantado)

### 4.1 Reglas aprobadas para plataforma

| Regla | Definición |
|---|---|
| RN-SEG-001 | Un superadministrador operativo. |
| RN-SEG-002 | Un superadministrador de emergencia exclusivamente para contingencias. |
| RN-SEG-003 | Credenciales y mecanismos de recuperación independientes, almacenados de forma segura. |
| RN-SEG-004 | Alertas de seguridad ante ingreso del superadministrador y cambio de contraseña; los canales generales se precisan en HU-030 y la lista final de eventos permanece en refinamiento. |
| RN-SEG-005 | Recuperación administrativa de una empresa por el superadministrador, con reautenticación WebAuthn y motivo obligatorio auditado. |
| RN-SEG-006 | El superadministrador administra la plataforma sin acceso privilegiado a datos comerciales privados de tenants. |
| RN-SEG-007 | Acceso temporal de soporte y suplantación excluidos del MVP. |

**Autenticación aprobada:** Keycloak, usuario + contraseña + WebAuthn obligatorio para ambas cuentas de superadministrador. Se posponen dispositivos físicos FIDO2; usar autenticadores de plataforma compatibles (p. ej., biometría/PIN del dispositivo). No se sustituye WebAuthn por SMS, correo o métodos más débiles como alternativa automática; configuración exacta y recuperación segura deben diseñarse y probarse. La cuenta de administrador de infraestructura/Keycloak es distinta del superadministrador de CommerceCore (recomendación técnica). La aplicación no debe confiar solo en el rol: la exigencia de MFA y la reautenticación deben poder verificarse en backend. El privilegio PLATFORM_SUPER_ADMIN procede de OIDC/Keycloak, no de RBAC de empresa; asignación no pública. Identity gestiona cuentas, membresías y permisos de negocio.

**Reautenticación:** obligatoria para recuperación administrativa, suspensión grave y reactivación. Se recomienda evaluar otras operaciones de alto impacto (cambio de límites y credenciales), sin declararlas aprobadas hasta su refinamiento.

**Alertas:** la sesión del 18/11 aprobó la separación de eventos de plataforma y empresa, la bandeja interna para eventos informativos, correo para eventos críticos y Telegram opcional. Se consideran relevantes los accesos de superadministradores, acceso de emergencia, cambios de contraseña del superadministrador y recuperaciones excepcionales. Clasificación, destinatarios, canales y umbrales iniciales se detallan en el acta EP02-002; acciones automáticas adicionales permanecen pendientes. Nunca enviar secretos, contraseñas, tokens ni datos comerciales privados. La auditoría es independiente de la entrega y no se invalida ni silencia por un fallo de notificación.

### 4.2 Matriz funcional de privilegios (resumen)

| Operación | Superadministrador | Administrador tenant | Usuario operativo | Público |
|---|---|---|---|---|
| Crear tenant | Sí | No | No | No |
| Suspender/reactivar tenant | Sí | No | No | No |
| Configurar máximo admins | Sí | No | No | No |
| Recuperar administrador | Sí | Delegación normal propia | No | No |
| Aprobar modificación DNI/RUC/razón social | Sí | Solicita | No | No |
| Gestionar usuarios/permisos de tenant | Solo funciones de plataforma de recuperación autorizadas | Según permisos delegables propios | Según permiso específico si aplica | No |
| Consultar datos comerciales privados | No por rol de plataforma | Según permisos y membresía | Según permisos y membresía | No |
| Consultar costos | No por rol de plataforma | Solo permiso específico | Solo permiso específico | No |
| Publicar/republicar productos | No por rol de plataforma | Según permisos | Según permisos | No |
| Consultar catálogo público | Como cualquier visitante, solo datos públicos | Sí | Sí | Sí |

### 4.3 Roles y permisos empresariales — HU-005 (refinamiento del 18/11/2026)

El modelo funcional aprobado es **Usuario → Roles → Permisos**. CommerceCore define y controla los permisos técnicos. Cada empresa puede crear roles propios combinando permisos que esté autorizada a administrar y asignar a sus usuarios; un usuario puede tener varios roles dentro de una empresa. Roles y asignaciones están aislados por tenant. Solo usuarios con autorización específica pueden administrar y asignar roles, y nadie puede delegar privilegios superiores a los que administra. Los privilegios de superadministrador de plataforma son independientes del RBAC empresarial.

Las plantillas iniciales aprobadas se listan en §2. Son plantillas, no roles inmutables. El Administrador administra usuarios, roles y operaciones autorizadas de su empresa; el Gestor administra catálogo y puede publicar; el Editor crea y edita sin que la edición le otorgue publicación; Consulta interna solo realiza lecturas autorizadas. La matriz técnica exacta por plantilla, incluidos los permisos de creación/modificación de roles, permanece pendiente de refinamiento. No convertir asignaciones sugeridas en permisos definitivos.

### 4.4 Revocación y desactivación — HU-006

- La revocación de permisos o membresías debe surtir efecto inmediatamente en la autorización del backend. Una sesión abierta o un JWT todavía vigente no debe permitir ejecutar nuevas operaciones protegidas con el permiso revocado.
- Modificar los permisos de un rol afecta automáticamente a todos los usuarios que tienen asignado ese rol. Las modificaciones y revocaciones relevantes se auditan.
- Desactivar a un usuario impide inmediatamente nuevas operaciones protegidas y nuevos ingresos.
- No se requiere que Angular consulte de manera continua el estado de cuenta. La notificación proactiva/cierre de interfaz mediante WebSocket o SSE queda diferida.
- Este requisito funcional no prescribe invalidación de sesiones en Keycloak ni presume que invalidar una sesión invalide por sí solo JWT autocontenidos. La solución de autorización debe asegurar el efecto inmediato en backend y su mecanismo requiere contraste técnico.

### 4.5 Alta y activación de usuarios — HU-004

El administrador empresarial crea usuarios únicamente dentro de su empresa. Se admite cualquier correo electrónico válido, sin exigir dominio corporativo. La activación utiliza un enlace temporal de **seis horas**, de un solo uso. Cuando corresponda, el usuario puede solicitar otro enlace; cada nueva emisión invalida el enlace anterior. La creación, emisión/reenvío y activación relevantes se auditan. La regla transversal del MVP es borrado lógico desde la aplicación.

### 4.6 Recuperación administrativa — HU-031

**Recuperación ordinaria:** cuando el usuario conserva acceso a su correo, utiliza el autoservicio de Keycloak y no requiere intervención del superadministrador.

**Recuperación excepcional:** cuando perdió todos sus mecanismos normales, interviene un superadministrador de plataforma autorizado. Deben verificarse la identidad del solicitante y su relación con la empresa; se exige motivo, reautenticación WebAuthn del superadministrador, auditoría y alerta. Basta un superadministrador, sin aprobación obligatoria de un segundo. No se permite suplantar al usuario ni revelar contraseñas. La comprobación documental y los pasos exactos de recuperación siguen pendientes de detalle.

### 4.7 MFA — HU-029

- Superadministrador operativo y superadministrador de emergencia: contraseña y WebAuthn obligatorios.
- Administradores empresariales: TOTP obligatorio; otros usuarios empresariales: TOTP opcional.
- Keycloak gestiona los mecanismos de autenticación.
- Keycloak gestiona TOTP empresarial; una cuenta administradora en al menos una empresa debe autenticarse con MFA.
- El requisito anterior de MFA opcional para administradores queda sustituido por la definición 16.

### 4.8 Alertas de seguridad — HU-030

Se separan eventos de seguridad de plataforma y de cada empresa, manteniendo aislamiento entre tenants. Los eventos informativos se presentan en la bandeja interna de CommerceCore. Los eventos críticos se envían por correo; Telegram puede añadirse como canal opcional. La auditoría es independiente de la entrega de alertas. Nunca incluir contraseñas, tokens ni secretos.

Se consideran relevantes los accesos de superadministradores, el acceso de emergencia, cambios de contraseña del superadministrador y recuperaciones excepcionales. Clasificación, destinatarios, canales y umbrales iniciales están aprobados en definiciones 21–24; la confiabilidad de entrega de la definición 25 continúa pendiente de detalle.

**Pendientes principales de EP-02:** contraste de la matriz aprobada y diseño de administración de roles; comprobación documental y pasos de recuperación excepcional; detalles de confiabilidad de alertas; y solución técnica que garantice revocación efectiva en backend sin confiar en la vigencia del JWT. EP-02 continúa abierta. No confundir privilegios de plataforma con membresía empresarial ni permitir que el superadministrador se autoasigne membresías para eludir controles.

## 5. Catálogo, productos y variantes

### 5.1 Modelo funcional

- Categorías, atributos configurables tipados, productos SIMPLE y COMPOSITE, BOM versionada y modalidades COMPONENT_PICK, PREASSEMBLED y MAKE_TO_ORDER.
- Variantes de productos: por ejemplo, una caja de regalo pequeña, mediana y grande. Cada variante tiene su propio SKU, precio de lista, escalones mayoristas y estado/indicador de publicación. Las combinaciones de variantes e imágenes requieren refinamiento en EP-04; SKU es único por empresa conforme a EP03-001.
- Los futuros movimientos de inventario deberán poder identificar variante individual, pero **el inventario no entra en el MVP**. No bloquear publicación por desconocer existencias ni inferir stock de los estados.
- Compatibilidad vehicular opcional mediante modelos de vehículo y asociaciones producto–vehículo. El catálogo no se limita a repuestos.

### 5.2 Estados y publicación (DF-010 a DF-014)

Estados funcionales: **Pendiente de recepción** (solicitado a proveedor, todavía no recibido; registro interno), **Activo** (habilitado para comercializar) e **Inactivo** (deshabilitado). Nombres técnicos definitivos y transiciones permitidas se deberán alinear al modelo existente. El estado no constituye gestión de compras ni inventario; se administra manualmente en el MVP.

- Todo producto y toda variante posee indicador de publicación independiente, visible en el mantenimiento de catálogo.
- Solo un registro activo puede habilitar su indicador de publicación. Al pasar un producto a inactivo, desactivar automáticamente su indicador. La misma restricción de elegibilidad se aplica a variantes; precisar el efecto físico sobre las banderas de las variantes cuando se inactiva el padre, sin perder decisiones independientes por inferencia.
- Reactivar un producto no enciende automáticamente su indicador. La publicación, pausa/ocultamiento y republicación requieren autorización funcional y auditoría.
- Ocultar un producto del catálogo no implica inactivarlo; puede permanecer activo internamente.
- Para mostrar una variante, tanto el producto padre como la variante deben estar activos y tener su indicador de publicación habilitado, además de que la empresa esté activa. La suspensión de empresa es una restricción superior, no una modificación de los flags individuales.
- Los cambios de estado conservan autorización separada para la capacidad de estado. OBS-001 conserva `PRODUCT_PUBLISH` para la primera publicación, `PRODUCT_UNPUBLISH` para retirar y `PRODUCT_REPUBLISH` para republicar, asignables independientemente. Editar un producto no modifica automáticamente su versión publicada: existen una versión editable y una versión publicada, y los cambios esperan una publicación autorizada. OBS-003 aprueba tablas adicionales independientes para información pública; el modelo detallado y el versionado quedan pendientes de diseño para G.
- No publicar automáticamente desde una importación Excel.

| Estado empresa | Producto activo y publicado | Variante activa y publicada | Visibilidad variante |
|---|---|---|---|
| Activa | Sí | Sí | Visible |
| Activa | Sí | No | Oculta |
| Activa | No | Sí | Oculta |
| Suspendida (cualquiera) | Sí | Sí | Oculta |

Un producto sin variantes es visible si la empresa está activa y él está activo/publicado. Falta definir la presentación de un padre con variantes pero sin ninguna variante elegible (detalles de UX y reglas de listado).

### 5.2.1 Permisos funcionales de catálogo — HU-005, HU-007, HU-009, HU-010, HU-022A y HU-022B

- Productos: `PRODUCT_READ`, `PRODUCT_CREATE`, `PRODUCT_UPDATE` y `PRODUCT_DELETE`. `PRODUCT_DELETE` significa eliminación lógica. `PRODUCT_READ` cubre listado, búsqueda y detalle administrativo. El acceso a costos se autoriza aparte.
- Categorías y atributos: permisos funcionales separados CATEGORY_READ/CREATE/UPDATE/DELETE y ATTRIBUTE_READ/CREATE/UPDATE/DELETE, aprobados en EP02-002; contrastar su nomenclatura con la implementación.
- Publicación: `PRODUCT_PUBLISH`, `PRODUCT_UNPUBLISH` y `PRODUCT_REPUBLISH` autorizan respectivamente primera publicación, retirada y republicación, y pueden asignarse de forma independiente. Se conservan elegibilidad, historial y auditoría. La edición ordinaria no publica cambios.
- El borrado lógico se aplica transversalmente desde la aplicación.

**OBS-001:** la unificación anterior bajo `PRODUCT_PUBLISH` queda sustituida por tres permisos independientes. Se conserva V13 y la autorización de cambio de estado permanece separada.

### 5.2.2 Costos — HU-020

Los permisos funcionales aprobados son `PRODUCT_COST_READ` y `PRODUCT_COST_UPDATE`. La plantilla funcional Administrador incluye ambos mediante asignaciones explícitas RBAC; ser administrador o tener `TENANT_ADMIN` no los concede implícitamente; otros usuarios solo los reciben mediante delegación autorizada. Leer costos no concede permiso para modificarlos. Costos de compra y márgenes son restringidos y no deben incluirse en respuestas de API para usuarios no autorizados.

### 5.3 Precios (DF-001, DF-006, DF-007, DF-008)

- Precio de compra/costo, precio de venta de lista (minorista), y precio mayorista configurable mediante escalones por cantidad.
- Se permiten cero o múltiples escalones por producto vendible; cada variante tiene los suyos. No existe máximo comercial fijo ni escalón por defecto. Un eventual límite técnico defensivo requiere justificación documental, conforme a EP09-001.
- Cada escalón se activa cuando la cantidad solicitada es **mayor o igual** a su umbral. Seleccionar el umbral más alto alcanzado. Se aplica el precio de dicho escalón a todas las unidades, no de forma marginal/progresiva.
- Ejemplo: lista S/ 100, desde 5 unidades S/ 90, desde 10 unidades S/ 80.

| Cantidad | Unitario | Total |
|---:|---:|---:|
| 1 | 100 | 100 |
| 4 | 100 | 400 |
| 5 | 90 | 450 |
| 9 | 90 | 810 |
| 10 | 80 | 800 |
| 12 | 80 | 960 |

El salto de total entre 9 y 10 unidades es consecuencia directa de la regla aprobada. Los importes son ilustrativos; el cambio de precio se debe validar con exactitud decimal y política monetaria existente.

- El catálogo público expone únicamente precio de lista, nunca costo de compra ni escalones mayoristas. El costo requiere permisos específicos de lectura y modificación; la autorización debe cubrir DTO, importación, exportaciones que existan, logs, auditoría y snapshots, no solo las pantallas.
- EP09-001 aprobó BigDecimal, hasta dos decimales monetarios, mínimo de dos unidades para escalones, umbrales numéricamente únicos y precios no crecientes, incluidos importes iguales. Cero es válido, los escalones son independientes por SKU y no públicos. Su contraste técnico y las pruebas actuales siguen pendientes.

### 5.4 Catálogo público, imágenes e importación

- Cada empresa tiene un catálogo público independiente para mostrar los productos a clientes sin proceso de compra. No se necesitan existencias conocidas para publicar. La consulta sin autenticación y búsqueda/filtros/detalle con imágenes se consideran backlog de catálogo; canal y URL públicos requieren diseño.
- No exponer costos, condiciones mayoristas, documentos de suspensión, datos de usuarios, auditoría ni información comercial privada. El material no publicado no debe quedar accesible mediante URL directa, búsqueda, caché o API secundaria. El diseño del almacenamiento de imágenes debe respetar elegibilidad y bloqueo global, evitando confiar solo en ocultar la interfaz.
- Multimedia con Cloudflare R2 (S3 compatible), almacenamiento de referencias en PostgreSQL; pendiente la política exacta de imágenes por variante, tamaño/tipo, control de acceso y eliminación.
- Importación Excel utiliza un motor compartido entre empresas, plantilla estándar de CommerceCore y plantillas personalizadas por tenant. Permite mapeo sencillo de columnas y guardar/reutilizar configuraciones. Debe validar campos obligatorios y reglas de negocio, con aislamiento completo por empresa.
- Permisos funcionales: `IMPORT_PREVIEW` para carga, validación y previsualización; `IMPORT_EXECUTE` para confirmar y ejecutar. Asignación predeterminada aprobada: Administrador y Gestor reciben ambos; Editor recibe solo previsualización; Consulta interna no recibe ninguno.
- La importación no modifica costos sin permiso específico ni publica automáticamente; respeta las versiones editable/publicada. El mapeo no elude validaciones obligatorias. Productos se identifican por SKU único dentro del tenant; si existe, se ofrece actualización y, si no existe, creación. Debe mostrarse el impacto antes de ejecutar. No se establece unicidad global entre empresas.
- Siguen pendientes los errores parciales, duplicados dentro del archivo, variantes, hojas múltiples, concurrencia y permisos para administrar plantillas.

## 6. EP-08 — Auditoría (transversal)

### 6.1 Datos mínimos aprobados

| Campo | Definición |
|---|---|
| Fecha y hora | Instante de la operación. |
| Actor | Identificación inequívoca de quien ejecutó la acción. |
| Acción | Operación realizada. |
| Aplicación/módulo de origen | Módulo o pantalla desde la cual se hizo; validar origen confiable, no confiar exclusivamente en dato enviado por cliente. |
| Tenant afectado | Empresa cuando corresponda; eventos globales pueden no tener tenant. |
| Motivo | Requerido en operaciones que lo exigen. |
| IP | Si está disponible y puede obtenerse de forma confiable. |
| Resultado | Éxito o fallo. |

Se registrarán las operaciones administrativas de plataforma (alta, modificación sensible/aprobación, límites, delegación/revocación, bloqueo, suspensión/reactivación, recuperación de administración y recuperación histórica) y las acciones comerciales relevantes según permisos y reglas de negocio. Registrar estados anterior/nuevo cuando corresponda; conservar referencia segura a documento de sustento. No guardar contraseñas, tokens ni información comercial sensible en auditoría global. La auditoría de plataforma y de tenant deben conservar separación y autorización; eventos globales sin tenant deben poder representarse sin obligar un tenant ficticio.

El permiso funcional de consulta empresarial es `AUDIT_READ`. El Administrador de empresa lo recibe por defecto y puede delegarlo mediante roles autorizados. Las consultas empresariales solo muestran registros del propio tenant. No se permite editar o borrar auditorías; los registros son inmutables. La retención mínima es de cinco años, con una ventana inicial de consulta frecuente de un año configurable y archivado histórico íntegro. La recuperación histórica empresarial requiere aprobación del superadministrador y puede tener cobro; los detalles del mecanismo técnico y del proceso comercial continúan pendientes.

### 6.2 Inmutabilidad, retención y archivado

- Los registros de auditoría son inmutables: no se editan ni eliminan mediante la aplicación.
- Retención mínima cinco años. Un año en línea para consultas frecuentes como período inicial configurable; los períodos anteriores pasan a archivo histórico, manteniendo integridad, inmutabilidad y recuperación. No equivale a autorización para eliminar automáticamente después de cinco años; política posterior pendiente.
- El usuario contempla particionamiento temporal y tablas/almacenamiento histórico. La solución física, frecuencia de archivo, verificación de integridad y consultas se definen por arquitectura.
- Recuperación histórica solicitada por empresa puede tener cobro adicional por costos de recuperación. Las solicitudes requieren aprobación del superadministrador, y auditoría de aprobación y entrega. Procedimiento comercial de cotización, pago/constancia, SLA y alcance exacto de interfaz pendientes; no se incorpora pasarela al MVP.
- Consultas internas de seguridad de la plataforma no sujetas a cobro, sin otorgar acceso a información comercial privada.

## 7. Product Backlog consolidado

Prioridades y secuencia internas de referencia: P0 = seguridad/fundacional; P1 = necesario para cierre del MVP. El refinamiento de una historia no acredita implementación. Los identificadores se conservan del backlog trabajado; las ampliaciones sin ID final se señalan como propuestas vinculadas a la historia principal para evitar colisión.

| ID | Historia | Épica | Prioridad | Estado funcional |
|---|---|---|---|---|
| HU-001 | Autenticarse como superadministrador | EP-02 | P0 | Reglas MFA aprobadas |
| HU-002 | Crear empresa | EP-01 | P0 | Refinada; campos detallados pendientes |
| HU-003 | Consultar y administrar empresas | EP-01 | P0 | Refinada; máscaras y flujos de aprobación pendientes |
| HU-004 | Registrar usuarios y membresías | EP-02 | P0 | Reglas de creación y activación refinadas; otros flujos de identidad pendientes |
| HU-005 | Gestionar roles y permisos por empresa | EP-02 | P0 | Modelo y cuatro plantillas iniciales aprobados; matriz exacta pendiente |
| HU-006 | Acceder al contexto de empresa autorizada | EP-02 | P0 | Aislamiento y efecto inmediato de revocación/desactivación aprobados; mecanismo técnico pendiente |
| HU-007 | Gestionar categorías | EP-03 | P1 | Refinamiento funcional aprobado; ver acta EP03-001 |
| HU-008 | Registrar productos simples | EP-03 | P1 | Refinamiento funcional aprobado; contraste técnico pendiente |
| HU-009 | Consultar/actualizar productos y estados | EP-03 | P1 | Refinamiento funcional aprobado; numerales 11–20 recuperados, contraste técnico pendiente |
| HU-010 | Configurar atributos de productos | EP-03 | P1 | ATTR-D01–D08 aprobadas el 27/11/2026. DOR_READY_WITH_CONDITIONS, implementación por subhito pendiente de autorización. |
| HU-011 | Registrar productos compuestos | EP-04 | P1 | Refinamiento funcional aprobado; contraste técnico pendiente |
| HU-012 | Gestionar composiciones y versiones BOM | EP-04 | P1 | Refinamiento funcional aprobado; contraste técnico pendiente |
| HU-013 | Configurar modalidades de preparación | EP-04 | P1 | Refinamiento funcional aprobado; contraste técnico pendiente |
| HU-014 | Cargar y administrar imágenes | EP-05 | P1 | Parcial |
| HU-015 | Gestionar modelos de vehículos | EP-06 | P1 | Pendiente refinamiento |
| HU-016 | Asociar productos con vehículos compatibles | EP-06 | P1 | Pendiente refinamiento |
| HU-017 | Cargar y previsualizar Excel | EP-07 | P1 | Motor compartido, plantilla/mapeo y permiso de previsualización aprobados; detalles pendientes |
| HU-018 | Validar y confirmar importaciones | EP-07 | P1 | Reglas de confirmación, autorización y no publicación automática aprobadas; detalles pendientes |
| HU-019 | Registrar operaciones de auditoría | EP-08 | P0 | Campos, inmutabilidad, retención y `AUDIT_READ` aprobados; recuperación técnica/comercial pendiente |
| HU-020 | Registrar precios de compra, lista y mayoristas | EP-09 | P1 | Refinamiento funcional aprobado 31/31 y PT-01–05; implementación y contraste definitivo pendientes |
| HU-021 | Gestionar variantes | EP-04 | P1 | Refinamiento funcional aprobado; contraste técnico pendiente |
| HU-022 | Configurar publicación de un producto | EP-10 | P1 | Reglas principales aprobadas |
| HU-022A | Publicar u ocultar productos | EP-10 | P1 | Tres permisos independientes aprobados según OBS-001 |
| HU-022B | Republicar productos | EP-10 | P1 | Republicación requiere `PRODUCT_REPUBLISH` y auditoría |
| HU-023 | Suspender empresa | EP-01 | P0 | Refinada; modalidades diferenciadas |
| HU-023A | Consultar empresa suspendida en solo lectura | EP-01 | P0 | Aprobada para suspensión ordinaria |
| HU-024 | Reactivar empresa | EP-01 | P0 | Refinada; evidencia de pago pendiente |
| HU-025 | Consultar catálogo público de empresa | EP-10 | P1 | Aprobado |
| HU-026 | Buscar y filtrar productos públicos | EP-10 | P1 | Pendiente refinamiento |
| HU-027 | Consultar detalle y variantes publicadas | EP-10 | P1 | Parcial |
| HU-028 | Configurar superadministrador de contingencia | EP-02 | P0 | Aprobada |
| HU-029 | Autenticar superadministradores mediante MFA | EP-02 | P0 | WebAuthn obligatorio para ambos superadministradores; TOTP obligatorio para administradores; opcional para otros usuarios |
| HU-030 | Recibir alertas de seguridad | EP-02 | P0 | Clasificación, destinatarios, umbrales iniciales y canales aprobados; confiabilidad de entrega pendiente de refinamiento |
| HU-031 | Recuperar acceso administrativo de forma segura | EP-02 | P0 | Recuperación ordinaria y excepcional diferenciadas; comprobación documental y pasos exactos pendientes |

Ampliaciones que deben quedar trazadas a HU-003/HU-005/HU-023/HU-024/HU-019: aprobación de cambio de identificación, máximo y reducción de administradores con 24 horas, suspensión grave, consulta administrativa restringida y recuperación de auditoría histórica. Mantener los identificadores existentes; proponer subhistorias solo cuando PO las apruebe y comprobar que no colisionen.

### Orden de épicas para refinamiento

EP-01 Empresas y multi-tenancy (cierre de reglas principales); EP-02 Identidad, seguridad, roles y permisos (continúa abierta tras el refinamiento del 18/11); EP-03 Categorías y productos; EP-04 Variantes y productos compuestos; EP-09 Precios; EP-05 Multimedia; EP-06 Compatibilidad vehicular; EP-10 Publicación y catálogo público; EP-07 Importación Excel; EP-08 Auditoría transversal. Este orden documental no sustituye el orden de tareas técnicas AJ ni compromete fechas de sprints.

## 8. Criterios de aceptación y casos de QA prioritarios

Cada fila es una expectativa funcional a ejecutar; **todos se consideran pendientes de verificación contra la revisión real del backend**. No se afirma que el código ya los cumpla.

| ID | HU / regla | Escenario | Resultado esperado |
|---|---|---|---|
| QA-TEN-01 | HU-002 / RN-TEN-001–003 | Alta con DNI sin RUC y dos emprendimientos del mismo titular; alta de marcas del mismo RUC. | Permitido; tenantId distintos, sin acceso cruzado. |
| QA-TEN-02 | HU-002 | Usuario no autenticado o administrador empresarial intenta crear tenant. | Rechazo; sin cambios. |
| QA-TEN-03 | HU-002 / RN-TEN-004 | Crear o activar sin administrador activo; retirar al último administrador. | Rechazo o mecanismo de recuperación que mantenga invariante; nunca tenant activo sin admin. |
| QA-TEN-04 | HU-005 / RN-TEN-005 | Administrador intenta otorgar permiso que no posee o PLATFORM_SUPER_ADMIN. | Denegado; auditabilidad; sin escalamiento. |
| QA-TEN-05 | HU-005 / RN-TEN-006 | Añadir administrador cuando se alcanzó máximo; altas concurrentes. | Sin exceder el límite efectivo. |
| QA-TEN-06 | HU-003 / RN-TEN-007 | Reducir máximo de 5 a 3 con 5 activos. | Cambio permitido; gracia de 24 h, sin nuevas altas excedentes; revocación según procedimiento pendiente; auditoría y aviso. |
| QA-TEN-07 | HU-003 | Admin modifica campos autorizados; solicita cambiar DNI/RUC/razón social. | Campos permitidos actualizados; datos legales solo tras aprobación; trazabilidad. |
| QA-TEN-08 | HU-003 | Listado de empresas y tentativa de exportación. | Datos mínimos/enmascarados; no exportación de lista MVP. |
| QA-TEN-09 | HU-023 | Suspender sin motivo, OTROS vacío o incumplimiento contractual sin documento. | Rechazo sin cambios. |
| QA-TEN-10 | HU-023/023A | Suspensión ordinaria con sesión ya iniciada. | Admin autorizado lee; toda escritura denegada; usuarios operativos bloqueados; catálogo oculto. |
| QA-TEN-11 | HU-023 | Suspensión grave por motivo no permitido o sin reautenticación. | Denegada; no cambios. |
| QA-TEN-12 | HU-023 | Suspensión grave válida con MFA reciente. | Todos los accesos empresariales bloqueados, incluso admin y sesión previa; auditoría y alerta. |
| QA-TEN-13 | HU-023/024 | Suspender y reactivar tenant con 1.000 productos del ejemplo. | Se conserva cada estado/flag; catálogo neutro suspendido; tras reactivar solo 500 elegibles vuelven. |
| QA-TEN-14 | HU-024 | Reactivar sin admin activo, deuda sin regularizar, motivo inválido o sin reautenticación. | Rechazo; tenant sigue suspendido. |
| QA-TEN-15 | HU-024 | Reactivar tras regularización y admin activo, con motivo y WebAuthn. | Empresa activa; recuperación automática de catálogo; evento auditado. |
| QA-TEN-16 | HU-003 | Intento de eliminar definitivamente empresa. | No existe operación autorizada de borrado; datos conservados. |
| QA-SEC-01 | HU-006 | Autenticado A cambia tenantId por B en lectura/escritura/recursos anidados. | 403 o equivalente sin datos/metadatos; sin modificaciones en B. |
| QA-SEC-02 | HU-006 | Usuario pierde permiso/membresía o se desactiva, pero conserva sesión o JWT vigente. | Backend deniega inmediatamente nuevas operaciones protegidas; no se presupone invalidación automática de JWT autocontenidos. |
| QA-SEC-03 | HU-001/028/029 | Superadministrador intenta acceder solo con contraseña. | Acceso privilegiado denegado hasta completar WebAuthn. |
| QA-SEC-04 | HU-030 | Login exitoso y cambio de contraseña del superadministrador; acceso emergencia. | Evento y alerta según condiciones aprobadas; contenido sin secretos. |
| QA-SEC-05 | HU-031 | Usuario conserva correo y solicita recuperar; luego, escenario excepcional de pérdida de mecanismos normales. | Autoservicio Keycloak en el primer caso; en el excepcional, identidad y relación verificadas, un superadministrador con WebAuthn, motivo, auditoría/alerta y sin suplantación. |
| QA-SEC-06 | RN-SEG-006/007 | Superadministrador llama API privada de productos/costos o intenta suplantar. | Denegado por rol de plataforma; no bypass. |
| QA-PROD-01 | HU-009/021/022 | Intento de publicar registro pendiente/inactivo. | Rechazo. |
| QA-PROD-02 | HU-009/021/022A/B | Inactivar producto publicado, reactivar y volver a publicar. | Flag se apaga, no se recupera al activar; `PRODUCT_REPUBLISH` y auditoría para volver a publicar. |
| QA-PROD-03 | HU-022A/B | Retirar voluntariamente publicación, mantener activo y publicar de nuevo. | Estado sigue activo; `PRODUCT_UNPUBLISH` autoriza retirar y `PRODUCT_REPUBLISH` autoriza republicar; ambas acciones se auditan. |
| QA-PROD-06 | HU-022A/B | Editar un producto que tiene versión pública. | La versión pública no cambia hasta una publicación autorizada; contraste con el mecanismo técnico pendiente. |
| QA-PROD-04 | HU-021/027 | Producto padre no elegible con variante activa/publicada, y viceversa. | Variante oculta; solo ambos elegibles se muestran. |
| QA-PROD-05 | HU-025 | Acceder a catálogo suspendido por listado, detalle, búsqueda o URL de imagen. | No datos de catálogo ni causa; bloqueo conforme a la estrategia aprobada. |
| QA-PRICE-01 | HU-020 | Consultar cantidad 1/4/5/9/10/12 del ejemplo. | Precios 100/100/90/90/80/80, aplicados a todas las unidades. |
| QA-PRICE-02 | HU-021 | Dos variantes con escalones diferentes. | Cada variante calcula con sus propios valores, sin herencia implícita. |
| QA-PRICE-03 | HU-020/025 | Público o usuario sin PRODUCT_COST_READ (nombre propuesto) solicita costo. | Sin exposición directa, por DTO, reporte o snapshot. |
| QA-IMP-01 | HU-017/018 | Excel inválido, datos de otro tenant o cambio que intenta publicar automáticamente. | Validación y aislamiento; ejecución con `IMPORT_EXECUTE`, sin publicación automática ni bypass de `PRODUCT_PUBLISH`. |
| QA-AUD-01 | HU-019 | Operaciones administrativas exitosas y rechazadas. | Eventos con campos mínimos, motivo/resultado y referencias correctas; sin secretos. |
| QA-AUD-02 | HU-019 | Intento de editar/borrar evento; traslado a histórico y recuperación. | Inmutabilidad y conservación por cinco años, recuperación autorizada y auditada. |

## 9. Arquitectura de referencia y contraste con Codex

- Stack vigente: Java 21 + Quarkus, monolito modular, Angular, PostgreSQL con tenant_id, Flyway, OIDC/Keycloak, Identity para RBAC empresarial y Cloudflare R2. Neon es candidato PostgreSQL del MVP; proveedor cloud y costos se evalúan en el chat exclusivo de infraestructura, no son decisiones nuevas de esta línea base.
- Contrato de referencia de endpoints privados: `/api/v1/tenants/{tenantId}/products`. Verificar pertenencia y permisos en backend; no confiar en UI, tenantId del path/body ni token por sí solos.
- Antecedentes de desarrollo mencionados en conversaciones: CODEX-010 (Keycloak/Identity), CODEX-012A (onboarding y aislamiento; reportó 83 pruebas Surefire y 3 Failsafe), CODEX-013D.1/V5 (reportó 87 Surefire y 3 Failsafe en PostgreSQL temporal; no aplicación confirmada a commercecore_dev), CODEX-013D.2 (propuesta de precios). Son antecedentes reportados, no evidencia de la última revisión del repositorio. Las nuevas reglas pueden invalidar comportamientos comprobados en pruebas anteriores.

| Ajuste | Alcance | Trazabilidad principal | Estado |
|---|---|---|---|
| AJ-01 | Empresas, límites, seguridad multiempresa y suspensión | HU-002,003,005,006,023,023A,024,031; CODEX-012A | Prioridad P0; prompt previo debe incorporar nuevas reglas |
| AJ-02 | Precios y escalones | HU-020,021; CODEX-013D.2 | Pendiente contraste |
| AJ-03 | Estados de productos y variantes | HU-009,021 | Pendiente contraste |
| AJ-04 | Publicación, republicación, auditoría | HU-022,A/B,019 | Pendiente contraste |
| AJ-05 | Catálogo público | HU-025–027 | Pendiente contraste |
| AJ-06 | Importación Excel | HU-017,018 | Pendiente contraste |
| AJ-07 | Pantallas y pruebas integradas | Todas | Pendiente contraste |
| Nuevo paquete propuesto (sin ID oficial) | Seguridad de cuentas de plataforma, MFA, alertas y recuperación | HU-028–031, HU-001 | P0, planificar con arquitectura |
| Nuevo paquete propuesto (sin ID oficial) | Auditoría global, archivado/recuperación | HU-019 | Separar política aprobada de implementación a planificar |

## 10. Puntos que deben resolverse antes de implementar detalles no aprobados

1. Modelo de datos de tenant: campos exactos obligatorios, razón social de emprendimientos informales, tipo de documento y validaciones, identificador público único, manejo de cambio de titular/identificación y flujo de aprobación.
2. Límite de administradores: selección de excedentes, notificación, procesamiento de vencimiento de 24 h, concurrencia y contingencia; impedir que un activo quede sin admin. Aclarar si administradores pendientes/invitados consumen cuota. Estas 24 horas corresponden a la gracia de exceso de administradores (RN-TEN-007), no al enlace de activación de HU-004, cuya vigencia aprobada es de seis horas.
3. Suspensión ordinaria: confirmar si exige WebAuthn de nuevo (aprobada explícitamente para grave y reactivación); representar tipos, motivos, documentos, recuperación de deuda y evidencia administrativa. Definir qué sucede con una empresa suspendida sin administrador y cómo recuperarla sin reactivarla indebidamente.
4. Seguridad: detallar confiabilidad de alertas, reautenticación y recuperación excepcional; y diseñar/contrastar cómo backend aplica la revocación inmediatamente sin depender de invalidar JWT autocontenidos. La política base de MFA y los canales generales de alerta se aprobaron en el acta del 18/11.
5. Datos personales: especificar máscaras, acceso a detalle, registro de visualizaciones sensibles y visibilidad de los documentos de soporte; no sustituir autorización por enmascaramiento de UI.
6. Catálogo: taxonomía/estados técnicos exactos, transiciones pendiente de recepción, efecto sobre indicadores de variantes al inactivar padre, producto padre sin variantes elegibles, mecanismo confiable para distinguir primera publicación de republicación (incluidos ciclos de ocultamiento), URLs/caché de imágenes y diseño de tablas públicas separadas y compatibilidad con F conforme a OBS-003.
7. Precios: las reglas funcionales de cardinalidad, moneda, precisión, umbrales y aislamiento por variante están aprobadas en EP09-001. Pendientes diseño y contraste de contratos, publicación, auditoría protegida y preservación de históricos.
8. Importación: errores parciales, duplicados dentro del archivo, variantes, hojas múltiples, concurrencia y permisos para administrar plantillas. Plantillas estándar/personalizadas, mapeo guardable, permisos de preview/execute y no publicación automática ya están aprobados.
9. Auditoría: diseño físico de particiones y archivo, ventana configurable, política una vez superados cinco años, recuperación, tarifas y evidencias, seguridad de datos históricos, procedimiento de solicitud sin acceso comercial del superadministrador. No definir purga automática ni pasarela de pago sin aprobación.
10. Definiciones restantes de cada épica y métricas no funcionales (rendimiento, disponibilidad, capacidad, retención de logs operativos independientes de auditoría, costos y usabilidad).

## 11. Instrucción de contraste para el chat backend

> Actúa como líder de revisión técnica de CommerceCore. Lee este documento como línea base funcional más reciente. Contrasta cada regla aprobada y criterio de aceptación con el estado real del repositorio (código, migraciones Flyway, configuración de Keycloak, contratos API, tests y documentación). No implementes ni modifiques nada en esta primera revisión. Identifica incompatibilidades, omisiones y casos no probados, en especial la distinción entre suspensión ordinaria y grave, administrador inicial, límite y plazo de 24 horas, doble autenticación de superadministrador, ausencia de privilegio comercial, auditoría y publicación global. Indica archivo/clase/migración/test y evidencia verificable; separa IMPLEMENTADO, PARCIAL, NO IMPLEMENTADO, CONTRADICE y NO VERIFICADO. No uses el éxito de una prueba antigua como evidencia de una nueva regla. No conviertas propuestas pendientes en requisitos. Sugiere tareas correctivas ordenadas por impacto y dependencias, preservando IDs anteriores y sin commits, push, migraciones en bases compartidas ni despliegues. Espera aprobación del arquitecto antes de modificar el sistema. Devuelve una matriz por ID de regla/HU, evidencia, brecha, severidad, ajuste propuesto y pruebas necesarias.

## 12. Fuentes de trazabilidad documental

Consolidado de decisiones expresas del usuario del chat de QA/PO, incluyendo aprobación por voz; línea base de visión y backlog del 15/11, refinamientos del 17/11/2026 y [acta funcional del 18/11/2026](CommerceCore_Acta_Refinamiento_2026-11-18.md). Véanse también el [registro de decisiones diferidas](CommerceCore_Backlog_Decisiones_Diferidas.md), CC-ACT-2026-11-17-01, CC-DOC-002-REF-01, CC-PLAN-AJUSTES-001 (AJ-01 v1.1) y Prompts AJ-02 a AJ-07. Cuando una versión anterior no contiene las nuevas reglas, aplicar esta línea base y el acta del 18/11 para el contraste. Los documentos funcionales no reemplazan ADR técnicos ni certifican implementación.

**Próximo paso:** validar la matriz de brechas del backend y continuar el refinamiento de EP-02. Mantener separados aprobación funcional, desarrollo, QA y aceptación final.


> **Actualización CODEX-REF-EP02-002:** La [matriz canónica y acta de las 25 definiciones](CommerceCore_Acta_Refinamiento_EP02_002.md) prevalecen sobre redacciones funcionales anteriores incompatibles. Definiciones 01–24 aprobadas; 25 mantiene principios aprobados y detalle pendiente dentro de HU-030. MFA TOTP es obligatorio para administradores empresariales y opcional para otros usuarios; WebAuthn sigue obligatorio para ambos superadministradores. OBS-001 conserva tres permisos de publicación; OBS-002 exige asignación explícita de costos; DIF-001–005 está resuelto. EP-02 sigue abierta. F conserva cierre técnico histórico, sin aceptación independiente.


### EP-03 — refinamiento funcional aprobado

HU-007, HU-008, HU-009 y HU-010 están refinadas funcionalmente. El [acta EP03-001](CommerceCore_Acta_Refinamiento_EP03_001.md), complementada mediante EP03-002, contiene reglas 01–31, campos de categoría y criterios positivos y negativos para pruebas futuras. La recuperación de los numerales 11–20 y de campos de categoría está resuelta. Las reglas nuevas requieren contraste técnico; los cierres históricos de D/E/F mantienen su alcance. EP-04 es la siguiente épica a refinar, sin autorizar implementación.

**HU-010 · 27/11/2026.** ATTR-D01–D08 precisan almacenamiento tipado relacional y migración conservadora, clases de valores, opciones e historial, resolución de obligatoriedad, protección de productos ACTIVE y API con permisos y versiones separados. Se conserva el contrato vigente de VARIANT. La versión pública corresponde a G. [Reglas aprobadas](CommerceCore_Acta_Refinamiento_EP03_001.md#hu-010--decisiones-aprobadas-el-27112026) · [DoR y plan](plan-ejecucion.md#codex-dor-ep03-003--dictamen-y-gates-de-hu-010).


### EP-04 — refinamiento funcional aprobado

HU-011, HU-012, HU-013 y HU-021 tienen 43/43 definiciones aprobadas funcionalmente. El [acta EP04-001](CommerceCore_Acta_Refinamiento_EP04_001.md) contiene reglas, criterios futuros y contraste técnico. El cierre técnico y la aceptación independiente siguen pendientes. EP-09 es la siguiente épica para refinamiento.

OBS-006–010 quedan resueltas documentalmente en el [registro del acta EP-04](CommerceCore_Acta_Refinamiento_EP04_001.md#registro-de-observaciones-obs-006obs-010--ep04-002): combinación de variantes no archivadas, estados e historial BOM, modalidades de COMPOSITE, referencias de publicaciones vigentes y permisos BOM separados. Las adecuaciones técnicas y la aceptación independiente permanecen pendientes; las reglas aprobadas no modifican permisos efectivos ni migraciones históricas.


### CODEX-REF-EP09-001 — HU-020

EP-09/HU-020: **REFINAMIENTO FUNCIONAL APROBADO, 31/31; PT-01–PT-05 aprobadas**. El [acta canónica](CommerceCore_Acta_Refinamiento_EP09_001.md) conserva matriz RBAC, criterios futuros y contraste de V5–V8. PT-05 sustituye el uso directo automático de tasa anterior por tasa de la fecha de operación y copia histórica solo con autorización. Las evidencias históricas no acreditan las nuevas reglas. Implementación, contraste técnico definitivo, regresión integral y aceptación independiente pendientes; el siguiente incremento técnico requiere Definition of Ready y autorización.

Las decisiones conceptuales posteriores D1–D6 se registran en el [diseño EP09-003](CommerceCore_Diseno_Tecnico_EP09_003.md): V7 sin tipo se preserva sin copia ordinaria a tasas tipadas y el modelo nuevo usa identidad diaria y revisiones inmutables. Diseño físico y contratos siguen en revisión; no se declara implementación ni se autoriza P1.

OBS-EP09-011–019 están aprobadas. OBS-013 actualiza PT-03: nuevas tasas tipadas se normalizan a seis decimales HALF_UP y se informa el valor registrado; V7 histórica conserva hasta ocho decimales sin redondeo. Los detalles y criterios se vinculan al [acta](CommerceCore_Acta_Refinamiento_EP09_001.md) y al [diseño consolidado](CommerceCore_Diseno_Tecnico_EP09_003.md). El ADR y diseño físico esperan revisión final; no se autoriza P1.
