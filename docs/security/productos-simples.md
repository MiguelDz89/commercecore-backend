# Productos simples

Los endpoints autenticados se encuentran bajo `/api/v1/tenants/{tenantId}/products`:
`POST` crea un producto `SIMPLE` en `DRAFT`. `GET` lista o consulta por ID.
`PATCH /{productId}` admite cambios administrativos y controla la versión.
La creación requiere `PRODUCT_CREATE`, la lectura `PRODUCT_READ` y la
modificación `PRODUCT_UPDATE`. El Superadministrador no recibe permisos
empresariales implícitos. Cada caso de uso comprueba la cuenta, membresía,
permiso y empresa activa, con denegación por defecto.

La lista admite `offset` (0 por defecto), `limit` (20; máximo 100), `sku`,
`name`, `categoryId` y `status`. La búsqueda de SKU usa la normalización de
PostgreSQL `upper(btrim(...))`; la restricción única por empresa de
`V3__catalog.sql` aplica también a archivados. El alta exige `sku`, `name`,
`categoryId` y `baseUnit`, incluso con `type` omitido. Enviar `UNIT` para
recuento genérico. Se usa la moneda comercial de la empresa.

Los SKU nuevos tienen de 1 a 80 caracteres ASCII alfanuméricos en segmentos
separados por un guion. Se rechazan espacios, guiones consecutivos y guiones
en los extremos. `casco-001` se guarda como `CASCO-001`, distinto de
`CASCO001`. Los datos históricos compatibles conservan su escritura original.
El PATCH permite cambiar el SKU solo en SIMPLE en DRAFT. El valor anterior
queda disponible si ningún registro lo reserva. Audit conserva ambos valores.
Los nombres comerciales pueden repetirse.

`brand` admite texto opcional en SIMPLE, hasta 160 caracteres después de
recortar espacios exteriores. Conserva mayúsculas y tildes y rechaza texto
vacío. El PATCH omite el campo para conservarlo y usa `null` para limpiarlo.
La respuesta omite la marca ausente. Audit registra el valor anterior y posterior.

El alta administrativa deja la venta sin configurar y el costo ausente. Los
importes enviados al alta o al PATCH generales se rechazan. Un
precio de venta cero configurado es distinto de la falta de precio. Los DTO
de producto excluyen importes y márgenes. La configuración y consulta
monetaria se realizan en las rutas de precios con permisos propios.
[API de precios](precios-api.md).

PATCH exige `version` entera no negativa y al menos un campo modificable.
Los campos de clasificación son `categoryId` y `secondaryCategoryIds`.
Omitir un campo conserva su valor. `null` elimina la descripción o la marca.
El UPDATE exige la versión anterior y la incrementa.
una versión obsoleta o un producto `ARCHIVED` produce 409. Los estados, la
publicación y los precios tienen operaciones independientes del PATCH general.

La categoría principal es obligatoria. La lista opcional `secondaryCategoryIds`
admite cero o más UUID diferentes entre sí y de la principal. En PATCH puede
vaciarse con `[]`. Las nuevas asociaciones requieren categorías activas del
mismo tenant. Las asociaciones existentes a categorías inactivas se preservan.
Los snapshots de auditoría incluyen la clasificación secundaria.
Las escrituras comprueban autorización antes de adquirir el advisory lock
transaccional de Catalog por tenant y la revalidan después. Validan el estado
y la clasificación bajo el bloqueo y lo mantienen hasta confirmar negocio
y auditoría. Así se serializan
frente a desactivaciones que respeten el protocolo. Una desactivación posterior
puede dejar productos históricos asociados a la categoría inactiva, como está
permitido en categorías. El bloqueo exige READ COMMITTED y no protege SQL
externo que lo ignore. Una futura suspensión de Tenant debe coordinarse con el
protocolo; una lectura aislada del estado no evita una carrera.

Los eventos `PRODUCT_CREATED` y `PRODUCT_UPDATED` guardan actor local activo,
tenant, entidad, fecha y snapshots de campos comerciales y versión. El cambio
y su auditoría comparten transacción; si Audit falla, se revierte el producto.
Los snapshots no incorporan precios, tokens ni credenciales. Los errores usan
Problem Details; 404 no distingue falta de acceso y recurso no visible, y 409
representa conflictos de SKU, categoría inactiva, versión o estado archivado.

V8 agrega la marca textual y valida el SKU de SIMPLE. La migración identifica
registros incompatibles por tenant y producto y se revierte para que el dato
se revise antes de reintentar. Las unidades y SKU compatibles conservan su valor.
El error indica el total y muestra hasta veinte pares. La consulta del preflight
de V8 permite enumerar todos los afectados en un entorno autorizado.
