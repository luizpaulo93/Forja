// O lado Switch: o código Java do Peanuts Native 0.2.3 (GPL-3.0-or-later). As bibliotecas nativas e os arquivos do empacotador vêm prontos do APK
// oficial da mesma versão (scripts/baixar_nucleos.py), porque os kits de cada jogo são assinados para essa versão exata.
plugins { alias(libs.plugins.android.library) }

android {
    namespace = "dev.peanuts.app"
    compileSdk = 37
    defaultConfig { minSdk = 33 }
    buildFeatures { buildConfig = false }   // BuildConfig.java é fixo: repete as constantes da versão oficial (ver src/main/java/dev/peanuts/app/BuildConfig.java)
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    api(project(":core"))
    implementation(project(":celular"))   // este aparelho como controle de outro
    implementation("com.google.zxing:core:3.5.3")   // só o desenho do código QR do controle por IP. Apache 2.0
}
