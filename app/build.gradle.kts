import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

/**
 * La firma no vive en el repo: se lee de `keystore.properties`, que está en `.gitignore`. Si el
 * archivo no existe, `signingConfig` queda sin asignar y el release sale unsigned como antes.
 */
val keystoreProperties = Properties().apply {
    val file = rootProject.file("keystore.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

android {
    namespace = "cl.wenasea.wenagastos"
    compileSdk = 36

    defaultConfig {
        applicationId = "cl.wenasea.wenagastos"
        minSdk = 26
        targetSdk = 36
        versionCode = 21
        versionName = "0.8.3"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        // `-PemptyAccounts=true` deja el APK sin las cuentas del autor: sirve para compartirlo.
        buildConfigField(
            "boolean",
            "SEED_ACCOUNTS",
            (project.findProperty("emptyAccounts") != "true").toString(),
        )
    }

    signingConfigs {
        if (keystoreProperties.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // `null` cuando no hay `keystore.properties`: el artefacto sale unsigned.
            signingConfig = signingConfigs.findByName("release")
        }
    }

    bundle {
        language {
            // La app cambia el idioma en caliente (`AppLocale`): si Play parte el bundle por
            // idioma, el cambio se queda sin recursos. Se entrega todo junto.
            enableSplit = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    // Base cifrada en reposo: SQLCipher trae el SQLite con AES-256 y su JNI por ABI.
    implementation(libs.sqlcipher.android)

    testImplementation(libs.junit)

    // Migración real de texto plano a cifrado: solo se puede probar con SQLCipher cargado.
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
}
