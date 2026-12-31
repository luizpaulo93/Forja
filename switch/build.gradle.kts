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
    implementation("org.tensorflow:tensorflow-lite:2.16.1")   // lê a mão na imagem da câmera (app.forja.movimento), no processador ou no chip de IA
    implementation("org.tensorflow:tensorflow-lite-gpu:2.16.1")   // ou na placa de vídeo, onde for mais rápido
    implementation("org.tensorflow:tensorflow-lite-gpu-api:2.16.1")
    implementation(project(":celular"))   // este aparelho como controle de outro
}
