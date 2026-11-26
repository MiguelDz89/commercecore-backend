# CommerceCore — Acta de refinamiento funcional

**Fecha:** 18/11/2026  
**Ámbito:** EP-02, EP-03, EP-07, EP-08 y EP-10  
**Estado:** decisiones funcionales aprobadas en esta acta, con pendientes de detalle señalados expresamente. Esta acta no declara implementación ni aceptación técnica. EP-02 permanece abierta.

## Fuentes y precedencia

Esta acta registra las decisiones expresas de refinamiento del 18/11/2026. Actualiza el consolidado [CommerceCore_Definiciones_Funcionales_MVP_v0.3.md](CommerceCore_Definiciones_Funcionales_MVP_v0.3.md) cuando había redacciones incompatibles. Las historias mantienen sus identificadores oficiales HU. No se asignan nuevos IDs DF donde existe una colisión de numeración.

## Decisiones aprobadas

| Épica / historia | Decisión aprobada | Estado y límite |
|---|---|---|
| EP-02 / HU-005 | Modelo empresarial `Usuario → Roles → Permisos`. CommerceCore define permisos técnicos; cada empresa crea roles personalizados combinando permisos autorizados. El usuario puede tener varios roles dentro del tenant. Roles y asignaciones son tenant-scoped. Solo usuarios con autorización específica administran/asignan roles y no delegan privilegios superiores a los autorizados. Superadministración de plataforma permanece separada. | Aprobado funcionalmente. Matriz técnica por rol y permisos para administrar roles pendiente. |
| EP-02 / HU-005 | Plantillas iniciales: Administrador de empresa, Gestor de catálogo, Editor de catálogo y Consulta interna. Son plantillas combinables/personalizables. Administrador gestiona usuarios, roles y operaciones autorizadas; Gestor gestiona catálogo y puede publicar; Editor crea/edita sin facultad de publicar por editar; Consulta interna realiza lecturas autorizadas. | Aprobadas como responsabilidades. La matriz exacta no está aprobada y no se deben inferir grants. |
| EP-02 / HU-006 | Revocación de permisos/membresía efectiva inmediatamente en autorización backend; JWT vigente o sesión abierta no evaden revocación. Cambiar permisos de un rol afecta a sus usuarios y se audita. Desactivar usuario impide nuevas operaciones protegidas e ingresos. | Requisito funcional aprobado. No prescribe invalidación de sesiones Keycloak; la solución debe funcionar aun con JWT autocontenidos. |
| EP-02 / HU-006 | No se exige polling continuo de Angular. Notificación/cierre proactivo mediante WebSocket/SSE queda diferido. | Diferido; no parte del MVP actual. |
| EP-02 / HU-004 | El administrador crea usuarios dentro de su empresa; se acepta cualquier correo válido, sin dominio corporativo. Enlace de activación temporal por 6 horas, un solo uso. Nueva emisión invalida enlace anterior. Emisiones, reenvíos y activaciones relevantes se auditan. Borrado desde la aplicación es lógico. | Aprobado funcionalmente. |
| EP-02 / HU-031 | Recuperación ordinaria: autoservicio Keycloak si conserva correo, sin superadministrador. Excepcional: identidad y relación con la empresa verificadas; motivo, reautenticación WebAuthn del superadministrador, auditoría y alerta. Basta un superadministrador. No suplantar ni revelar contraseña. | Reglas aprobadas. Verificación documental y procedimiento exacto pendientes. |
| EP-02 / HU-029 | WebAuthn + contraseña obligatorios para superadministrador operativo y de emergencia. MFA opcional para administradores y demás usuarios empresariales durante MVP. Keycloak gestiona autenticación. | Aprobado. TOTP es recomendación inicial para empresas, pero el método exacto requiere confirmación expresa. MFA empresarial obligatorio en futuras versiones es evaluación, no compromiso. |
| EP-02 / HU-030 | Separar eventos de plataforma y de empresa, con aislamiento tenant. Informativos en bandeja interna. Críticos por correo; Telegram opcional. Auditoría independiente del envío. No incluir secretos, contraseñas ni tokens. | Canales generales aprobados. Clasificación, destinatarios y umbrales iniciales fueron aprobados posteriormente; ver acta EP02-002. |
| EP-03 / HU-009, EP-04 / HU-021, EP-10 / HU-022A/B | Permisos funcionales de producto: `PRODUCT_READ`, `PRODUCT_CREATE`, `PRODUCT_UPDATE`, `PRODUCT_DELETE` (lógico). `PRODUCT_READ` cubre listado, búsqueda y detalle administrativo; costos separados. Categorías/atributos disponen de permisos separados de consulta, creación, edición y eliminación lógica, sin nombres técnicos definitivos. | Aprobado funcionalmente; nombres técnicos de categorías/atributos pendientes. |
| EP-10 / HU-022A/B | OBS-001 conserva tres permisos separados: `PRODUCT_PUBLISH`, `PRODUCT_UNPUBLISH` y `PRODUCT_REPUBLISH`. OBS-003 aprueba tablas públicas independientes para G; edición administrativa no modifica la versión pública. | Aprobado; diseño detallado e implementación de G pendientes. |
| EP-09 / HU-020 | `PRODUCT_COST_READ` y `PRODUCT_COST_UPDATE` son permisos distintos. Administrador de empresa los recibe por defecto según la propuesta aprobada; otros usuarios solo por delegación autorizada. Lectura no permite escritura. Costos y márgenes son restringidos y no se exponen en APIs a no autorizados. | Aprobado funcionalmente. Contrastar el grant por defecto con el RBAC implementado y matriz exacta, sin inferir asignaciones adicionales. |
| EP-08 / HU-019 | `AUDIT_READ` permite consulta empresarial de auditoría propia; Administrador lo recibe por defecto y puede delegar por rol autorizado. Registros inmutables, sin edición/borrado; retención mínima 5 años y ventana inicial de consulta frecuente de 1 año configurable; archivo histórico íntegro. Recuperación histórica empresarial requiere aprobación de superadministrador y puede cobrarse. | Política funcional aprobada. Mecanismo y proceso de recuperación técnica/comercial pendientes. |
| EP-07 / HU-017/018 | Motor de importación compartido, plantilla estándar y plantillas personalizadas por tenant; mapeo sencillo configurable, guardable/reutilizable; validar obligatorios/reglas y aislar empresas. `IMPORT_PREVIEW` para carga/validación/previsualización; `IMPORT_EXECUTE` para confirmar/ejecutar. Administrador y Gestor: ambos; Editor: solo preview; Consulta: ninguno. No modificar costos sin permiso, no publicar, no evadir validaciones. SKU es único dentro del tenant: existente ofrece actualización, nuevo ofrece creación. Mostrar impacto. | Aprobado funcionalmente. Sin unicidad global SKU. Errores parciales, duplicados en archivo, variantes, múltiples hojas, concurrencia y administración de plantillas pendientes. |
| Fuera del MVP; sin épica/HU asignada | Compras e inventario físico quedan fuera del MVP. Para fase futura: permisos independientes de lectura/ajuste de stock y de consultar/registrar/aprobar compras; una persona puede registrar y aprobar si tiene ambos permisos. Compras bajo umbral requieren 1 aprobación; sobre umbral configurable por empresa, 2 aprobadores distintos. Creador puede ser uno si está autorizado. Auditar todas las aprobaciones. | Requisitos funcionales futuros aprobados en principio; no crear épica/HU/IDs sin aprobación PO. |

