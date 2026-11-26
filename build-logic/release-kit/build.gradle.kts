import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    `kotlin-dsl`
}

group = "releasekit"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    // AGP's public API only; the app's own AGP (same `agp` version) is on the classpath at runtime.
    compileOnly("com.android.tools.build:gradle-api:${libs.versions.agp.get()}")
}

gradlePlugin {
    plugins {
        register("releaseKitApp") {
            id = "releasekit.app"
            implementationClass = "releasekit.ReleaseKitPlugin"
        }
    }
}
