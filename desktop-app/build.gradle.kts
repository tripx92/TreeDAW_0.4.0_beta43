import org.jetbrains.compose.desktop.application.dsl.TargetFormat

// TreeDAW Desktop: Compose Multiplatform (JVM) + нативное ядро libminidaw (JNI, miniaudio).
// Запуск:  ./gradlew :desktop-app:buildJni :desktop-app:run      (нужны cmake, компилятор C++20, JDK 17+; для MP3/OGG/FLAC/M4A - ffmpeg в PATH)
// Общий Compose-код берётся из app/src/main/java; Android-зависимые файлы заменены десктопными (см. exclude ниже и src/main/kotlin).
plugins {
    kotlin("jvm")
    id("org.jetbrains.compose")
}

kotlin {
    jvmToolchain(17)
    sourceSets.named("main") {
        kotlin.srcDir("../app/src/main/java")
        // Android-only: Activity, декодер MediaCodec, android.media.midi, WebView-диалоги. Десктопные замены: Desktop*.kt, Main.kt
        kotlin.exclude("com/minidaw/app/MainActivity.kt", "com/minidaw/app/AudioDecoder.kt", "com/minidaw/app/MidiInput.kt",
            "com/minidaw/app/CourseUi.kt", "com/minidaw/app/StrudelGuideUi.kt")
        resources.srcDir("../app/src/main/assets")   // learn_treedaw_*.html, strudel_guide_*.html
    }
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.foundation)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.8.1")
    implementation("org.json:json:20240303")
}

val jniBuildDir = layout.buildDirectory.dir("jni").get().asFile

val configureJni by tasks.registering(Exec::class) {
    workingDir = projectDir
    commandLine("cmake", "-S", file("../desktop").absolutePath, "-B", jniBuildDir.absolutePath, "-DTREEDAW_JNI=ON", "-DCMAKE_BUILD_TYPE=Release")
}
val buildJni by tasks.registering(Exec::class) {
    dependsOn(configureJni)
    workingDir = projectDir
    commandLine("cmake", "--build", jniBuildDir.absolutePath, "--target", "minidaw", "-j")
}

compose.desktop {
    application {
        mainClass = "com.minidaw.app.MainKt"
        // Каталог с libminidaw.so / minidaw.dll / libminidaw.dylib: по умолчанию результат :desktop-app:buildJni, либо -PjniDir=/путь
        jvmArgs("--add-opens", "kotlinx.coroutines.core/kotlinx.coroutines.internal=ALL-UNNAMED", "--add-opens", "java.base/java.lang.reflect=ALL-UNNAMED", "-Djava.library.path=" + (findProperty("jniDir")?.toString() ?: jniBuildDir.absolutePath), "-Xss4m")
        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Dmg, TargetFormat.Msi)
            packageName = "TreeDAW"
            packageVersion = "1.0.0"
        }
    }
}
