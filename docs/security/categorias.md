# Categorías multiempresa

Base de la API administrativa: `/api/v1/tenants/{tenantId}/categories`. Todas las operaciones requieren OIDC y autorización efectiva en la empresa.

| Operación | Permiso | Contrato |
| --- | --- | --- |
| `GET /` y `GET /{categoryId}` | `CATEGORY_READ` | Consulta y lista sin categorías eliminadas. |
| `POST /` | `CATEGORY_CREATE` | Recibe `code`, `name` y, opcionalmente, `description`, `parentCategoryId` y `presentationOrder`. Crea en `ACTIVE`, versión 0. |
| `PATCH /{categoryId}` | `CATEGORY_UPDATE` | Requiere `version` y algún campo modificable. Omitirlo conserva su valor. `null` limpia descripción, padre u orden. |
| `POST /{categoryId}/deactivation` y `POST /{categoryId}/reactivation` | `CATEGORY_UPDATE` | Cuerpo `{"version":0}` con la versión vigente. |
| `DELETE /{categoryId}?version=0` | `CATEGORY_DELETE` | Eliminación lógica terminal. Respuesta 204. |

Las respuestas incluyen `version` y `presentationOrder`. El orden de presentación es un entero opcional no negativo. El listado conserva el orden por nombre e identificador y los parámetros `offset`, `limit` y `search`. Los conflictos de versión, unicidad, jerarquía y dependencias usan 409. Las respuestas no divulgativas de acceso o ausencia usan 404.

El código mantiene la comparación exacta existente y es inmutable. PostgreSQL normaliza el nombre al retirar espacios exteriores y aplica unicidad por empresa y padre, incluidas las raíces, mediante case folding Unicode con distinción de tildes. Código y nombre quedan reservados con la eliminación lógica. `CATEGORY_MANAGE` y sus asignaciones se conservan como histórico. `PRODUCT_READ` permite consultar la categoría dentro del producto. El acceso administrativo directo requiere `CATEGORY_READ`.

## Jerarquía, clasificación y auditoría

La jerarquía admite tres niveles. El traslado valida todo el subárbol y rechaza ciclos. El padre de una asociación nueva debe estar activo y pertenecer al tenant. Se conserva el rechazo de inactivación con hijos directos activos y la condición de padre activo al reactivar. La inactivación conserva estados de productos y descendientes.

La eliminación se bloquea por subcategorías activas o inactivas y productos no archivados con vínculo principal o secundario. Un producto archivado, una subcategoría eliminada o una asociación de atributo conserva su referencia y permite eliminar si no hay otro bloqueo.

Los productos `SIMPLE`, `COMPOSITE` y `VARIABLE` conservan su categoría principal (`categoryId`) y admiten `secondaryCategoryIds`. Crear o modificar exige `PRODUCT_CREATE` o `PRODUCT_UPDATE`, respectivamente. En PATCH, omitir la lista la conserva y `[]` la vacía. La lista no admite duplicados ni la categoría principal. Al editar se valida que cada asociación nueva sea activa y del tenant. Los vínculos existentes a categorías inactivas se conservan. VARIANT conserva su contrato y la herencia sigue en EP-04.

Las mutaciones comparten el advisory lock de Catalog por tenant, con un timeout de tres segundos y aislamiento READ COMMITTED. La autorización se comprueba antes y después de esperar. La versión, la mutación y el evento Audit se confirman juntos. El protocolo serializa las escrituras que lo respetan. La coordinación con H/I sigue pendiente.

## V7 y transición

`V7__administrative_categories.sql` valida el nombre y la jerarquía existentes antes de crear sus restricciones. Si detecta filas incompatibles, aborta e identifica una categoría para revisión. Las categorías de V6 empiezan en versión cero, el orden queda sin valor y se conservan estados, UUID y relaciones. La tabla de vínculos secundarios tiene claves referenciales compuestas por tenant. El rol técnico runtime puede actualizar los campos mutables y la versión. La ACL reserva el código y los identificadores y deniega el borrado físico.

V7 registra los cuatro permisos sin asignaciones automáticas. EP02-002 contempla los cuatro para Administrador y Gestor de catálogo, consulta/alta/actualización para Editor y únicamente consulta para Consulta. El perfil técnico `CATALOG_MANAGER` conserva sus concesiones históricas. El aprovisionamiento efectivo de las plantillas empresariales queda fuera de este incremento. [Matriz funcional](../refinamiento/CommerceCore_Acta_Refinamiento_EP02_002.md#definición-07--categorías-y-atributos).

La proyección pública independiente de HU-007, definición 05, corresponde a G.
