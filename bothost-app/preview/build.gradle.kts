plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}
kotlin { jvmToolchain(21) }
dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.foundation)
}
sourceSets { main { kotlin.srcDir("../shared-ui/src") ; resources.srcDir("../shared-ui") } }
tasks.register<JavaExec>("shots") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("bothost.ShotsKt")
    args = listOf(rootProject.layout.projectDirectory.dir("shots").asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
}
