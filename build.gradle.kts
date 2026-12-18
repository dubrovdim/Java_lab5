import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    java
    application
    alias(libs.plugins.kotlin.jvm)
}

group = "ua.kpi.comsys"
version = "1.0"

repositories {
    mavenCentral()
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_25)
        freeCompilerArgs.add("-Xjspecify-annotations=strict")
    }
}

dependencies {
    implementation(libs.jspecify)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.jdk8)
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}

application {
    mainClass.set("ua.kpi.comsys.java.HybridApp")
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(25)
    options.encoding = "UTF-8"
}

tasks.test {
    useJUnitPlatform()
}

val verifyBytecode by tasks.registering {
    dependsOn(tasks.classes)
    doLast {
        for (language in listOf("java", "kotlin")) {
            val classFiles = layout.buildDirectory
                .dir("classes/$language/main").get().asFile
                .walkTopDown().filter { it.isFile && it.extension == "class" }.toList()
            check(classFiles.isNotEmpty()) { "No compiled $language classes found" }
            for (classFile in classFiles) {
                val majorVersion = classFile.inputStream().buffered().use { stream ->
                    val header = stream.readNBytes(8)
                    check(header.size == 8)
                    ((header[6].toInt() and 0xff) shl 8) or (header[7].toInt() and 0xff)
                }
                check(majorVersion == 69) { "${classFile.name}: major version $majorVersion, expected 69" }
            }
            println("$language: ${classFiles.size} classes, major version: 69")
        }
    }
}

tasks.check {
    dependsOn(verifyBytecode)
}
