# Arbitraje — Lenguaje Ubicuo

App nativa Android complementaria de la CLI Python (`Eybad/arbitraje`) para registrar jornadas de arbitraje y analizar ingresos. Unidad mínima: la jornada de un día.

## Language

**Jornada**:
Día registrado con un estado; unidad mínima del sistema. Puede haber más de una por fecha (dos jornadas el mismo día).
_Avoid_: registro, entrada, día

**Estado**:
Clasificación estructurada de lo que ocurrió en la jornada: `ARBITRADO`, `NO_DESIGNADO`, `NO_HUBO`, `LLUVIA`, `ELECCIONES`, `VIAJE`, `DESCANSO`, `RECHAZADO`, `SIN_DATOS`, `OTRO`, `FERIADO`. Solo `ARBITRADO` genera dinero.
_Avoid_: motivo, tipo

**Partidos**:
Cantidad física arbitrada en la jornada; admite decimales solo como anotación de pago (el conteo es físico). `NULL` = desconocido, `0` = cero conocido.
_Avoid_: encuentros, juegos

**Roles detalle**:
Notación original histórica de partidos y roles (`3c+2a`, `1 f, 2.5 m`), preservada verbatim.
_Avoid_: desglose

**Bruto**:
Ingreso pactado antes de descuentos, en moneda entera (por defecto Bs).
_Avoid_: total, ingreso

**Neto**:
Lo que queda después de descuentos: `bruto - suma(descuentos)`. Siempre derivado, jamás almacenado ni pedido al usuario.
_Avoid_: líquido, pago

**Descuento**:
Monto restado en la jornada, asociado a un concepto, con nota opcional. Monto siempre conocido (`NOT NULL`); sin monto no hay descuento.
_Avoid_: deducción, gasto

**Concepto**:
Categoría reutilizable de descuento con `default_monto` configurable y `aliases` históricos (`a`→Asesoría, `f`→Fondo).
_Avoid_: categoría, tipo

**Certeza**:
Confianza en un registro importado: `CONFIRMADO`, `PROBABLE`, `DUDOSO`. En altas nuevas por defecto es `CONFIRMADO`.
_Avoid_: confianza, validez

**Cola de revisión**:
Tabla `import_issues` de líneas del histórico que el importador CLI no resolvió. La app Android preserva esta tabla intacta al abrir, restaurar o respaldar una base `.db`.

> Migración v2: hasta v1 existía la tabla `torneos` y `jornadas.torneo_id`. Desde v2 se eliminaron; todo valor previo se vuelca a `jornadas.nota` con prefijo `[Torneo: X]`.
