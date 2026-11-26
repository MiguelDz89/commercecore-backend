# CODEX-DESIGN-DB-002 — Propuesta de línea base PostgreSQL y Flyway

> **Implementación candidata P1.1.** El Líder Técnico aprobó seis migraciones y autorizó su verificación en infraestructura temporal. El [registro P1.1](CommerceCore_P1_1_Linea_Base_Verificacion.md) identifica las ubicaciones aisladas, la copia histórica y las diferencias verificadas. La promoción al runtime y el traslado de bases persistentes requieren autorización posterior. Los párrafos siguientes conservan el corte histórico DB-002.

**Corte 24/11/2026.** D1–D6, OBS-EP09-011–025 y R1-01–07 son decisiones de entrada. Flyway A es la dirección aprobada para instalaciones nuevas y sustituye la dirección aditiva de EP09-003. La alternativa B de ADR-019 sigue siendo el modelo de tasas tipadas con revisiones. Son decisiones distintas. La secuencia, los controles físicos y el procedimiento de corte quedan propuestos. La reconstrucción y P1 requieren autorización expresa.

El Líder Técnico indica que V1–V13 solo se ejecutaron localmente y que no hay versión liberada ni datos comerciales de un MVP publicado. El análisis corresponde al árbol de trabajo en `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`, incluidos V11–V13 locales. La declaración de alcance no reemplaza el inventario ni la conservación de bases locales. No hubo inspección de instancias de PostgreSQL.

## E1 — Modelo relacional consolidado

La matriz reconstruye el resultado estático de V1–V13. Los nombres de tablas, columnas, restricciones, índices y acciones referenciales de los scripts son la referencia de equivalencia. La propuesta conserva esas garantías, incluidos defaults usados por JDBC, salvo las diferencias identificadas abajo. Las relaciones de negocio de los hijos se resuelven por tenant cuando la FK es compuesta y los servicios deben autorizar y filtrar conforme a ADR-017. V1–V13 no habilitan RLS.

