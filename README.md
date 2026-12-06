# ContaFacil — Estados Financieros en Android (IPN – UPIICSA)

Aplicación Android desarrollada en Kotlin para la captura contable y generación automática del **Estado de Resultados** y el **Estado de Situación Financiera** con roles de usuario (**Contador** / **Revisor**), exportación y visor interno de PDF (`PdfRenderer`), registro de ubicación GPS de la sede, persistencia local con **Room + DataStore** y sincronización **Offline-First** en la nube con **Firebase Realtime Database + WorkManager**.

## Arquitectura (MVVM + Repository + Offline-First / SSOT)

```text
app/src/main/java/com/upiicsa/contafacil/
├── ContaFacilApplication.kt        # Inicialización de AppContainer y WorkManager periódico
├── di/AppContainer.kt              # Contenedor de dependencias
├── domain/                         # Modelos de sesión y búsqueda/clasificación contable
├── data/
│   ├── local/                      # Room (AccountEntryDao, ContaFacilDatabase), Preferences DataStore,
│   │                               # migración desde SharedPreferences y cola local de PDF
│   ├── cloud/                      # Cliente REST/Firebase, payloads JSON/Base64, CloudSyncWorker
│   └── repository/                 # DefaultAccountingRepository (Single Source of Truth)
├── hardware/                       # AndroidLocationProvider (LocationManager + permisos runtime)
├── notifications/                  # ReportNotificationHelper (NotificationCompat + canal)
└── ui/
    ├── main/                       # MainViewModel, MainUiState, MainUiEvent (StateFlow / SharedFlow)
    ├── reports/                    # ReportsViewModel, ReportsUiState, ReportsUiEvent
    └── dialogs/                    # DialogFragments reutilizables con FragmentResultListener
```

## Requisitos de entorno

- **Android Studio** con JDK 17+ / JBR 25 y Gradle 9.1.0
- **SDK:** `minSdk = 26` (Android 8.0), `targetSdk = 36`, `compileSdk = 36`

## Configuración local segura (`local.properties`)

Por seguridad, ni `local.properties` ni el certificado `.jks` se versionan en Git (excluidos en `.gitignore`). Para habilitar la sincronización en nube y la firma de producción en un equipo nuevo, agrega en `local.properties`:

```properties
sdk.dir=RUTA_AL_ANDROID_SDK
esrsf.cloudSyncBaseUrl=https://esrsf-nube-default-rtdb.firebaseio.com
esrsf.cloudSyncWorkspaceId=equipo_esrsf

# Firma digital para release (opcional para compilación debug)
esrsf.keystoreFile=keystore/esrsf-release.jks
esrsf.keystorePassword=CONTRASEÑA_KEYSTORE
esrsf.keyAlias=esrsf_release
esrsf.keyPassword=CONTRASEÑA_CLAVE
```

## Comandos de compilación y pruebas

```bash
# Ejecutar suite de pruebas unitarias y de estrés offline
./gradlew :app:testDebugUnitTest

# Compilar APK de depuración
./gradlew :app:assembleDebug

# Compilar APK y Android App Bundle firmados para producción / Play Console
./gradlew :app:assembleRelease :app:bundleRelease
```
