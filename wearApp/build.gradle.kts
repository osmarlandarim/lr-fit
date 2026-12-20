import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** Mesma chave do release do celular (keystore.properties na raiz, fora do git). */
val chaveRelease = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { arquivo ->
    Properties().apply { arquivo.inputStream().use { load(it) } }
}

/**
 * App do relogio (Galaxy Watch, Wear OS 3+). Mesmo applicationId e mesma assinatura do app do
 * celular: a Wearable Data Layer so conecta apps com o mesmo pacote e o mesmo certificado.
 */
/** Versao de gradle.properties (lrfit.versao) e o versionCode calculado dela. */
val versaoApp = providers.gradleProperty("lrfit.versao").get()
val codigoVersaoApp = versaoApp.split(".").map { it.toInt() }.let { (maior, menor, correcao) -> maior * 10000 + menor * 100 + correcao }

android {
    namespace = "app.lrfit.wear"
    compileSdk {
        version = release(libs.versions.compileSdk.get().toInt()) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = providers.gradleProperty("lrfit.applicationId").get()
        minSdk = libs.versions.wearMinSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = codigoVersaoApp
        versionName = versaoApp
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    // Sobe o fragment 1.1.0 que vem com o Wear OS (o lint do release exige 1.3.0+ para pedir permissoes).
    implementation(libs.androidx.fragment)
    implementation(libs.play.services.wearable)
    // RF13 — Frequencia cardiaca (Health Services) e treino no mostrador (Ongoing Activity).
    implementation(libs.health.services.client)
    implementation(libs.wear.ongoing)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.wear.tiles)
    implementation(libs.wear.protolayout)
    implementation(libs.wear.protolayout.material3)
    implementation(libs.wear.protolayout.expression)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.wear.compose.material3)
    implementation(libs.wear.compose.foundation)
}