| Tablas definitivas en la propuesta | Columnas vigentes, claves, restricciones e índices principales | Consumidor / responsabilidad |
|---|---|---|
| `tenant`, `tenant_feature` | Tenant UUID, slug único validado, nombres, moneda PEN por defecto, estado, instantes y zona V3 no blanca. Capability con PK tenant/código y `enabled`. El fraccionamiento empresarial ya no está en `tenant`. | `TenantJpaEntity`, `PanacheTenantRepository`, `TenantCommercialSettingsQuery`; feature conservada, consumidor Java directo sin confirmar. |
| `user_account`, `tenant_membership` | Cuenta UUID, issuer/subject obligatorios y únicos como par, correo y nombre opcionales, estado e instantes. Membresía UUID, tenant/usuario únicos, clave alterna tenant/ID, estado e instante. Índices usuario/estado y tenant/estado. | `JdbcLocalAccountStore`, `JdbcMembershipStore`, `JdbcIdentityOnboardingStore`; G/H/I conservan su alcance. |
| `permission`, `app_role`, `role_permission`, `membership_role` | Permiso global por código/descripción. Rol UUID, tenant/código y tenant/ID únicos, nombre/descripción e instante, código no blanco y reservado. Tablas de enlaces con PK y FK compuestas tenant, cascadas actuales de enlaces, catálogo con FK de código. V4 protege exactamente el rol canónico y serializa cambios. | `JdbcTenantRoleStore`, `JdbcTenantPermissionLookup`, `JdbcIdentityOnboardingStore`; aprovisionamiento empresarial en I. |
| `tenant_catalog_settings` | PK/FK tenant, fraccionamiento, cuatro límites positivos con default 100, modo presentación false, versión, instantes y actualizador opcional. | `JdbcCatalogSettingsStore`, `CatalogSettingsService`, `TenantOnboardingService`; conservar persistencia en la misma transacción de alta. |
| `category` | UUID, FK tenant y padre compuesto, código único por tenant, índice padre, texto, estados ACTIVE/INACTIVE e instantes. No padre propio ni código/nombre blanco. | `JdbcCategoryStore`, `CategoryAdministrationService` y bloqueo Catalog. SQL no garantiza todas las reglas de jerarquía. |
| `product`, `product_price_tier` | Producto UUID con llave tenant/ID, categoría y padre compuestos, SKU normalizado generado y único por tenant, texto/SEO/slug e índices por estado/categoría, nombre y slug parcial. Tipo y modalidad, unidad y fraccionamiento, estado V9, publicación V10, versión, actores e instantes. Conservar combinación de variante única con el predicado V8, restricciones `sellable` y padre VARIABLE. Precio, bandera de configuración, costo y seis campos de evidencia V7. Escalón UUID, umbral `NUMERIC(18,3)` único por producto/tenant, precio `NUMERIC(18,2)`, instantes y ambas FK V5/V8. | `JdbcProductStore`, `JdbcProductPriceStore`, `ProductAdministrationService`, `ProductPriceAdministrationService`, casos de uso E/F. Cambios funcionales posteriores sobre variantes/BOM no se adelantan. |
| `attribute_definition`, `product_attribute_value` | Definición UUID con categoría opcional, tipo, obligatoriedad y opciones JSONB. Índices únicos parciales por alcance global/categoría dentro de empresa. Valor JSONB con PK y FK tenant/producto/atributo, cascada actual desde producto. | Estructuras V1/V3 de Catalog. Preservar aunque no se identificó un consumidor de escritura Java específico en este corte. |
| `product_bom`, `product_bom_item` | Cabecera UUID, producto/versión positiva únicos y único activo parcial, estados DRAFT/ACTIVE/RETIRED, `created_at` y `created_by` V3. Ítem UUID con FK tenant/BOM y componente tenant/producto, cantidad positiva, unidad no blanca y componente único por BOM. Conservar FK/cascada V1 como paridad actual. | Assembly/Catalog. Diferencias funcionales de EP04 y protección de referencias públicas requieren su propio hito, incluido el riesgo de pérdida por cascada. |
| `product_image` | Metadatos R2, FK compuesta producto, clave de almacenamiento única, checks de estado, metadata READY, checksum y actor V3, índice por producto/orden e imagen principal READY única parcial. | Media. No se acreditó consumidor Java directo de esta tabla. |
| `vehicle_make`, `vehicle_model`, `product_vehicle_compatibility` | Marca global con nombre único sin distinción de caso. Modelo por tenant y marca, variante/motor y unicidad por clave normalizada. Compatibilidad con FK tenant/producto/modelo, rango de años y unicidad por combinación/rango. Índice por vehículo. | Vehicle. Se preservan estructuras aunque no se acredite consumo Java actual. |
| `import_job`, `import_job_item` | Cabecera tenant con actor, archivo/hash, modo, contadores, estados finales V3 e instantes. Ítem tenant/job, hoja/fila única, JSON, estado V3, `applied_at`, cascada actual e índice de cabecera por tenant/fecha. | Importing. Se preserva el esquema existente, sin implementar el flujo futuro. |
| `purchase_exchange_rate` | UUID y FK tenant/actor, par/fecha único, monedas distintas, `NUMERIC(18,8)` positivo y sin NaN, `updated_at`. Vigente como estructura de compatibilidad para Java y datos locales. | `JdbcExchangeRateStore`, `ExchangeRateAdministration`, `ProductPriceAdministrationService`. Leer/actualizar legado bajo política de transición, mantener evidencia registrada. |
| `audit_event` | PK UUID, FK tenant y actor, entidad/acción, JSON antes/después, correlación e instante. Dos índices actuales por tenant y fecha, uno por entidad. Centralización y protecciones propuestas en [diseño Audit](../security/audit-centralizado-p1.md). | Cinco recorders JDBC, `OnboardingAuditService` y `ProductCommercialHistoryQuery`. |
| `rate_day`, `rate_revision` | P1 propuesto. Claves tenant/día/revisión, puntero obligatorio diferible, versión, procedencia opcional, historial solo de inserción. | Catalog, con auditoría en la transacción. [Diccionario P1](CommerceCore_Diseno_Tecnico_EP09_003.md#diseño-físico-p1--obs-ep09-022023). |

Onboarding compone Tenant, Identity, Catalog y Audit. No tiene tabla propia en V1–V13. `flyway_schema_history` es metadato de instalación, no un objeto de dominio para importar en una base nueva.

```mermaid
erDiagram
  TENANT ||--o{ TENANT_MEMBERSHIP : tiene
  USER_ACCOUNT ||--o{ TENANT_MEMBERSHIP : pertenece
  TENANT ||--o{ APP_ROLE : define
  APP_ROLE ||--o{ ROLE_PERMISSION : recibe
  PERMISSION ||--o{ ROLE_PERMISSION : habilita
  TENANT_MEMBERSHIP ||--o{ MEMBERSHIP_ROLE : obtiene
  APP_ROLE ||--o{ MEMBERSHIP_ROLE : asigna
  TENANT ||--o| TENANT_CATALOG_SETTINGS : configura
  TENANT ||--o{ CATEGORY : organiza
  CATEGORY ||--o{ PRODUCT : clasifica
  PRODUCT ||--o{ PRODUCT_PRICE_TIER : escalona
  PRODUCT ||--o{ PRODUCT_BOM : compone
  PRODUCT_BOM ||--o{ PRODUCT_BOM_ITEM : lista
  TENANT ||--o{ PURCHASE_EXCHANGE_RATE : conserva_legado
  TENANT ||--o{ RATE_DAY : identifica
  RATE_DAY ||--|{ RATE_REVISION : contiene
  RATE_REVISION ||--o| RATE_DAY : vigente_de
  TENANT o|--o{ AUDIT_EVENT : ámbito_propuesto
  USER_ACCOUNT o|--o{ AUDIT_EVENT : actor
```

## E7 — Secuencia propuesta y orden de dependencias

| Organización | Ventaja | Coste y criterio |
|---|---|---|
| Un archivo inicial | Una instalación y punto de revisión indivisible en una base vacía. | Une seguridad, seeds, dominio y Audit en una revisión de gran tamaño. Identificación de cambios e iteración más difíciles. |
| Varios archivos iniciales por dependencias | Permite revisar y comparar responsabilidades y aislar el bloque P1 sin perder una sola línea base activa. | Flyway puede dejar pasos anteriores confirmados si un paso posterior falla. La aplicación solo se habilita tras validar la secuencia completa. |

Se recomienda la segunda opción. Los identificadores B1–B6 son documentales, sin asignación de números Flyway:

1. **B1 · Fundaciones y seguridad.** Identidades técnicas aprobadas o preaprovisionadas por infraestructura, esquema, `tenant`, `user_account`, `tenant_feature` y claves objetivo. Decidir permisos de arranque de Flyway y propiedad antes de aplicar la línea base.
2. **B2 · Identity/RBAC.** Membresías, roles, permiso y enlaces. Sembrar catálogo de permisos vigente, incluidos los tres códigos protegidos, antes de validar precondiciones e instalar lógica V4. Revisión de `SECURITY DEFINER`, funciones auxiliares y disparadores en el mismo bloque. Sin escribir grants empresariales.
3. **B3 · Catalog y legado comercial.** Configuración, categoría, producto con estructura final y claves alternas, escalones y tasas V7. FK autorreferentes después de las claves objetivo cuando sea necesario. Conservar nombres de columnas consumidas, incluidos `cost_*`. En vacío no hace falta simular el backfill V11.
4. **B4 · Estructuras auxiliares.** Atributos, BOM, imágenes, vehículos e importación. Crear cabeceras y catálogos antes de sus hijos. Mantener índices parciales, checks, tipos y dependencias V1/V3.
5. **B5 · Audit centralizado.** Ampliar el contrato de `audit_event` en la propia línea base, con claves tenant/actor existentes, índices y guardas. Definir las adaptaciones Java de los recorders en la entrega P1 para que la aplicación habilitada sea compatible.
6. **B6 · Tasas tipadas P1.** Crear `rate_day` con ID de revisión obligatorio, crear `rate_revision` con FK a día y clave de origen, agregar FK inversa compuesta diferible tras existir las dos relaciones. Instalar guardas, índices y privilegios precisos después de sus objetos. Verificar la secuencia completa antes de la apertura del tráfico.

El pipeline futuro debe usar ubicaciones separadas para instalación nueva y reproducción histórica. Un schema history V1–V13 nunca se interpreta como historial de los scripts nuevos. Cambiar archivos con versiones ya aplicadas causa diferencias de checksum. No usar `repair`, `baseline` sobre una base no equivalente ni borrar el historial para ocultarlas. [Validación de Flyway](https://documentation.red-gate.com/flyway/reference/commands/validate).

## E8 — Equivalencia por migración

| Origen | Garantía que se conserva y destino | Diferencia intencional / comparación prevista |
|---|---|---|
| V1 | B1–B5, tablas, claves, checks, índices y defaults iniciales todavía vigentes. | Comparar catálogo final, no las definiciones intermedias ya sustituidas. Audit suma controles y campos propuestos. |
| V2 | B2, los 14 códigos originales. | Comparar código y descripción. Sin concesión a usuarios. |
| V3 | B1/B2/B3/B4, zona, checks, índices, marcas de categoría, actor BOM, metadata R2 y estados finales de importación. | Verificar estado `IMPORTING`/`PARTIAL`, `FAILED`/`SKIPPED` en filas y `applied_at`. |
| V4 | B2, código reservado, bloqueo de fila, guardas, diferimiento y anti-TRUNCATE de RBAC. | Preflight de datos sigue aplicando a traslado local. Contrastar con [inventario de objetos](../security/postgresql-roles-privilegios-triggers.md#inventario-estático-de-v1v13). |
| V5 | B2/B3, tres permisos, costo nullable y `sale_price_configured`, tier con rangos y unicidad. | Valores de venta históricos no se marcan confirmados por inferencia. |
| V6 | B3, unidad y fraccionamiento por producto. Fraccionamiento empresarial final en settings, por V11. | No crear la columna retirada de `tenant` en instalación limpia. |
| V7 | B2/B3, dos permisos TC, tasa sin tipo y evidencia de costo de 8 decimales. | B6 vacío, sin backfill de tasas tipadas. Conservar IDs, valores, fechas, actor y snapshots legados. |
| V8 | B3, cuatro tipos, SKU nullable para VARIABLE, padre compuesto, JSONB/único de combinación y tier solo vendible. | No cambiar el predicado del índice ni completar OBS-006 aquí. |
| V9 | B2/B3, `PENDING_RECEIPT`, restantes estados conservados y `PRODUCT_STATUS_UPDATE`. | Conservar las transiciones Java y su auditoría. |
| V10 | B3, flags `published` y `ever_published`, checks de ACTIVE e historial. | Mantener flags y contratos F. G no se incorpora. |
| V11 | B3, settings, límites positivos y defaults, versionado y metadata. | En traslado local desde V13 copiar settings reales. Desde V10 usar el modo anterior y defaults autorizados, sin inventar actor. |
| V12 | B2, `CATALOG_SETTINGS_READ` y `CATALOG_SETTINGS_UPDATE`. | Sin grants automáticos. |
| V13 | B2, tres permisos independientes de publicación. | Sin grants automáticos. |

## E9 — Plan de comparación, pruebas y preservación

1. Con autorización posterior, registrar ruta y SHA-256 de los 13 scripts originales, incluidos archivos locales, más versión original de PostgreSQL y Flyway y manifiesto. Archivar copia íntegra fuera de la ubicación activa de migraciones. Preservar historial de Git y resultados de verificaciones anteriores. Inventariar cada base local y propietario antes de acordar un plan de respaldo y restauración. `commercecore_dev` permanece protegida.
2. Montar dos instalaciones efímeras aisladas. Referencia V1–V13 con su exportación histórica inmutable y nueva secuencia desde cero. Comparar tablas, columnas, tipos, defaults, columnas generadas, PK/FK, acciones referenciales, checks, unicidad/predicados, índices, funciones/seguridad, triggers, permisos efectivos y seeds. Clasificar cada diferencia como P1 aprobada, propuesta pendiente o regresión. Separar cambios técnicos de reglas funcionales.
3. Con fixtures representativos de V3, V4, V10, V12 y V13, comparar evidencia de actualización histórica y traslado. Verificar tasas sin tipo de siete y ocho decimales, costo y evidencia exactos, `sale_price_configured`, actores, auditoría, flags, settings y grants previos sin promoción. El receptor carga en orden FK y conserva IDs. La estrategia para registros incompatibles es detenerse y reportar, su reparación requiere autorización. No trasladar `flyway_schema_history` a la instalación nueva.
4. Adaptar dependencias numéricas sin reducir cobertura. `TenantPersistenceTest` cuenta 1–3 y `SprintOnePackagedIT` 1–4. Mantener esas aserciones en el perfil histórico donde proceda y, contra la nueva secuencia, validar los objetos y garantías. `RbacV4MigrationTest` ejecuta 3→4 y falla con datos inválidos. `ProductPricingV5MigrationTest` fija objetivos 4–10, 10→11, 12→13 y cuenta pasos de instalación. Conservar los recorridos históricos aislados y crear equivalentes funcionales para línea base y traslado. `OidcPlatformAuthorizationTest` tiene limpieza directa de `audit_event`. Preferir fixtures/DB efímeras aisladas al adaptar limpieza para no dar borrado al runtime ni desactivar protección en pruebas de aceptación.
5. Pruebas P1 sobre roles efectivos y triggers por separado. Usar transacciones independientes para colisión de identidad, CAS concurrente, revocación relevante al bloqueo existente e independencia de empresas. Forzar fallo real de persistencia de Audit en infraestructura temporal, verificar rollback de identidad/revisión/puntero/versión y ausencia de éxito. Probar tanto error inmediato como commit fallido por constraint diferible. Conservar `RbacV4IntegrityTest`, `AccountAuditPersistenceTest`, pruebas de onboarding, precios, Audit y E/F. PostgreSQL y Keycloak temporales donde corresponda. Ejecutar regresión integral en P5.
6. Para un corte local eventual, elegir base nueva separada y restauración verificada bajo autorización propia. Mantener la base anterior y sus artefactos disponibles hasta reconciliar registros, permisos y auditoría. Si la nueva aplicación falla, bloquear conversiones incompatibles y preservar escrituras confirmadas. No reactivar simultáneamente un consumidor que use `onOrBefore` para conversiones una vez vigente el contrato tipado. Conservar compatibilidad legada en P1 y acordar el aislamiento y retiro operativo antes de P2/P3.

## E11 — Decisiones residuales del Líder Técnico

| Decisión | Recomendación | Criterio de revisión |
|---|---|---|
| Forma de la línea base y versión mínima PostgreSQL/Flyway | Varios archivos B1–B6. Aprobar nombres, numeración, separación de ubicaciones y requisitos reales del proveedor. | Dos instalaciones reproducibles, comparación estática/dinámica y gates de corte independientes. |
| Modelo físico P1 | Aprobar nombres de checks/FK, dominio de monedas y guardas de secuencia descritas en EP09-003. | Rango/NaN, integridad al COMMIT, invariantes de revisión y orden de bloqueos probados. |
| Camino autorizado para escrituras P1 | Operaciones internas de alta y corrección, con transacción y Audit real como prueba integrada. | Aprobar contrato interno y fixture antes de ejecutar. P2 reutiliza este servicio. |
| Titularidad, instalación y archivo | Runtime sin propiedad, migrador separado, rol propietario NOLOGIN y proceso futuro Audit restringido. | Matriz efectiva aprobada para entorno objetivo, credenciales separadas y pruebas de no bypass ordinario. |
| Contrato Audit | Aprobar campos, valores, nulos, contexto de actor de sistema, representación legada, recepción de IP y política de lectura de datos sensibles. | Compatibilidad con los cinco recorders y verificación de atomicidad. Definir procedimiento de archivo/recuperación fuera del alcance P1. |
| Datos locales y transición | Inventario y respaldo probados antes de autorizar cualquier traslado. Retener V7 y snapshots mientras existan consumidores. | Comparar datos exactos y confirmar el plan de acceso. Aprobar activación tipada y fin del flujo no tipado por separado. |

La equivalencia, los grants y el resultado en PostgreSQL quedan pendientes de prueba. **Flyway A aprobada como dirección. Nueva línea base propuesta para revisión. Reconstrucción y P1 no autorizados.**
