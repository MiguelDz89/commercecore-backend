# Acta CODEX-REF-EP02-002 — Refinamiento funcional EP-02

Aprobación funcional de Miguel Ángel Díaz Arica. Las definiciones 01–24 están refinadas funcionalmente; 25 tiene principios aprobados y detalle pendiente. EP-02 permanece abierta. Este documento es la ubicación canónica de la matriz de permisos y no acredita implementación. Los números 01–25 no son IDs oficiales nuevos.

## 2. Administración de roles — HU-005

### Decisiones previas ratificadas

El modelo funcional es:

Usuario → Membresía empresarial → Roles → Permisos.

CommerceCore controla el catálogo técnico de permisos.
Cada empresa puede configurar roles personalizados combinando
los permisos que está autorizada a administrar.

Un usuario puede tener varios roles dentro de un tenant.
Sus permisos efectivos resultan de sus asignaciones vigentes.

Para cada operación protegida, el backend verificará:

- Autenticación.
- Estado activo de la cuenta.
- Membresía autorizada.
- Estado empresarial y operaciones permitidas.
- Permiso efectivo requerido.
- Pertenencia del recurso al tenant.
- Reglas de negocio aplicables.

El frontend no constituye una barrera de autorización.
No confiar exclusivamente en botones ocultos, JWT vigentes
ni permisos informados por el cliente.

Permisos de administración de roles aprobados:

- ROLE_READ.
- ROLE_CREATE.
- ROLE_UPDATE.
- ROLE_DELETE.
- ROLE_ASSIGN.

Todos incluidos explícitamente en la plantilla Administrador.

IMPORT_TEMPLATE_MANAGE también queda aprobado para crear,
modificar y eliminar lógicamente plantillas Excel propias.

Un rol solo puede eliminarse lógicamente cuando no tiene
asignaciones vigentes. Conservar su historial.

### Definición 01 — Modificación de roles asignados

Antes de confirmar una modificación, mostrar:

- Permisos agregados y retirados.
- Cantidad de usuarios afectados.
- Advertencias sobre permisos sensibles.
- Motivo obligatorio.

Aplicar el cambio inmediatamente después de confirmar.
Auditar la operación.

### Definición 02 — Asignación y retiro

ROLE_ASSIGN permite asignar y retirar roles en la empresa
autorizada.

El actor debe estar autorizado para delegar todos los permisos
contenidos en el rol.

Registrar actor, usuario afectado, rol, fecha y motivo.

### Definición 03 — Autoasignación

Prohibir que un usuario se asigne roles a sí mismo.

Impedir que modifique roles propios para incrementar sus
privilegios.

Otro administrador autorizado deberá gestionar sus asignaciones
personales.

### Definición 04 — Nombres

Los nombres de roles serán personalizables y únicos entre
roles vigentes de la misma empresa.

Permitir nombres iguales en empresas diferentes.

Reservar los identificadores de administración de plataforma.

### Definición 05 — Usuarios sin roles

Permitir usuarios activos sin roles asignados.

No podrán ejecutar operaciones empresariales protegidas
hasta disponer de los permisos correspondientes.

No desactivar automáticamente su cuenta.

## 3. Matriz de permisos iniciales

Las asignaciones siguientes corresponden a plantillas
funcionales, no a privilegios implícitos ni roles rígidos.

A = Administrador
G = Gestor de catálogo
E = Editor de catálogo
C = Consulta interna

### Definición 06 — Productos

| Permiso | A | G | E | C |
|---|---|---|---|---|
| PRODUCT_READ | Sí | Sí | Sí | Sí |
| PRODUCT_CREATE | Sí | Sí | Sí | No |
| PRODUCT_UPDATE | Sí | Sí | Sí | No |
| PRODUCT_DELETE | Sí | Sí | No | No |
| PRODUCT_STATUS_UPDATE | Sí | Sí | No | No |
| PRODUCT_PUBLISH | Sí | Sí | No | No |
| PRODUCT_UNPUBLISH | Sí | Sí | No | No |
| PRODUCT_REPUBLISH | Sí | Sí | No | No |

Conservar OBS-001 y los permisos independientes de V13.

### Definición 07 — Categorías y atributos

| Permiso | A | G | E | C |
|---|---|---|---|---|
| CATEGORY_READ | Sí | Sí | Sí | Sí |
| CATEGORY_CREATE | Sí | Sí | Sí | No |
| CATEGORY_UPDATE | Sí | Sí | Sí | No |
| CATEGORY_DELETE | Sí | Sí | No | No |
| ATTRIBUTE_READ | Sí | Sí | Sí | Sí |
| ATTRIBUTE_CREATE | Sí | Sí | Sí | No |
| ATTRIBUTE_UPDATE | Sí | Sí | Sí | No |
| ATTRIBUTE_DELETE | Sí | Sí | No | No |

