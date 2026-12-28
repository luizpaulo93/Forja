// O lado PS2: o código Kotlin/Java do ARMSX2 3.0.3 (GPL-3.0-or-later), a mesma base do RetroSystem PS2 2.0.21. O núcleo (libemucore.so e companhia)
// vem pronto do APK oficial da mesma versão (scripts/baixar_nucleos.py).
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.armsx2"
    compileSdk = 37
    defaultConfig {
        minSdk = 33
        consumerProguardFiles("proguard-rules.pro")
    }
    buildFeatures { buildConfig = false }   // BuildConfig.java fixo em src/main/java/com/armsx2
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

composeCompiler { includeComposeMappingFile.set(false) }

dependencies {
    api(project(":core"))
    implementation(libs.androidx.browser)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.material3)
    implementation(libs.composeIcons.fontAwesome)
    implementation(libs.composeIcons.lineAwesome)
    implementation(libs.kotlin.reflect)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.documentfile)
    implementation(libs.coil.compose)
    implementation(libs.coil.gif)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.streamWebrtc)
}
