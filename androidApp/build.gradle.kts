import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/**
 * Chave de assinatura do release (APK dos testadores), lida de keystore.properties na raiz
 * (fora do git). TODAS as versoes precisam sair assinadas com a MESMA chave, senao o Android
 * recusa a atualizacao. Guarde o .jks e as senhas em lugar seguro, com copia.
 */
val chaveRelease = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { arquivo ->
    Properties().apply { arquivo.inputStream().use { load(it) } }
}

/** Versao de gradle.properties (lrfit.versao) e o versionCode calculado dela. */
val versaoApp = providers.gradleProperty("lrfit.versao").get()
val codigoVersaoApp = versaoApp.split(".").map { it.toInt() }.let { (maior, menor, correcao) -> maior * 10000 + menor * 100 + correcao }

android {
    namespace = "app.lrfit.android"
    // Compose BOM 2026.12 exige compilar contra a API 37.1.
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        // Definido em gradle.properties (provisorio ate a decisao do nome).
        applicationId = providers.gradleProperty("lrfit.applicationId").get()
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = codigoVersaoApp
        versionName = versaoApp

        buildConfigField("String", "SUPABASE_URL", "\"${providers.gradleProperty("lrfit.supabaseUrl").get()}\"")
        // Login com Google: ID do cliente OAuth "Aplicativo da Web" do Google Cloud (vazio = botao escondido).
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${providers.gradleProperty("lrfit.googleWebClientId").getOrElse("")}\"")
        // Commit e data do commit de que o app foi gerado, para saber o que esta instalado.
        val commit = providers.exec { commandLine("git", "rev-parse", "--short", "HEAD"); isIgnoreExitValue = true }
            .standardOutput.asText.map { it.trim() }.getOrElse("")
        val dataCommit = providers.exec { commandLine("git", "log", "-1", "--format=%cs"); isIgnoreExitValue = true }
            .standardOutput.asText.map { it.trim() }.getOrElse("")
        buildConfigField("String", "COMMIT", "\"$commit\"")
        buildConfigField("String", "DATA_COMMIT", "\"$dataCommit\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${providers.gradleProperty("lrfit.supabaseKey").get()}\"")
    }

    signingConfigs {
        if (chaveRelease != null) {
            create("release") {
                storeFile = rootProject.file(chaveRelease.getProperty("storeFile"))
                storePassword = chaveRelease.getProperty("storePassword")
                keyAlias = chaveRelease.getProperty("keyAlias")
                keyPassword = chaveRelease.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            if (chaveRelease != null) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.biometric)
    implementation(libs.androidx.work.runtime)
    implementation(libs.sqldelight.android)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.google.identity.googleid)
    // RF01 — Leitura do PDF da ficha no aparelho.
    implementation(libs.pdfbox.android)
    implementation(libs.mlkit.texto)
    // Relogio (Wear OS): treino em andamento pela Data Layer.
    implementation(libs.play.services.wearable)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