Eliminaciones exclusivamente lógicas.

Contrastar nomenclatura con los permisos existentes.
No crear permisos duplicados ni modificar código.

### Definición 08 — Precios y costos

| Permiso | A | G | E | C |
|---|---|---|---|---|
| PRODUCT_READ (precio de lista) | Sí | Sí | Sí | Sí |
| PRODUCT_PRICE_TIER_READ | Sí | Sí | Sí | Sí |
| PRODUCT_PRICE_UPDATE | Sí | Sí | No | No |
| PRODUCT_COST_READ | Sí | No | No | No |
| PRODUCT_COST_UPDATE | Sí | No | No | No |

Conservar OBS-002.

Los permisos de costos se conceden explícitamente mediante
RBAC. TENANT_ADMIN no concede acceso implícito.

Lectura de costos no implica modificación.

### Definición 09 — Variantes y capacidades relacionadas

Aplicar la siguiente matriz funcional:

| Operación | A | G | E | C |
|---|---|---|---|---|
| Consultar | Sí | Sí | Sí | Sí |
| Registrar | Sí | Sí | Sí | No |
| Modificar | Sí | Sí | Sí | No |
| Eliminar lógicamente | Sí | Sí | No | No |

Aplica a:

- Variantes.
- Composiciones.
- Multimedia.
- Compatibilidad vehicular.

Las variantes utilizan los permisos de producto.

Composiciones, multimedia y compatibilidad tendrán permisos
específicos. Su nomenclatura técnica definitiva debe
contrastarse con la implementación existente.

### Definición 10 — Administración y seguridad

| Permiso | A | G | E | C |
|---|---|---|---|---|
| TENANT_READ | Sí | No | No | No |
| USER_MANAGE | Sí | No | No | No |
| ROLE_READ | Sí | No | No | No |
| ROLE_CREATE | Sí | No | No | No |
| ROLE_UPDATE | Sí | No | No | No |
| ROLE_DELETE | Sí | No | No | No |
| ROLE_ASSIGN | Sí | No | No | No |
| AUDIT_READ | Sí | No | No | No |
| CATALOG_SETTINGS_READ | Sí | Sí | No | No |
| CATALOG_SETTINGS_UPDATE | Sí | No | No | No |
| IMPORT_PREVIEW | Sí | Sí | Sí | No |
| IMPORT_EXECUTE | Sí | Sí | No | No |
| IMPORT_TEMPLATE_MANAGE | Sí | No | No | No |

Mantener las restricciones adicionales previamente aprobadas
para configuraciones sensibles.

Contrastar TENANT_MANAGE y otros permisos existentes que no
aparecen en esta matriz. No interpretar su omisión como una
orden de eliminación o revocación.

No ampliar ni reducir asignaciones efectivas.

## 4. Usuarios, membresías y sesiones

### Definición 11 — Múltiples membresías

Se aprueba una identidad global por correo electrónico,
con posibilidad de pertenecer a varias empresas.

Cada administrador autoriza exclusivamente la membresía
correspondiente a su propia empresa.

Reglas:

- Los permisos nunca se comparten entre tenants.
- No existe acceso automático por compartir DNI o RUC.
- Un administrador no conoce ni administra las demás
  membresías de un usuario.
- El usuario puede cambiar entre empresas autorizadas.
- Validar siempre el contexto empresarial en backend.
- No revelar innecesariamente la existencia de cuentas
  globales o membresías externas durante las invitaciones.

### Definición 12 — Activación e invitaciones

Usuario nuevo:
- Recibe enlace de activación.
- Configura su contraseña.

Usuario existente:
- Recibe invitación para incorporarse a otra empresa.
- No cambia sus credenciales globales por la invitación.

Reglas:
- Enlace válido durante seis horas.
- Un solo uso.
- Reenvío invalida el enlace anterior.
- Enlace vencido mantiene la membresía pendiente.
- Cualquier correo electrónico válido, no necesariamente
  corporativo.

### Definición 13 — Estados

Separar cuenta global de membresía empresarial.

Estados funcionales de membresía:

- PENDING.
- ACTIVE.
- INACTIVE.
- DELETED.

DELETED representa eliminación lógica.

Desactivar una membresía no afecta las restantes membresías
de la cuenta global.

El significado de los estados debe contrastarse con el modelo
existente y no obliga a renombrar enums automáticamente.

### Definición 14 — Protección de administradores

