# Arbitraje (Android)

App nativa Android offline, liviana y personalizable para registrar jornadas de arbitraje, analizar ingresos e intercambiar datos sin pérdidas con la CLI Python [`Eybad/arbitraje`](https://github.com/Eybad/arbitraje).

## Características principales

- **100% offline y privada:** cero permiso `INTERNET`, `allowBackup="false"`, sin analíticas ni servicios externos.
- **Compatibilidad binaria SQLite v2:** abrí, editá y exportá el mismo archivo `arbitraje.db` usado en la CLI Python (con migración automática `v1 -> v2` y tabla `import_issues` preservada).
- **Alta rápida en menos de 10 segundos:** fecha con accesos `Hoy`/`Ayer`, chips de estados favoritos, conceptos con monto por defecto pre-activados y cálculo de neto en vivo.
- **Estadísticas e informes:** KPIs, gráfico de barras mensual/anual, descuentos por concepto, mejores jornadas y conteo por estado.
- **Importación segura con vista previa:** `.db`, `.json` y `.xlsx` (incluyendo archivos de Excel/Google Sheets con `sharedStrings` y fechas seriales), con modo `MERGE` o `REPLACE` y respaldo local automático previo.
- **Exportación de archivo único:** PDF imprimible (vía `PrintManager` offline), XLSX de 5 hojas, JSON, Markdown (`.md`) y respaldo `.db` consolidado.
- **Personalizable:** tema claro/oscuro/sistema, Material You + 4 paletas, densidad de lista, 3 layouts de navegación, reordenamiento de pestañas, pestaña/filtro inicial, símbolo de moneda y gestor completo de conceptos de descuento.

## Compilación en GitHub Actions y firma Release

El workflow [`.github/workflows/android.yml`](.github/workflows/android.yml) corre en cada `push`/`PR` a `main` y tags `v*`:

1. Ejecuta `testDebugUnitTest` (unitarios + Robolectric) y `lintDebug`.
2. Si están configurados los 4 secrets de firma, compila un **Release APK firmado** con R8 (`isMinifyEnabled = true`, `isShrinkResources = true`).
3. Si faltan secrets, compila automáticamente un **Debug APK** de respaldo.
4. En tags `v*` (por ejemplo `v1.0.0`), publica el APK en GitHub Releases.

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
