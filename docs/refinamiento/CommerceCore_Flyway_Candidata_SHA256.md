# Manifiesto SHA-256 de la candidata Flyway

## Promoción DB-003 · 25/11/2026

La ubicación vigente es `src/main/resources/db/migration`. Los seis scripts se trasladaron desde `src/test/resources/db/p1-candidate` y conservan los siguientes SHA-256. La ubicación candidata tuvo vigencia durante los cortes anteriores.

| Archivo activo | SHA-256 |
|---|---|
| `V1__foundation.sql` | `00ccac7568d80e838cfcce069eefe9fe80e886231cbe8bc8b6491a3e3d77c332` |
| `V2__identity_rbac.sql` | `b9efc76e02e4d9c0f2f08903bf52b5c7ceb22804d34cea6bd4b9a9bf85f186f4` |
| `V3__catalog.sql` | `f33923c2463e34f2f06d842102e17ac059518153bb38dc7afe0d770aa0b67b5c` |
| `V4__catalog_support.sql` | `f817a4022866254800c236294cc76a90bb818a7729fd372f12ee8401a34fa12d` |
| `V5__audit.sql` | `3486d401028192ff12b0539c07b343d11eb1de9338d4b4c352f642b34e4d8599` |
| `V6__exchange_rates.sql` | `ace8ac2a1be03b427f9eb13bd99f3c44ccae8ae7ec3964568365c2057e62ed9b` |

