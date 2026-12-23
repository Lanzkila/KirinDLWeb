import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

group = "com.kirin"
version = "3.2.7"

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.materialIconsExtended)
    implementation(libs.compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.apache.pdfbox)
    implementation(libs.imageio.webp)
    testImplementation(kotlin("test"))
}

compose.desktop {
    application {
        mainClass = "com.kirin.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Exe, TargetFormat.Msi)
            packageName = "KirinDL"
            packageVersion = project.version.toString()
            description = "KirinDL desktop media and gallery downloader"
            vendor = "Lanzkila"
            includeAllModules = true
        }
    }
}
