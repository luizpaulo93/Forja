plugins { `java-library` }

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation("org.tukaani:xz:1.10")
    implementation("org.apache.commons:commons-compress:1.28.0")   // jogos dentro de .7z
    testImplementation(libs.junit)
    // só Controles.java usa o Android (InputDevice, KeyEvent); o resto daqui é Java puro, e os testes não precisam dele
    compileOnly(files(File(System.getenv("ANDROID_HOME") ?: System.getenv("ANDROID_SDK_ROOT") ?: "/", "platforms").listFiles().orEmpty()
        .filter { it.name.matches(Regex("android-3[4-9].*")) && File(it, "android.jar").isFile }.minByOrNull { it.name }?.let { File(it, "android.jar") } ?: error("Falta uma plataforma do Android no SDK")))
}
