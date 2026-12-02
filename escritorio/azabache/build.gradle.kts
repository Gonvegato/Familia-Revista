// Azabache para Linux y Mac: tus valoraciones (juegos, libros, películas, series…), el diario y las sagas. La misma cuenta que el
// Azabache del móvil: sus fichas son los juegos y libros de la cuenta, sin copia (ver nube/ESQUEMA.md).
import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val version = "1.6.0"

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation(project(":escritorio:familia"))
    testImplementation("junit:junit:4.13.2")
    testImplementation(testFixtures(project(":nucleo")))
    // El org.json de Android (AOSP): las pruebas escriben con el mismo código del móvil y comparan (maquetas y recomendaciones)
    testImplementation(project(":escritorio:json"))
}

compose.desktop {
    application {
        mainClass = "com.gonzalo.azabache.pc.MainKt"
        jvmArgs += listOf("-Dfamilia.version=$version")
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Deb, TargetFormat.Msi)
            packageName = "Polaris"
            packageVersion = version
            description = "Tus valoraciones, en la cuenta de la familia"
            vendor = "Gonzalo"
            modules("java.net.http", "jdk.crypto.ec")
            linux { packageName = "azabache"; menuGroup = "Office"; shortcut = true; iconFile.set(project.file("icono/azabache.png")) }
            macOS { bundleID = "com.gonzalo.azabache"; iconFile.set(project.file("icono/azabache.icns")) }
            // Windows: un instalador .msi de tu usuario (no pide permiso de administrador, y por eso puede actualizarse sola), con su acceso
            // en el menú Inicio (grupo «Familia») y en el escritorio. upgradeUuid no se cambia NUNCA: es lo que hace que cada versión nueva
            // sustituya a la anterior en vez de instalarse al lado.
            windows { iconFile.set(project.file("icono/azabache.ico")); menuGroup = "Familia"; menu = true; shortcut = true; perUserInstall = true; dirChooser = false; upgradeUuid = "23E96132-F561-5C9A-96EE-E2E519F5E1BD" }
        }
    }
}

tasks.test {
    systemProperty("familia.emulador", System.getProperty("familia.emulador") ?: "http://127.0.0.1")
    systemProperty("familia.reglas", rootProject.file("nube/reglas.json").absolutePath)
    System.getProperty("capturas")?.let { systemProperty("capturas", it); outputs.upToDateWhen { false } }
    testLogging { events("failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
