// O Wii U: as telas em Kotlin do Fractal v0.4-beta (921aafb, MPL-2.0), sem o atualizador, a biblioteca e o envio de sombreadores dele, e o que as liga ao
// Forja (src/main/kotlin). O motor (libCemuAndroid.so) sai de .github/workflows/nucleo-wiiu.yml, com os patches de nativo/fractal.
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "dev.dfd.fractal"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildFeatures { buildConfig = false; compose = true }   // BuildConfig.java fixo
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

composeCompiler { includeComposeMappingFile.set(false) }

dependencies {
    implementation(project(":core"))
    implementation(project(":switch"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.material3)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.documentfile)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.datastore)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.kotlinx.serialization.json)
    implementation("org.tensorflow:tensorflow-lite:2.16.1")   // lê a mão na imagem da câmera, no processador
}
