import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// tools:atlas — builds the sprite atlas from the purchased packs and our own art (CTL-401), and verifies a built
// atlas folder when the app fetches it (`:composeApp:fetchAtlas` runs this tool's `fetch`). Writes only outside
// the repo (or under a build/ folder): pack art and anything made from it never goes into git.
//   ./gradlew :tools:atlas:run --args="build --packs <dir> --our-art <png> --out <dir>"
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
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
}

application {
    mainClass = "com.creativegrpcx.cutetownlife.tools.atlas.MainKt"
}

// Relative paths in --args (and the default JSON inputs under docs/design/atlas/) resolve from the repo root.
tasks.named<JavaExec>("run") {
    workingDir = rootDir
}

// The map check (CTL-911): docs/design/maps against docs/design/maps/needs.json; fails on errors.
//   ./gradlew :tools:atlas:mapcheck
tasks.register<JavaExec>("mapcheck") {
    group = "verification"
    description = "Checks the maps against what the game needs of them (needs.json)."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass = "com.creativegrpcx.cutetownlife.tools.atlas.MainKt"
    args("mapcheck")
    workingDir = rootDir
}

// Tests read the repo's sprite lists (docs/design/atlas/) and draw their own fixture images.
// Their temp folders stay under build/ (git-ignored), never next to the system's.
tasks.test {
    systemProperty("repoRoot", rootDir.path)
    // A fixture build holds every creator sheet in all its colours (CTL-610): about 600 MB of pixels.
    maxHeapSize = "2g"
    val tmp = layout.buildDirectory.dir("tmp/test-files").get().asFile
    doFirst { tmp.mkdirs() }
    systemProperty("java.io.tmpdir", tmp.path)
}

// CI's quick checks run `desktopTest`; this JVM module answers to the same name so its tests run there too.
tasks.register("desktopTest") {
    group = "verification"
    dependsOn(tasks.named("test"))
}
