// O PS Vita: a tela de jogo e os botões do Vita3K+ 1.4 (5581fb1, GPL-2.0-or-later) e a parte Java da SDL 3.2 (zlib) num pacote com outro nome, para não se chocar com a
// do ARMSX2, e o que os liga ao Forja (app.forja.vita). O motor (libVita3K.so) sai de .github/workflows/nucleo-vita.yml, com os patches de nativo/vita3k.
plugins { alias(libs.plugins.android.library) }

android {
    namespace = "org.vita3k.emulator"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildFeatures { buildConfig = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":switch"))
    implementation(libs.androidx.core.ktx)
}
