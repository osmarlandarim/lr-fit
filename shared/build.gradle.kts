plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

kotlin {
    // Android: biblioteca consumida pelo androidApp (e, na Fase 2, pelo wearApp).
    android {
        namespace = "app.lrfit.shared"
        compileSdk = libs.versions.compileSdk.get().toInt()
        minSdk = libs.versions.minSdk.get().toInt()
        withHostTest {}
    }

    // JVM: usado para rodar os testes das regras de negocio sem emulador.
    jvm()

    // iOS (v2): compila apenas em macOS.
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.coroutines.core)
            api(project.dependencies.platform(libs.supabase.bom))
            api(libs.supabase.auth)
            api(libs.supabase.postgrest)
            api(libs.supabase.storage)
            api(libs.sqldelight.runtime)
            implementation(libs.sqldelight.coroutines)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.okhttp)
            implementation(libs.sqldelight.android)
        }
        jvmMain.dependencies {
            implementation(libs.ktor.client.cio)
            implementation(libs.sqldelight.sqlite)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
            implementation(libs.sqldelight.native)
        }
        // So para o teste com um PDF real (fora do repositorio), mesma base do pdfbox-android.
        jvmTest.dependencies {
            implementation(libs.pdfbox)
            implementation(libs.garmin.fit)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}

// Banco local (offline-first): sessoes e series ficam no aparelho e sincronizam depois.
sqldelight {
    databases {
        create("BancoLrFit") {
            packageName.set("app.lrfit.shared.db")
        }
    }
}