## Decisiones diferidas y pendientes

### Resolución aprobada OBS-001–OBS-005

| ID | Historia | Resolución | Estado |
|---|---|---|---|
| OBS-001 | HU-005, HU-022A/B | `PRODUCT_PUBLISH` primera publicación, `PRODUCT_UNPUBLISH` retirada y `PRODUCT_REPUBLISH` republicación. Asignación independiente, de uno, dos o tres permisos. Estado requiere permiso separado; se conserva V13. La unificación anterior queda sustituida. | Aprobada; aprovisionamiento en I pendiente. |
| OBS-002 | HU-005, HU-020 | Plantilla Administrador incluye `PRODUCT_COST_READ` y `PRODUCT_COST_UPDATE` por asignación explícita RBAC; TENANT_ADMIN no concede costos implícitamente. Backend verifica permisos y lectura no concede escritura. | Aprobada; asignaciones efectivas sin cambios. |
| OBS-003 | HU-009, HU-017/018, HU-021, HU-022A/B y HU-025–027 | Tablas independientes públicas y administrativas para G; publicación explícita copia solo datos públicos autorizados, sin costos/márgenes/datos privados. Retirada impide exposición; API pública consulta representación publicada y aplica visibilidad. Excel no publica. | Arquitectura aprobada; diseño detallado e implementación pendientes. |
| OBS-004 | HU-005, HU-006, HU-029 y HU-017/018 | EP épica, HU historia, RN regla, DF decisión funcional, DIF decisión diferida, OBS observación, ADR decisión arquitectónica, QA verificación y AJ ajuste técnico. DIF-001–005 normalizan diferidos; se conservan DF-001 de precios y DF-042. | Resuelta documentalmente. |
| OBS-005 | Documentación transversal | Una única referencia al acta y al consolidado en el maestro. | Resuelta documentalmente. |

