# CommerceCore — Estado de épicas e historias de usuario

Corte documental CODEX-IMPL-P1-001. Identificadores del [backlog consolidado v0.3](CommerceCore_Definiciones_Funcionales_MVP_v0.3.md#7-product-backlog-consolidado). Se contrastaron las actas [EP02](CommerceCore_Acta_Refinamiento_EP02_002.md), [EP03](CommerceCore_Acta_Refinamiento_EP03_001.md), [EP04](CommerceCore_Acta_Refinamiento_EP04_001.md), [EP09](CommerceCore_Acta_Refinamiento_EP09_001.md), el [plan](plan-ejecucion.md), el árbol Java y la [trazabilidad](../security/trazabilidad-refinamiento.md). La matriz registra el alcance funcional vigente de cada HU. **C** indica cobertura completa acreditada para la dimensión indicada, **P** indica cobertura parcial y **—** indica alcance pendiente o sin evidencia suficiente. En implementación, una tabla inicial por sí sola figura como diseño parcial. Las verificaciones históricas parciales acreditan únicamente el flujo y las reglas probadas en su fecha. La aceptación independiente de las 34 HU está pendiente.

| Dimensión | Completa | Parcial | Pendiente o sin evidencia |
|---|---:|---:|---:|
| Refinamiento | 20 | 11 | 3 |
| Diseño | 0 | 32 | 2 |
| Implementación | 0 | 16 | 18 |
| Verificación | 0 | 15 | 19 |
| Aceptación independiente | 0 | 0 | 34 |

Actualización CODEX-IMPL-P1-003. El cierre técnico de P1.2 y QA-P1-001 fue confirmado. El alta y la corrección internas de tasas aportan evidencia focalizada a HU-019 y HU-020. Ambas conservan cobertura parcial y el total de 10 épicas y 34 historias mantiene los conteos anteriores. [Contrato y evidencia P1.3](CommerceCore_Diseno_Tecnico_EP09_003.md#p13--contrato-interno-de-tasas-tipadas).

Actualización CODEX-QA-P1-004-B. El dictamen condicionado de P1.4 añade evidencia en candidata para HU-002, HU-019 y HU-020. Sus estados parciales y aceptación pendiente se conservan. P2–P5 pospuestos. HU-007–010 y HU-011–013/HU-021 tienen refinamiento funcional aprobado. HU-007 es la primera candidata a un hito de desarrollo autorizado. [Evidencia y dependencias](CommerceCore_QA_P1_4_Verificacion_Independiente.md#preparación-acotada-para-ep-03-y-ep-04).

Actualización CODEX-IMPL-DB-003. PROM-D01 acepta el cierre técnico P1.1–P1.4. V1–V6 ocupa la ubicación activa del repositorio. HU-002, HU-019 y HU-020 conservan su cobertura funcional parcial y sus respectivos pendientes. **HU-007 · Gestión de categorías** es la siguiente prioridad, sujeta a un gate de implementación. [Plan](plan-ejecucion.md#codex-impl-db-003--aprobación-de-entrada--25112026).

| Épica | Área | HU |
|---|---|---:|
| EP-01 | Empresas y multi-tenancy | 5 |
| EP-02 | Identidad, seguridad, roles y permisos | 8 |
| EP-03 | Categorías y productos | 4 |
| EP-04 | Variantes y productos compuestos | 4 |
| EP-05 | Multimedia | 1 |
| EP-06 | Compatibilidad vehicular | 2 |
| EP-07 | Importación Excel | 2 |
| EP-08 | Auditoría transversal | 1 |
| EP-09 | Precios | 1 |
| EP-10 | Publicación y catálogo público | 6 |

| ID | Épica | Historia | Refin. | Diseño | Impl. | Verif. | Evidencia | Brecha | Dependencia y próximo hito | Aceptación |
|---|---|---|:---:|:---:|:---:|:---:|---|---|---|---|
| HU-001 | EP-02 | Autenticarse como superadministrador | C | P | P | P | OIDC y rol de plataforma en PlatformAuthorizationPolicyTest y OidcPlatformAuthorizationTest | Acreditar el flujo de autenticación y WebAuthn obligatorio en el entorno objetivo, incluida reautenticación | HU-028/029 · QA Identity | Pendiente |
| HU-002 | EP-01 | Crear empresa | P | P | P | P | F.1.1 y SprintOnePackagedIT sobre la línea histórica. P1.2 R1 acredita en candidata alta 201, settings, roles/membresía y rollback real de Audit | QA-P1-001 resuelta. Casos restantes de HU-002 y activación coordinada conservan su alcance. | QA-P1-002 y ADR-018 · verificar restantes criterios | Pendiente |
| HU-003 | EP-01 | Consultar y administrar empresas | P | P | P | P | TenantJpaEntity, PanacheTenantRepository y TenantPersistenceTest | Persistencia y estados base disponibles. Faltan máscaras, aprobación de cambios y flujos de suspensión | H/EP-01 · diseño y QA administrativo | Pendiente |
| HU-004 | EP-02 | Registrar usuarios y membresías | C | P | P | P | AccountProvisioningResource, MembershipResource y MembershipAdministrationPersistenceTest | Validar activación, enlace y reenvío, alcance del administrador y ciclo de estado completo | EP02-002 · Identity e I | Pendiente |
| HU-005 | EP-02 | Gestionar roles y permisos empresariales | C | P | P | P | TenantRolesResource, JdbcTenantRoleStore, V4 y RbacV4IntegrityTest | Completar catálogo y provisión de plantillas, delegación y recuperación excepcional | PT-04 / I · aprovisionamiento | Pendiente |
| HU-006 | EP-02 | Acceder al contexto de empresa | C | P | P | P | TenantAuthorizationPersistenceTest y QA de aislamiento E/F | Coordinar la revocación y suspensión concurrentes hasta COMMIT | H/I · gates transversales | Pendiente |
| HU-007 | EP-03 | Gestionar categorías | C | P | P | P | Alcance administrativo verificado con V7, HTTP/OIDC, Audit y regresión Java 21. [Evidencia](plan-ejecucion.md#codex-impl-ep03-001--entrega-administrativa-hu-007) | Proyección pública independiente y aprovisionamiento empresarial fuera del incremento | G · definición 05; EP-04 · herencia de variantes | Pendiente |
| HU-008 | EP-03 | Registrar productos simples | C | P | P | P | Alcance administrativo verificado con V8, HTTP/OpenAPI, Audit y JAR en Java 21. [Evidencia](plan-ejecucion.md#codex-impl-ep03-002--entrega-administrativa-hu-008) | Código de barras, dependencias de Multimedia y atributos, y proyección pública conservan su alcance | G, HU-010 y DIF-008 | Pendiente |
| HU-009 | EP-03 | Consultar y actualizar productos y estados | C | P | P | P | ProductResource, V9/V10 y E.1–E.4.2 | Faltan contraste de búsqueda, paginación, visibilidad por sección y comparación de versiones | EP03-002/G · QA de consultas | Pendiente |
| HU-010 | EP-03 | Configurar atributos de productos | C | P | P | P | HU-010.1 con cierre técnico aceptado; HU-010.2 R2 verificada técnicamente en candidata aislada con QA independiente FAVORABLE. [Corte y evidencia](plan-ejecucion.md#codex-impl-ep03-003-r2--verificación-técnica) | HU-010.3 con diseño condicionado y ejecución pendiente de autorización; aceptación funcional, datos/mapeos, regresión integral y entrada en servicio pendientes | G/H/I y HU-021 · [diseño .3](plan-ejecucion.md#codex-design-ep03-004--preflight-y-diseño-de-hu-0103) · [CA01–16](../security/trazabilidad-refinamiento.md#hu-0103--cobertura-prevista-y-gates) | Pendiente |
| HU-011 | EP-04 | Registrar productos compuestos | C | P | — | — | STRUCTURE_TYPE en V1/V8 y acta EP04-001 | Estructura no acredita el flujo de compuesto ni activación integral | BOM y HU-013 · diseño EP-04 | Pendiente |
| HU-012 | EP-04 | Gestionar composiciones y versiones BOM | C | P | — | — | product_bom y product_bom_item, V1/V3 | Estados y preservación histórica OBS-007/009, permisos OBS-010 y ciclo de versiones | EP04-002/G · diseño BOM | Pendiente |
| HU-013 | EP-04 | Configurar modalidades de preparación | C | P | — | — | fulfillment_mode en V1 y OBS-008 | Falta regularización de STANDARD en compuestos y gate de activación | HU-011/012 · diseño de modalidades | Pendiente |
| HU-014 | EP-05 | Cargar y administrar imágenes | P | P | — | — | product_image V1/V3 y política READY/checksum | Pendiente flujo R2, permisos, carga segura, publicación y QA | EP-05 y G · refinamiento | Pendiente |
| HU-015 | EP-06 | Gestionar modelos de vehículos | — | P | — | — | vehicle_make, vehicle_model y claves V1 | Faltan refinamiento, casos de uso y API | EP-06 · refinamiento | Pendiente |
| HU-016 | EP-06 | Asociar productos y vehículos | — | P | — | — | product_vehicle_compatibility y checks V1 | Faltan reglas de compatibilidad, flujos y QA | HU-015 y G · refinamiento | Pendiente |
| HU-017 | EP-07 | Cargar y previsualizar Excel | P | P | — | — | import_job/import_job_item y acta 18/11 | Pendientes plantillas/permiso operativo, mapeo y decisiones de archivos/variantes | EP-07/HU-018 · diseño | Pendiente |
| HU-018 | EP-07 | Validar y confirmar importaciones | P | P | — | — | Estados V3 y acta 18/11 | Pendientes errores parciales, concurrencia, validación y aplicación sin publicación | HU-017/HU-020 · diseño | Pendiente |
| HU-019 | EP-08 | Registrar operaciones de auditoría | P | P | P | P | P1.1 acredita guardas SQL. P1.2/R1 acredita escritura JTA, contexto y rollback. P1.3 incorpora eventos de alta y corrección de tasas tipadas con el mismo escritor | Consulta, retención, archivo, recuperación, importación histórica y auditoría de rechazos pendientes | P1.4 y EP-08 · QA y gates de Audit | Pendiente |
| HU-020 | EP-09 | Registrar precios de compra, lista y mayoristas | C | P | P | P | Evidencia A–D y P1.1. P1.3 incorpora alta tipada y corrección versionada con CAS, autorización de tenant y Audit en candidata | REST, consulta, copia y aviso pendientes de P2. Conversión tipada y retiro de `onOrBefore` en P3. PT-05 completo pendiente | P1.4/P2–P5 y G/H/I · gates independientes | Pendiente |
| HU-021 | EP-04 | Gestionar variantes | C | P | P | P | V8, ProductResource y pruebas D/E/F | Contrastar EP04 completo e índice de combinación no archivada de OBS-006 | EP04-002/G · adecuación | Pendiente |
| HU-022 | EP-10 | Configurar publicación de un producto | C | P | P | P | V10, ProductPublicationChange y evidencia F.5 | Configuración publicada independiente y elegibilidad pública en G | G · diseño de proyección | Pendiente |
| HU-022A | EP-10 | Publicar u ocultar productos | C | P | P | P | ProductResource, PRODUCT_PUBLISH/UNPUBLISH y evidencia F.3–F.4.2 | Operaciones administrativas verificadas históricamente. Exposición y retiro efectivos públicos en G | OBS-001/003 y G | Pendiente |
| HU-022B | EP-10 | Republicar productos | C | P | P | P | PRODUCT_REPUBLISH V13 y matriz HTTP F.4.1 | F acredita operación administrativa. Sustitución de evidencia pública requiere G | OBS-003 y G | Pendiente |
| HU-023 | EP-01 | Suspender empresa | P | P | — | — | tenant.status y lectura TenantStatusQueryService | Falta flujo de suspensión, motivos, evidencia y coordinación de autorización | H · diseño e implementación | Pendiente |
| HU-023A | EP-01 | Consultar empresa suspendida en solo lectura | C | P | — | — | DF-015/024/025 y trazabilidad H | Falta modo de lectura, auditoría y controles por modalidad | H y HU-023 · diseño | Pendiente |
| HU-024 | EP-01 | Reactivar empresa | P | P | — | — | DF-024/025 y trazabilidad H | Pendientes evidencia de pago, autorización y recuperación efectiva de catálogo | H/G · refinamiento residual | Pendiente |
| HU-025 | EP-10 | Consultar catálogo público por empresa | C | P | — | — | DF-008/009/021/022/023, OBS-003 y F.5 | No se acredita proyección publicada ni endpoint público con aislamiento | G · implementación separada | Pendiente |
| HU-026 | EP-10 | Buscar y filtrar productos públicos | — | — | — | — | Backlog v0.3, HU-026 | Faltan filtros, contrato y pruebas | G/HU-025 · refinamiento | Pendiente |
| HU-027 | EP-10 | Consultar detalle y variantes publicadas | P | P | — | — | V8/F administrativo y OBS-003 | Datos de variantes publicados y visibilidad real pendientes | G/HU-021 · diseño público | Pendiente |
| HU-028 | EP-02 | Configurar superadministrador de contingencia | C | P | P | — | PlatformAdministratorsResource y acta EP02-002 | Faltan evidencias operativas de emergencia, custodia, acceso independiente y WebAuthn | HU-029/030 · QA Identity | Pendiente |
| HU-029 | EP-02 | Autenticar superadministradores mediante MFA | C | P | — | — | Acta EP02-002, definiciones 16–20 | Acreditar WebAuthn de plataforma y TOTP obligatorio empresarial según acta posterior | Identity/Keycloak · diseño y QA | Pendiente |
| HU-030 | EP-02 | Recibir alertas de seguridad | P | — | — | — | Acta EP02-002, definiciones 21–25 | Diseño de entrega, persistencia y fiabilidad de definición 25 pendiente | Audit y EP-02 · refinamiento | Pendiente |
| HU-031 | EP-02 | Recuperar acceso administrativo de forma segura | P | P | — | — | Acta EP02-002, recuperación ordinaria y excepcional | Falta acreditar verificación, reautenticación, auditoría y recuperación efectiva | Identity/Audit · diseño | Pendiente |
