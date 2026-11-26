import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// tools:sim-bots — plays whole seasons and years with bot players on the real engine (core:sim) and checks
// the results against the design doc's Balancing targets. Runs in CI: `./gradlew :tools:sim-bots:run`.
plugins {
    alias(libs.plugins.kotlin.jvm)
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
    testImplementation(libs.kotlin.test)
}

application {
    mainClass = "com.creativegrpcx.cutetownlife.tools.simbots.MainKt"
}