G debe diseñar persistencia/versionado e historia, consistencia transaccional, productos, variantes, atributos e imágenes, actualización de precios, aislamiento, caché, concurrencia y compatibilidad con F. La visibilidad depende de H y las concesiones de I. El valor igual al umbral requiere dos aprobadores distintos según la definición posterior de compras. EP-02 permanece abierta y F no tiene aceptación independiente.

El [registro de decisiones diferidas](CommerceCore_Backlog_Decisiones_Diferidas.md) mantiene por separado los diferidos post-MVP, las decisiones de detalle abiertas y las colisiones de identificadores. En particular siguen pendientes: matriz técnica completa de permisos/roles y administración; confirmación TOTP; proceso documental de recuperación excepcional; catálogo/umbrales/destinatarios de alertas; y aprovisionamiento explícito de los permisos independientes de publicación.

## Contradicciones resueltas y diferencias que requieren contraste técnico

1. **Activación:** seis horas reemplaza cualquier duración anterior asociada a activación. Las 24 horas de RN-TEN-007 corresponden exclusivamente a gracia para administradores excedentes y no cambian.
2. **Publicación:** OBS-001 sustituye la unificación anterior bajo `PRODUCT_PUBLISH`; se conservan los tres permisos independientes y V13.
3. **Roles:** las cuatro plantillas iniciales aprobadas no implican una matriz técnica completa ni corresponden automáticamente a los perfiles técnicos históricos `TENANT_ADMIN`, `CATALOG_MANAGER`, `PUBLICATION_MANAGER` u otros. El mapeo debe acordarse sin permisos implícitos.
4. **Costos:** OBS-002 aclara que la plantilla Administrador incluye ambos permisos de costo mediante asignación RBAC explícita; `TENANT_ADMIN` no concede costos implícitamente.
5. **Alertas:** la separación y los canales generales ahora están aprobados; eso no cierra umbrales, eventos completos, destinatarios ni automatizaciones.
6. **Numeración de diferidas:** OBS-004 establece DIF-001–005, conservando DF-001 de precios y DF-042 de presentación como referencias históricas.

## Matriz posterior de contraste con backend

Esta matriz define qué deberá verificarse en una revisión técnica posterior. No afirma que una funcionalidad esté implementada o ausente salvo donde se identifica una evidencia documental concreta.

