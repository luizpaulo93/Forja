// O celular como controle: a tela e a conversa com o aparelho onde o jogo roda. Entra no Forja e no Forja Controle, o APK pequeno (:controle). Em Java, para o pequeno
// não levar mais nada junto
plugins { alias(libs.plugins.android.library) }

android {
    namespace = "app.forja.celular"
    compileSdk = 37
    defaultConfig { minSdk = 26 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies { implementation(project(":core")) }