El preflight verificó los hashes de los 13 activos antiguos, las 13 copias históricas y los seis candidatos. La salida conserva seis activos y las 13 [copias históricas](CommerceCore_P1_1_Linea_Base_Verificacion.md#manifiesto-histórico-sha-256) íntegras. Se retiraron los duplicados antiguos de la ubicación activa. El histórico se selecciona explícitamente como `classpath:db/p1-history` en las pruebas de reproducción. La serie incremental empieza en V7.

### Corte persistente posterior

1. Inventariar y respaldar la base local existente, incluidos roles, ACL e historial Flyway. Probar la restauración en una instancia separada. Conservar el binario y los manifiestos del corte anterior.
2. Preparar una base vacía aparte con la línea base activa y roles técnicos. Aplicar y validar como migrador.
3. Acordar el mapeo y la conciliación antes del traspaso. Verificar conteos, referencias, permisos, historial de Audit y precisión de tasas y costos. El destino genera su propio `flyway_schema_history`.
4. Tras aprobación operativa, coordinar la ventana de corte y comprobar el JAR con runtime contra el destino. Conservar la base original y su respaldo para recuperación. DB-003 ensaya el esquema con datos sintéticos temporales.

## Incremento V7 · HU-007

La serie activa en el corte HU-007 contenía V1–V7. V7 corresponde a categorías administrativas. El preflight de HU-008 confirmó los siete hashes de ese corte y los trece históricos. [Evidencia del corte HU-007](plan-ejecucion.md#codex-impl-ep03-001--entrega-administrativa-hu-007).

| Archivo activo | SHA-256 |
|---|---|
| `V7__administrative_categories.sql` | `248f41e56ea38e7011e4c6e1e689c2e553ac876f83729d8188e2693fbdcbad1d` |

## Incremento V8 · HU-008

| Archivo activo | SHA-256 |
|---|---|
| `V8__simple_product_registration.sql` | `c1675850f5147fa28eba8019cd853215d6ee33c354c3382de97b826d89893002` |

V8 conserva los siete SQL previos y las trece copias históricas. Reutiliza la unicidad de SKU de V3 y añade la validación de formato de SIMPLE y su marca textual temporal.

## HU-010.1 · candidata aislada V9 · 27/11/2026

Este artefacto de prueba no forma parte de `src/main/resources/db/migration` ni de la línea activa. Se carga solo por las pruebas temporales de HU-010.1 desde `src/test/resources/db/hu010-candidate`.

| Archivo candidato | SHA-256 final independiente | Resultado reportado |
|---|---|---|
| `V9__typed_catalog_attributes.sql` | `8e9a7cc81278a80ffc15742b0e5e82bdd24732b7960bc5937dda4f2452960a3c` | QA independiente 19/19; siete aplicaciones, trece abortos esperados con V8 preservada y cuatro reejecuciones sin pendientes. |

V8 de entrada se contrastó con el manifiesto vigente: `c1675850f5147fa28eba8019cd853215d6ee33c354c3382de97b826d89893002`. El resultado es evidencia de una candidata en una base temporal, no aprobación de promoción, datos reales, servicios de HU-010.2/.3 o aceptación integral. Las pruebas de este corte no ejecutaron `clean verify` ni Failsafe.

## Preflight CODEX-IMPL-P1-002-R1

Rama `main`, HEAD `cf76377b7ddbeed55bec938b4c463ce0a1196fca`. Git registró 129 entradas preexistentes en el árbol con `git status --porcelain=v1 -uall`, incluidas las migraciones y pruebas candidatas sin rastrear. Las 13 migraciones activas y sus 13 copias coincidieron con los hashes del [manifiesto P1.1](CommerceCore_P1_1_Linea_Base_Verificacion.md#manifiesto-histórico-sha-256).

| Área de Git | Modificados | Sin rastrear |
|---|---:|---:|
| Documentación en `docs/` | 5 | 20 |
| Java en `src/main/java` | 39 | 26 |
| Recursos en `src/main/resources` | 1 | 3 |
| Java en `src/test/java` | 7 | 8 |
| Recursos en `src/test/resources` | 0 | 20 |

**Definition of Ready cumplida.** El Líder Técnico aprobó QA-P1-001-D01 y limitó la escritura de migraciones a V2 candidata. El preflight identificó al único consumidor Java y su contrato. `IdentityOnboardingService.prepare` valida autorización y destino, resuelve al actor por OIDC, obtiene bloqueos de fila de las cuentas existentes en orden UUID y verifica que estén activas. Luego Onboarding crea empresa/settings, toma el bloqueo empresarial de Identity en `bootstrap`, revalida las cuentas y registra negocio y auditoría en la misma JTA. La corrección conserva esa secuencia. Docker Desktop 29.9.3 disponible. El recurso existente crea PostgreSQL local con puertos efímeros y migrador separado, y Keycloak temporal para HTTP. No hay conexión a una base persistente. Criterios de salida: ACL, comportamiento SQL, concurrencia observada, alta con OIDC, fallo real de Audit y regresión focalizada.

| Archivo en `src/test/resources/db/p1-candidate` | SHA-256 de entrada |
|---|---|
| `V1__foundation.sql` | `00ccac7568d80e838cfcce069eefe9fe80e886231cbe8bc8b6491a3e3d77c332` |
| `V2__identity_rbac.sql` | `586cd03312b8cf65b24d3331c442fae86433c0e67fd0acc1da9e607e78638fd7` |
| `V3__catalog.sql` | `f33923c2463e34f2f06d842102e17ac059518153bb38dc7afe0d770aa0b67b5c` |
| `V4__catalog_support.sql` | `f817a4022866254800c236294cc76a90bb818a7729fd372f12ee8401a34fa12d` |
| `V5__audit.sql` | `3486d401028192ff12b0539c07b343d11eb1de9338d4b4c352f642b34e4d8599` |
| `V6__exchange_rates.sql` | `ace8ac2a1be03b427f9eb13bd99f3c44ccae8ae7ec3964568365c2057e62ed9b` |

## Comparación de salida R1

Se compararon 32 archivos. Las 13 migraciones activas y las 13 copias históricas conservaron sus hashes de entrada. Entre los seis SQL candidatos cambió únicamente V2. V1 y V3–V6 conservan los valores de la tabla. Se preservaron así el catálogo RBAC, los grants de V1, el contrato de Audit y los controles de tasas.

| Archivo | SHA-256 anterior (P1.1/P1.2) | SHA-256 con QA-P1-001-D01 |
|---|---|---|
| `V2__identity_rbac.sql` | `586cd03312b8cf65b24d3331c442fae86433c0e67fd0acc1da9e607e78638fd7` | `b9efc76e02e4d9c0f2f08903bf52b5c7ceb22804d34cea6bd4b9a9bf85f186f4` |

La candidata sigue en `src/test/resources/db/p1-candidate`. Las pruebas de cortes anteriores documentan el hash de entrada. El [corte de Audit R1](../security/audit-centralizado-p1.md#qa-p1-001-d01--resolución-y-verificación-r1) documenta el nuevo.

## Corte de candidata R1 HU-010.2

| Archivo | SHA-256 reportado |
|---|---|
| `V10__attribute_atomic_mutations.sql` candidata aislada | `8e37b02676bc8a30a3d23beebc3c83bbdc6fedfedb4804733990d4249dc7427d` |
| `V9__typed_catalog_attributes.sql` candidata preservada | `8e9a7cc81278a80ffc15742b0e5e82bdd24732b7960bc5937dda4f2452960a3c` |
| `Hu010CandidateTest` enriquecido para R1 | `a910e34cf48d6ed95e33ac69a2fb30884966e1282cb6208bef34d65fa3192ac1` |

El dictamen técnico R1 no promueve V9/V10 a la ubicación Flyway ordinaria. Los hashes son evidencia del corte reportado; la corrida focal QA y selector de regresión se documentan en el plan.