| Regla funcional | Evidencia/referencia técnica disponible en el repositorio | Contraste pendiente |
|---|---|---|
| Tres permisos de publicación | V13 y F.1.4 registran los tres permisos por acción. | Mantener asignaciones independientes y verificar su aprovisionamiento en I. |
| Versiones editable y publicada separadas | F documenta indicadores y versión optimista. OBS-003 aprueba tablas independientes para G. | Diseñar persistencia, historia, transacción y compatibilidad con F; no se declara implementado. |
| Costo de lectura/escritura por defecto al Administrador de empresa | CC-REF-MASTER-2026-11-17 §10 indica que TENANT_ADMIN no debe recibir acceso automático a costos; el acta funcional más reciente aprueba ambos permisos por defecto para Administrador. | Determinar si existe perfil funcional/técnico equivalente, sus grants efectivos y el comportamiento de API; elevar resolución sin asignar permisos automáticamente. |
| Plantillas empresariales y roles personalizados | La documentación técnica registra nombres como `TENANT_ADMIN`, `CATALOG_MANAGER` y `PUBLICATION_MANAGER`; no hay matriz funcional completa aprobada. | Mapear las cuatro plantillas a capacidades existentes y verificar administración tenant-scoped y no escalamiento. |
| Revocación y desactivación inmediata | Evidencias QA-E-001/F incluyen revalidación de permisos alrededor del bloqueo en ciertos flujos y revocación durante espera; no acreditan por sí solas todos los casos de rol/membresía/desactivación. | Verificar consulta de autorización en todas las operaciones protegidas y nuevos ingresos, inclusive con JWT vigente; documentar carreras y coordinación H/I. |
| Activación por enlace de seis horas, recuperación y alertas | La presente acta fija HU-004, HU-031, HU-029 y HU-030; las evidencias técnicas anteriores no se reutilizan como prueba de estas decisiones. | Revisar implementación, Keycloak y pruebas focalizadas contra cada regla aprobada; no repetir análisis genérico de seguridad. |
| Permisos y reglas de importación | La sesión define `IMPORT_PREVIEW`/`IMPORT_EXECUTE`, plantillas y no publicación automática; el contraste técnico de AJ-06 está pendiente. | Revisar permisos, costos, SKU tenant-scoped, impacto previo y ausencia de publicación automática. |
| Consulta empresarial de auditoría | La sesión determina `AUDIT_READ`, retención e inmutabilidad; recuperación histórica conserva dependencias técnicas/comerciales abiertas. | Verificar aislamiento de consultas y estados de implementación sin asumir mecanismo de archivo/recuperación. |

## Matriz de estado

| Estado | Decisiones / historias |
|---|---|
| Aprobado funcionalmente | HU-004 (activación 6h), HU-005 (modelo y plantillas), HU-006 (revocación efectiva), HU-029 (MFA), HU-030 (separación/canales generales), HU-031 (dos escenarios), HU-017/018 (marco de importación), HU-019 (`AUDIT_READ` y retención), HU-020 (permisos de costos), HU-007/HU-010 (separación funcional de permisos, sin nombres), HU-009/HU-021/HU-022A/B (permisos de producto y publicación común). |
| Pendiente de refinamiento/confirmación | Matriz detallada de roles y permisos; TOTP; verificación documental HU-031; detalle HU-030; nombres técnicos de permisos de categorías/atributos; procesos de recuperación de auditoría, importación y publicación/versiones en sus aspectos técnicos. |
| Diferido / fuera del MVP | Notificación/cierre de sesión en tiempo real; dispositivos físicos FIDO2; modo presentación; funciones avanzadas Excel; compras e inventario físico, sin nueva épica/HU asignada. |

## Próximas decisiones del PO

- Ratificar la matriz de permisos por plantilla y quién administra/otorga cada permiso técnico.
- Diseñar la aplicación del TOTP obligatorio para administradores empresariales según definición 16.
- Cerrar los pasos de verificación documental y recuperación excepcional de HU-031.
- Cerrar eventos, umbrales, destinatarios y tratamiento de alertas HU-030.
- Refinar el aprovisionamiento RBAC explícito de la plantilla Administrador y los tres permisos de publicación en I.
- Aplicar la nomenclatura DIF-001–005 y conservar las referencias históricas DF-001 y DF-042.

**EP-02 continúa abierta.** La aprobación funcional aquí documentada no significa que el backend o frontend implemente estas reglas ni constituye aceptación QA.


> **Actualización CODEX-REF-EP02-002:** La [matriz canónica y acta de las 25 definiciones](CommerceCore_Acta_Refinamiento_EP02_002.md) prevalecen sobre redacciones funcionales anteriores incompatibles. Definiciones 01–24 aprobadas; 25 mantiene principios aprobados y detalle pendiente dentro de HU-030. MFA TOTP es obligatorio para administradores empresariales y opcional para otros usuarios; WebAuthn sigue obligatorio para ambos superadministradores. OBS-001 conserva tres permisos de publicación; OBS-002 exige asignación explícita de costos; DIF-001–005 está resuelto. EP-02 sigue abierta. F conserva cierre técnico histórico, sin aceptación independiente.
