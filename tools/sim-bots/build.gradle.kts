import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// tools:sim-bots — plays whole seasons and years with bot players on the real engine (core:sim) and checks
// the results against the design doc's Balancing targets. Runs in CI: `./gradlew :tools:sim-bots:run`.
// `--args="world ..."` plays the scenario files in scenarios/ (many players on one engine).
plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
    application
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

dependencies {
    implementation(projects.core.sim)
    implementation(projects.core.ai)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
}

application {
    mainClass = "com.creativegrpcx.cutetownlife.tools.simbots.MainKt"
}

// Failed assertions print expected and actual in the console (CI's log), e.g. a moved save hash.
tasks.test {
    testLogging {
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        events("failed")
    }
}
