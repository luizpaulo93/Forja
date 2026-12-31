plugins {
    alias(libs.plugins.android.application)
}

// Versão do Forja: gradle -Pversao=0.1.0 -Pcodigo=1
val versao = providers.gradleProperty("versao").orElse("0.1.9")
val codigo = providers.gradleProperty("codigo").orElse("1")

android {
    namespace = "app.forja"
    compileSdk = 37
    defaultConfig {
        applicationId = "app.forja.emu"
        minSdk = 33
        targetSdk = 35
        versionCode = codigo.get().toInt()
        versionName = versao.get()
        ndk { abiFilters += "arm64-v8a" }
    }
    buildTypes {
        release {
            // Sem R8: o Peanuts acha ícones e estilos pelo nome, e os dois núcleos acham classes por JNI
            isMinifyEnabled = false
            isShrinkResources = false
            signingConfig = null   // a chave não fica no repositório: o APK é assinado fora daqui
        }
    }
    buildFeatures { buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true   // os ganchos do driver de GPU precisam existir como arquivos (libadrenotools)
            // As bibliotecas vão comprimidas no APK: o Android já as extrai ao instalar, então guardá-las sem compressão só aumentava o arquivo
            pickFirsts += listOf("**/libc++_shared.so", "**/libandroidx.graphics.path.so", "**/libjingle_peerconnection_so.so")
        }
        dex { useLegacyPackaging = true }   // comprimido também
        resources { excludes += listOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES", "META-INF/*.kotlin_module") }
    }
    androidResources { noCompress += listOf("zip", "seed", "bin") }
    lint { abortOnError = false; checkReleaseBuilds = false }
}

dependencies {
    implementation(project(":core"))
    implementation(project(":switch"))
    implementation(project(":ps2"))
    implementation(project(":retro"))
    implementation(project(":wiiu"))
    implementation(project(":dolphin"))
    implementation(project(":vita"))
    implementation(libs.coil.compose)
}
