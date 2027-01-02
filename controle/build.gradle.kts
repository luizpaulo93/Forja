// Forja Controle: só a tela que faz do celular um controle, num APK pequeno para quem não quer o Forja inteiro no celular
plugins { alias(libs.plugins.android.application) }

val versao = providers.gradleProperty("versao").orElse("0.1.27.1")
val codigo = providers.gradleProperty("codigo").orElse("1")

android {
    namespace = "app.forja.controle"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.forja.controle"
        minSdk = 26
        targetSdk = 35
        versionCode = codigo.get().toInt()
        versionName = versao.get()
    }
    buildTypes {
        release {
            isMinifyEnabled = true   // do :core fica só o que o controle usa
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "regras.pro")
            signingConfig = null   // assinado fora daqui, como o Forja
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging { resources { excludes += listOf("META-INF/**") } }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies { implementation(project(":celular")) }
