<p align="center">
  <img src="docs/logo.svg" alt="Arbitraje" width="96" height="96" />
</p>

<h1 align="center">Arbitraje (Android)</h1>

<p align="center">
  App nativa Android offline, liviana y personalizable para registrar jornadas de arbitraje, analizar ingresos e intercambiar datos sin pérdidas con la CLI Python <a href="https://github.com/Eybad/arbitraje"><code>Eybad/arbitraje</code></a>.
</p>

## Características principales

- **100% offline y privada:** cero permiso `INTERNET`, `allowBackup="false"`, sin analíticas ni servicios externos.
- **Compatibilidad binaria SQLite v2:** abrí, editá y exportá el mismo archivo `arbitraje.db` usado en la CLI Python (con migración automática `v1 -> v2` y tabla `import_issues` preservada).
- **Navegación operativa:** 2 pestañas diarias (`Jornadas` y `Estadísticas`), búsqueda en 1 toque desde la barra superior, exportación rápida del período y `Ajustes` organizados en 5 categorías.
- **Alta rápida en menos de 10 segundos:** fecha con accesos `Hoy`/`Ayer`, atajo *«Repetir última jornada»*, guardado en 1 toque para estados no arbitrados, conceptos con monto por defecto pre-activados y cálculo de neto en vivo.
- **Estadísticas e informes:** KPIs, gráfico de barras táctil con *scrubbing* (por jornada en `Mes`, comparativa *bullet* vs promedio de 6 meses cuando `N = 1`, mensual y anual), descuentos por concepto (Top 5 expandible), mejores jornadas y resumen por estado.
- **Importación segura con vista previa:** `.db`, `.json` y `.xlsx` (incluyendo archivos de Excel/Google Sheets con `sharedStrings` y fechas seriales), con modo `MERGE` o `REPLACE`, detalle de impacto y respaldo local automático previo.
- **Exportación de archivo único:** PDF imprimible (vía `PrintManager` offline), XLSX de 5 hojas, JSON, Markdown (`.md`) y respaldo `.db` consolidado.
- **Personalizable:** tema claro/oscuro/sistema, Material You + 4 paletas, densidad de lista (Tarjetas/Compacta), filtro inicial, símbolo de moneda y gestor completo de conceptos de descuento.

## Compilación en GitHub Actions y firma Release

Los workflows de GitHub Actions separan validación diaria y publicación:

1. [`.github/workflows/ci.yml`](.github/workflows/ci.yml) corre en `PR`/`push` a `main` (ignorando cambios solo de documentación): ejecuta `testDebugUnitTest`, `lintDebug` y compila un **Debug APK** (`Arbitraje Debug`, con `applicationIdSuffix = ".debug"`) que puede instalarse en paralelo sin tocar tu `arbitraje.db` productiva.
2. [`.github/workflows/release.yml`](.github/workflows/release.yml) corre en tags SemVer `vX.Y.Z`: valida que el tag coincida con `versionName`, que el commit pertenezca a `main` y que estén los 4 secrets de firma (fail-closed), corre tests y lint, compila el **Release APK firmado** con R8 (`isMinifyEnabled = true`, `isShrinkResources = true`) y lo publica en GitHub Releases.

### Generar el keystore de firma (una sola vez)

```sh
keytool -genkeypair -v \
  -keystore arbitraje-release.jks \
  -alias arbitraje \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000
```

Convertí el keystore a base64 sin saltos de línea y cargá los 4 secrets en **Settings → Secrets and variables → Actions**:

```sh
base64 -w 0 arbitraje-release.jks
```

| Secret | Valor |
| --- | --- |
| `KEYSTORE_BASE64` | Salida base64 de `arbitraje-release.jks` |
| `KEYSTORE_PASSWORD` | Contraseña del keystore |
| `KEY_ALIAS` | Alias usado (`arbitraje`) |
| `KEY_PASSWORD` | Contraseña de la clave |

> Guardá `arbitraje-release.jks` fuera del repositorio (nunca lo commitees; `*.jks` está en `.gitignore`). Conservar la misma clave permite actualizar la app encima de instalaciones previas sin perder `arbitraje.db`.
