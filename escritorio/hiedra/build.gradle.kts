// Hiedra para Linux y Mac: tus juegos de la cuenta, y jugar a los de este ordenador (Steam, Heroic, Lutris, emuladores y tus programas),
// también en la sala (a pantalla completa y con el mando, para la tele). La misma cuenta que el Hiedra del móvil (juegos/<id>,
// tiempo/<id>~<fuente>; ver nube/ESQUEMA.md), y hace de «Tu PC» para el móvil (suite/).
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val version = "1.5.0"

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

// Los mandos: SDL 3 por LWJGL (solo su parte de mandos, sin ventanas). Las bibliotecas nativas, las del sistema en que se empaqueta
// (Linux x86-64 en Linux; Apple Silicon en el Mac)
val lwjgl = "3.4.3"
val nativas = System.getProperty("os.name").lowercase().let { if (it.contains("mac")) "natives-macos-arm64" else if (it.contains("windows")) "natives-windows" else "natives-linux" }

dependencies {
    implementation(project(":escritorio:familia"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
    implementation(platform("org.lwjgl:lwjgl-bom:$lwjgl"))
    implementation("org.lwjgl:lwjgl")
    implementation("org.lwjgl:lwjgl-sdl")
    runtimeOnly("org.lwjgl:lwjgl::$nativas")
    runtimeOnly("org.lwjgl:lwjgl-sdl::$nativas")
    testImplementation("junit:junit:4.13.2")
    testImplementation(testFixtures(project(":nucleo")))
}

compose.desktop {
    application {
        mainClass = "com.gonzalo.hiedra.pc.MainKt"
        // (en la app empaquetada del Mac la huella SHA-1 de la biblioteca nativa no coincide con la del jar; LWJGL solo lo avisa y sigue: se calla el aviso)
        jvmArgs += listOf("-Dfamilia.version=$version", "-Dorg.lwjgl.util.NoHashChecks=true")
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Msi)
            packageName = "Orion"
            packageVersion = version
            description = "Tus juegos, en la cuenta de la familia"
            vendor = "Gonzalo"
            // (jdk.unsupported: LWJGL lo necesita para los mandos)
            modules("java.net.http", "jdk.crypto.ec", "jdk.unsupported")
            linux { packageName = "hiedra"; menuGroup = "Game"; shortcut = true; iconFile.set(project.file("icono/hiedra.png")) }
            macOS { bundleID = "com.gonzalo.hiedra"; iconFile.set(project.file("icono/hiedra.icns")) }
            // Windows: un instalador .msi de tu usuario (no pide permiso de administrador, y por eso puede actualizarse sola), con su acceso
            // en el menú Inicio (grupo «Familia») y en el escritorio. upgradeUuid no se cambia NUNCA: es lo que hace que cada versión nueva
            // sustituya a la anterior en vez de instalarse al lado.
            windows { iconFile.set(project.file("icono/hiedra.ico")); menuGroup = "Familia"; menu = true; shortcut = true; perUserInstall = true; dirChooser = false; upgradeUuid = "C305AA97-6890-5013-8A9B-275469EA61EB" }
        }
    }
}

// Probar la sala de verdad (la ventana, contra el emulador de Firebase, recorrida con el teclado y con capturas de la pantalla):
// ./gradlew -PsoloEscritorio :escritorio:hiedra:probarSala -Psalida=<carpeta>   (necesita una pantalla: en un servidor, Xvfb)
tasks.register<JavaExec>("probarSala") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("com.gonzalo.hiedra.pc.ProbarSalaKt")
    systemProperty("familia.emulador", System.getProperty("familia.emulador") ?: "http://127.0.0.1")
    systemProperty("familia.reglas", rootProject.file("nube/reglas.json").absolutePath)
    systemProperty("familia.version", version)
    args(providers.gradleProperty("salida").getOrElse(layout.buildDirectory.dir("probar-sala").get().asFile.path))
}

tasks.test {
    systemProperty("familia.emulador", System.getProperty("familia.emulador") ?: "http://127.0.0.1")
    systemProperty("familia.reglas", rootProject.file("nube/reglas.json").absolutePath)
    System.getProperty("capturas")?.let { systemProperty("capturas", it); outputs.upToDateWhen { false } }
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
