import java.util.Properties

plugins {
    id("com.android.application")
    id("com.google.devtools.ksp")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun resolveRawProperty(key: String): String {
    return (findProperty(key) as? String)
        ?: localProps.getProperty(key)
        ?: ""
}

fun resolveConfigProperty(key: String): String {
    return resolveRawProperty(key)
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
}

android {
    namespace = "com.upiicsa.contafacil"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.upiicsa.contafacil"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "2.0"

        buildConfigField(
            "String",
            "CLOUD_SYNC_BASE_URL",
            "\"${resolveConfigProperty("esrsf.cloudSyncBaseUrl")}\""
        )
        buildConfigField(
            "String",
            "CLOUD_SYNC_API_KEY",
            "\"${resolveConfigProperty("esrsf.cloudSyncApiKey")}\""
        )
        buildConfigField(
            "String",
            "CLOUD_SYNC_WORKSPACE_ID",
            "\"${resolveConfigProperty("esrsf.cloudSyncWorkspaceId")}\""
        )
    }

    val keystorePath = resolveRawProperty("esrsf.keystoreFile")
    val keystoreFileObj = if (keystorePath.isNotBlank()) rootProject.file(keystorePath) else null
    val hasReleaseSigning = keystoreFileObj?.exists() == true

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = keystoreFileObj
                storePassword = resolveRawProperty("esrsf.keystorePassword")
                keyAlias = resolveRawProperty("esrsf.keyAlias")
                keyPassword = resolveRawProperty("esrsf.keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    // Arquitectura MVVM (ViewModel, Lifecycle, Coroutines / StateFlow, Activity & Fragment KTX)
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("androidx.fragment:fragment-ktx:1.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Persistencia local: Room + Preferences DataStore
    val roomVersion = "2.8.4"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
    implementation("androidx.datastore:datastore-preferences:1.1.4")

    // Sincronización en segundo plano con WorkManager
    implementation("androidx.work:work-runtime-ktx:2.10.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("org.json:json:20240303")
}
