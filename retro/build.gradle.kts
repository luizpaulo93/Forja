// O Super Nintendo: um hospedeiro libretro próprio (src/main/cpp) para o bsnes e o bsnes-hd, que vêm compilados do código deles (.github/workflows/nucleo-snes.yml).
plugins { alias(libs.plugins.android.library) }

android {
    namespace = "app.forja.retro"
    compileSdk = 37
    ndkVersion = "27.3.13750724"
    defaultConfig {
        minSdk = 33
        ndk { abiFilters += "arm64-v8a" }
        externalNativeBuild { cmake { arguments += listOf("-DANDROID_STL=c++_static", "-DANDROID_SUPPORT_FLEXIBLE_PAGE_SIZES=ON") } }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt") } }
    buildFeatures { buildConfig = false }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies { implementation(project(":switch")) }   // as peças de tela (PUi, Sheet, Tela) e os ajustes (app.forja.tela.Snes)