- No dejar ninguna empresa activa sin administrador activo.
- Respetar el máximo establecido por el superadministrador.
- El nombre de un rol no concede condición administrativa.
- La condición administrativa debe proceder de una
  asignación autorizada.
- Conservar las reglas aprobadas de reducción del límite
  y período de gracia de 24 horas.

### Definición 15 — Revocación inmediata

- Revocar permiso: impedir inmediatamente su utilización.
- Retirar rol: recalcular permisos efectivos.
- Desactivar membresía: bloquear acceso a esa empresa.
- Desactivar cuenta global: bloquear todos los accesos
  protegidos.
- Un JWT vigente no permite evadir una revocación.

Angular gestionará las respuestas de autorización y
actualizará las opciones disponibles.

SSE, WebSocket y polling continuo quedan fuera del MVP.
Conservar DIF-002.

El diseño técnico deberá garantizar la revocación efectiva
sin confiar exclusivamente en el contenido del JWT.

## 5. MFA y recuperación — HU-029 y HU-031

### Definición 16 — MFA obligatorio

| Usuario | Método | Obligatorio |
|---|---|---|
| Superadministrador operativo | Contraseña + WebAuthn | Sí |
| Superadministrador emergencia | Contraseña + WebAuthn | Sí |
| Administrador empresarial | Contraseña + TOTP | Sí |
| Usuario empresarial no administrador | Contraseña + TOTP | Opcional |

Esta decisión sustituye expresamente la política anterior
que consideraba opcional el MFA de administradores.

Una cuenta administradora de al menos una empresa debe
autenticarse mediante MFA.

Keycloak gestiona la autenticación.

Las llaves físicas FIDO2 permanecen diferidas según DIF-003.

### Definición 17 — Reautenticación

Solicitar segundo factor nuevamente para:

- Designar o retirar administradores.
- Modificar permisos sensibles de roles.
- Cambiar correo electrónico.
- Desactivar o sustituir MFA.

No exigir una nueva autenticación en cada cambio de tenant
si existe una sesión MFA válida.

Conservar las reautenticaciones WebAuthn previamente aprobadas
para operaciones de plataforma.

El mecanismo exacto, vigencia de la reautenticación y
tratamiento de usuarios con MFA opcional no configurado
deberán especificarse antes de implementar.

### Definición 18 — Configuración y recuperación MFA

- MFA configurado antes de habilitar funciones administrativas.
- Verificación inicial de TOTP.
- Códigos de recuperación de un solo uso.
- Almacenamiento seguro.
- Alertas ante cambios y restablecimiento del MFA.

No debilitar la política WebAuthn de superadministradores.

No almacenar códigos, secretos TOTP o credenciales en
auditorías, notificaciones ni logs.

### Definición 19 — Recuperación ordinaria

Recuperación mediante enlace temporal enviado al correo
registrado.

Restablecer contraseña no debe eliminar ni evadir el MFA.

Un administrador empresarial no puede restablecer o modificar
las credenciales globales de otro usuario.

Su autoridad se limita a la membresía de su empresa.

### Definición 20 — Recuperación excepcional

Cuando se pierden los mecanismos ordinarios:

- Intervención de un superadministrador autorizado.
- Verificación documental de identidad y relación empresarial.
- Motivo obligatorio.
- Reautenticación WebAuthn.
- Revocación de sesiones comprometidas.
- Restablecimiento controlado.
- Auditoría.
- Alertas de seguridad.

Conservar la regla de que basta un superadministrador
autorizado para la recuperación excepcional.

Prohibir suplantación y revelación de contraseñas.

El administrador empresarial solo puede bloquear la membresía
comprometida de su empresa.

Conservar como pendiente el procedimiento documental
detallado y las evidencias aceptables para la verificación.

## 6. Alertas de seguridad — HU-030

### Definición 21 — Clasificación

| Evento | Severidad |
|---|---|
| Inicio de sesión empresarial | Informativa |
| Creación o modificación de usuario | Informativa |
| Asignación o revocación de permisos | Alta |
| Designación de administrador | Alta |
| Cambio de contraseña | Alta |
| Múltiples intentos fallidos | Alta |
| Desactivación o restablecimiento MFA | Crítica |
| Inicio de sesión de superadministrador | Crítica |
| Uso de cuenta de emergencia | Crítica |
| Recuperación excepcional | Crítica |
| Cuenta administrativa comprometida | Crítica |

### Definición 22 — Destinatarios

- Eventos de plataforma: superadministradores autorizados.
- Eventos empresariales: administradores autorizados de
  la empresa afectada.
- Cambio de credenciales: usuario afectado.
- Modificación de roles y permisos: administradores
  autorizados y usuarios afectados.
- Compromiso de cuenta multiempresa: superadministrador y
  administradores de las empresas afectadas.

