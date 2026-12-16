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
    implementation("org.json:json:20240303")
}
sourceSets { main { kotlin.srcDir("../shared-ui/src") ; resources.srcDir("../shared-ui") } }
tasks.register<JavaExec>("apicheck") { classpath = sourceSets["main"].runtimeClasspath; mainClass.set("ApiCheckKt"); args = listOf("http://127.0.0.1:8799") }
tasks.register<JavaExec>("shots") {
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("bothost.ShotsKt")
    args = listOf(rootProject.layout.projectDirectory.dir("shots").asFile.absolutePath)
    systemProperty("java.awt.headless", "true")
}
