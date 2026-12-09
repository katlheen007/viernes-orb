plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.viernes.esfera"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.viernesorb.prueba"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1-prueba"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { buildConfig = true }
}

dependencies {
    // "Oye Viernes": reconocedor Vosk dentro del móvil, sin internet (el audio no sale del teléfono)
    implementation("com.alphacephei:vosk-android:0.3.75")
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    // «Modo sin Mac»: SDK oficial de Anthropic para preguntar a Claude directamente desde el móvil
    implementation("com.anthropic:anthropic-java:3.8.0")
    // Lector de QR de Google Play services: escanea sin pedir permiso de cámara
    implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
    testImplementation("junit:junit:4.13.2")
}
