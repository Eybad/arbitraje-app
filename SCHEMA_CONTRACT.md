# Contrato SQLite v2, JSON y XLSX (`Eybad/arbitraje` ↔ `arbitraje-app`)

Este repositorio mantiene compatibilidad binaria lossless con la base SQLite v2 generada por `arbitraje/db.py` en `Eybad/arbitraje`.

## 1. Versión de esquema

- La versión de esquema se almacena en la tabla `schema_version(version INTEGER NOT NULL)` con valor `2`.
- `PRAGMA user_version` permanece sin alterar por la lógica de migración (`ArbitrajeDatabaseHelper` fija `DATABASE_VERSION = 1` y delega el versionado a `SchemaV2.initialize`).
- Si una base tiene `version > 2`, la app rechaza abrirla/restaurarla con error explícito.
- Si una base tiene `version == 1`, la app migra `v1 -> v2` volcando `torneos.nombre` a `jornadas.nota` con prefijo `[Torneo: X]`, recreando `jornadas` sin `torneo_id`, eliminando `torneos` y validando `PRAGMA foreign_key_check`.

## 2. Tablas exactas (v2)

1. `schema_version(version)`
2. `conceptos_descuento(id, nombre UNIQUE, activo, default_monto, orden, aliases)` — 16 conceptos semilla solo cuando la tabla está vacía o la base es nueva.
3. `jornadas(id, fecha, estado, partidos_total, roles_detalle, bruto, certeza, nota, created_at, updated_at)` + índice `idx_jornadas_fecha`.
4. `descuentos(id, jornada_id, concepto_id, monto, nota, UNIQUE(jornada_id, concepto_id))` con `ON DELETE CASCADE` desde `jornadas`.
5. `import_issues(id, linea, problema, sugerencia, payload, resuelto, created_at)` — preservada intacta aunque no tenga UI en v1.

## 3. Reglas invariantes de dominio

- `MAX_MONTO_BS = 100_000`, `MAX_PARTIDOS_JORNADA = 30.0`.
- Solo `estado == 'ARBITRADO'` admite `bruto` y filas en `descuentos`.
- `neto = if (bruto == null) null else bruto - sum(descuentos)` (siempre derivado).
- Timestamps UTC ISO-8601 `yyyy-MM-dd'T'HH:mm:ss'Z'`.
- `promedioPorPartido` divide `netoConPartidos` (solo jornadas arbitradas con `bruto != null` y `partidos_total != null`) entre `sum(partidos_total)`.

## 4. Intercambio JSON y XLSX

- **JSON (`arbitraje.json`):** objeto raíz `{ "jornadas": [...], "descuentos": [...] }` con los mismos campos que `arbitraje/export.py`.
- **XLSX (`arbitraje.xlsx`):** 5 hojas (`Jornadas`, `Descuentos`, `Resumen`, `Por mes`, `Por concepto`). El importador acepta tanto `inlineStr` como `sharedStrings.xml` y fechas seriales de Excel/Google Sheets (`1899-12-30 + n`).