Cada empresa recibe exclusivamente información de su contexto,
sin conocer las demás membresías del usuario.

### Definición 23 — Intentos fallidos

Configuración inicial de plataforma:

- Máximo: cinco intentos fallidos.
- Ventana: quince minutos.
- Bloqueo temporal: quince minutos.

Los valores serán configurables.

Aplicar controles por cuenta y origen de solicitudes.

No suspender automáticamente una empresa por intentos
fallidos de uno de sus usuarios.

### Definición 24 — Canales

| Severidad | Bandeja | Correo | Telegram |
|---|---|---|---|
| Informativa | Sí | No | No |
| Alta | Sí | Sí | Opcional |
| Crítica | Sí | Sí | Opcional |

Push al celular no será obligatorio para el MVP.

Prohibido incluir contraseñas, tokens, códigos MFA o
información comercial privada.

### Definición 25 — Persistencia y confiabilidad

ESTADO: APROBACIÓN DE PRINCIPIOS.
PENDIENTE DE REFINAMIENTO DETALLADO.

Principios aprobados:

- Persistencia de eventos según la política de auditoría.
- Retención mínima aprobada de cinco años.
- Registrar fallos de envío.
- Permitir reintentos.
- Evitar notificaciones duplicadas.
- Distinguir estados pendiente, enviada y fallida.
- Independencia entre auditoría y entrega de notificaciones.
- SECURITY_ALERT_READ como permiso funcional explícito
  en la plantilla Administrador.

Pendiente de próxima sesión:

- Modelo de persistencia.
- Arquitectura de procesamiento.
- Política de reintentos y tiempos de espera.
- Idempotencia.
- Manejo de fallos definitivos.
- Estados detallados de notificaciones.
- Trazabilidad de los canales.
- Configuración y preferencias de destinatarios.
- Monitoreo operativo.
- Retención de información de entrega.
- Comportamiento ante indisponibilidad de proveedores.

No implementar ni elegir unilateralmente tecnologías.

No considerar esta definición diferida fuera del MVP:
permanece pendiente de refinamiento dentro de HU-030.

## 7. Compras — decisión futura fuera del MVP

Registrar la regla aprobada del umbral de doble aprobación.

El umbral monetario se almacenará en la tabla de
configuraciones iniciales de cada empresa.

- Importe inferior al umbral: una aprobación.
- Importe mayor o igual al umbral: dos aprobaciones.
- Los dos aprobadores deben ser usuarios distintos.
- El creador puede ser uno de los aprobadores si está
  autorizado.
- Auditar aprobaciones y cambios de configuración.

No implementar compras, inventario ni su configuración
durante el MVP.

No asignar nuevas épicas o historias sin aprobación.


## Estado, trazabilidad y decisiones sustituidas

| Definiciones | Historias | Estado |
|---|---|---|
| 01–05 | HU-005 | Aprobadas funcionalmente; diseño técnico e implementación pendientes de contraste. |
| 06–10 | HU-005, HU-007–010, HU-017–022 | Matriz funcional aprobada; asignaciones efectivas y nomenclatura deben contrastarse. |
| 11–15 | HU-004–006 | Aprobadas funcionalmente; diseño técnico e implementación pendientes de contraste. |
| 16–20 | HU-029, HU-031 | Aprobadas funcionalmente; reautenticación y recuperación requieren diseño técnico. |
| 21–24 | HU-030 | Aprobadas funcionalmente; implementación pendiente de contraste. |
| 25 | HU-030 | Principios aprobados; refinamiento detallado pendiente, dentro del MVP. |

La definición 16 sustituye la política anterior de MFA opcional para administradores y la sugerencia TOTP pendiente. OBS-001 conserva tres permisos de publicación y OBS-002 la asignación explícita de costos. OBS-003 aprueba tablas públicas independientes en G, pendientes de diseño e implementación. OBS-004 normaliza DIF-001–005. F conserva su cierre técnico histórico, sujeto a aceptación independiente; no acredita estas decisiones nuevas.

## Impacto preliminar y decisiones pendientes

Contrastar membresías globales, permisos efectivos y modelos de roles, alta/invitación, Keycloak y MFA, reautenticación, eventos y destinatarios tenant-scoped, auditoría y entrega de alertas contra el código y la configuración antes de planificar implementación. La implementación vigente de permisos y el cierre de F solo están verificados para su alcance histórico. Permanecen pendientes los detalles de definición 25, la vigencia de reautenticación y el tratamiento de usuarios sin MFA opcional, las nomenclaturas de permisos específicos y la correspondencia de estados de membresía. La aprobación funcional no modifica grants efectivos.
