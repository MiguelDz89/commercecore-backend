# ADR-018 · Configuración tipada de Catalog

**Estado.** Dirección arquitectónica aprobada en CODEX-REF-F.0. Titularidad, contratos internos, inicialización y corte de datos aprobados en CODEX-REF-F.1.1 el 18/11/2026.

## Contexto

Catalog necesita leer límites masivos independientes por empresa y mantener la doble habilitación de cantidades fraccionadas. La modalidad empresarial reside hoy en `tenant.fractional_quantities_enabled`. DF-041 y DF-045 requieren inicializar la configuración durante el alta y permitir que administradores autorizados actualicen parámetros ordinarios con versión y auditoría. DF-046 exige serializar esos cambios con los lotes.

## Decisión

Las configuraciones se modelan con tipos por dominio. Catalog es propietario de `tenant_catalog_settings` y expone contratos internos tipados de inicialización y lectura. Onboarding invoca la inicialización de Catalog en la misma transacción que crea la empresa. Un fallo de inicialización revierte toda el alta. Cada módulo accede a los datos de los demás mediante sus contratos explícitos, conforme a ADR-017. La tabla tiene una fila por empresa y las siguientes columnas.

| Campo | Propósito |
|---|---|
| `tenant_id` | Clave primaria y foránea de la empresa. |
| `fractional_quantities_enabled` | Habilitación empresarial de cantidades fraccionadas, sujeta a DF-016, DF-031 y CC-PROC-001. |
| `max_batch_status_changes` | Límite de cambios masivos de estado. |
| `max_batch_publish` | Límite de primera publicación masiva. |
| `max_batch_unpublish` | Límite de ocultamiento masivo. |
| `max_batch_republish` | Límite de republicación masiva. |
| `presentation_mode_enabled` | Booleano con valor por defecto false. La historia DF-042 determinará su activación y uso. |
| `version` | BIGINT con valor por defecto 0 para el control optimista de actualizaciones. |
| `created_at`, `updated_at`, `updated_by` | Marcas temporales con zona horaria y UUID de modificación nullable. Los registros migrados no atribuyen actores históricos. |

Los cuatro límites son independientes, con valor por defecto 100 y mínimo 1. El alta admite valores iniciales según la empresa. Los cambios posteriores requieren el permiso específico de DF-045 y auditoría antes/después. El PATCH ordinario debe preservar la protección del fraccionamiento y el procedimiento con acta establecido en CC-PROC-001.

La configuración y los lotes usan el bloqueo transaccional empresarial existente de Catalog. La autorización efectiva y el estado de la empresa se comprueban antes y después del bloqueo. La operación lee la configuración vigente bajo el bloqueo y realiza sus comprobaciones definitivas, versión, escrituras y auditoría dentro de la transacción. El orden se define por la adquisición del bloqueo. Se mantienen los límites de dependencia de ADR-017 y la colaboración mediante contratos explícitos.

## Corte de fraccionamiento

Una nueva migración crea la configuración, copia el valor vigente de todas las empresas, inicializa los cuatro límites en 100 y el modo presentación en false, y retira la columna empresarial de Tenant en el mismo corte. Catalog queda como única fuente de verdad para esa modalidad. Los consumidores se adaptan al contrato correspondiente. Se preservan las cantidades históricas, la habilitación individual del producto y el procedimiento excepcional. Se verifica con PostgreSQL temporal desde un esquema vacío y desde V10 con datos existentes.

## Pendientes de diseño

- Definir el aprovisionamiento explícito de permisos para empresas nuevas y existentes sin concesiones implícitas. El registro de acta excepcional sigue sujeto a la decisión pendiente de CC-PROC-001.
- La implementación del modo presentación se mantiene en la historia independiente de DF-042.
- H e I conservan la coordinación intermodular de suspensión y revocación hasta el commit. El bloqueo empresarial de Catalog de DF-046 serializa la configuración y los lotes de Catalog.
