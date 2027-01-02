import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    kotlin("multiplatform") version "2.5.0"
    `maven-publish`
}

group = "com.github.nyxiereal.glyphmind"
version = "0.4.2"

repositories { mavenCentral() }

kotlin {
    jvm { compilerOptions.jvmTarget.set(JvmTarget.JVM_21) }
    iosArm64()
    iosSimulatorArm64()
    iosX64()
    jvmToolchain(25)
    withSourcesJar(publish = false)
    targets.withType<KotlinNativeTarget>().configureEach {
        // Absolute source paths change the published klib checksum in every checkout.
        compilerOptions.freeCompilerArgs.add("-Xklib-relative-path-base=$projectDir")
    }
    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
            implementation("org.jetbrains.kotlinx:kotlinx-io-core:0.9.3")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
    }
}

tasks.register<Exec>("buildDictionaryPacks") {
    commandLine("python3", "scripts/build_packs.py")
}

tasks.register<Exec>("buildCorePack") {
    commandLine("python3", "scripts/build_core_pack.py")
}

tasks.register<Exec>("trainDetector") {
    commandLine("python3", "scripts/train_detector.py")
}

tasks.register<Exec>("checkModelAccuracy") {
    commandLine("python3", "scripts/train_detector.py", "--check")
}

publishing.publications.withType<MavenPublication>().configureEach {
    pom {
        name.set("glyphmind")
        description.set("Common Kotlin lyric romanization and local language detection")
        url.set("https://github.com/nyxiereal/glyphmind")
        licenses {
            license {
                name.set("GNU General Public License v3.0 only")
                url.set("https://www.gnu.org/licenses/gpl-3.0.html")
                distribution.set("repo")
            }
        }
        scm { url.set("https://github.com/nyxiereal/glyphmind") }
    }
}

// JitPack removes classifiers from Gradle variant URLs. Attach sources only to Maven
// and publish an unclassified copy for each native metadata URL.
gradle.projectsEvaluated {
    publishing.publications.withType<MavenPublication>().configureEach {
        artifact(tasks.named(if (name == "kotlinMultiplatform") "metadataSourcesJar" else "${name}SourcesJar"))
        artifacts.filter { it.classifier == "metadata" }.forEach { metadata ->
            artifact(metadata.file) { builtBy(metadata.buildDependencies) }
        }
    }
}

// Keep notices with the published JVM and source artifacts.
tasks.withType<Jar>().configureEach {
    from(files("LICENSE", "NOTICE.md")) { into("META-INF/glyphmind") }
    from("licenses") { into("META-INF/glyphmind/licenses") }
}
