import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.android.kmp)
    alias(libs.plugins.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

kotlin {
    compilerOptions.freeCompilerArgs.add("-Xexpect-actual-classes")
    android {
        namespace = "org.verse.library"
        compileSdk = 37
        minSdk = 26
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }
    jvm {
        compilerOptions.jvmTarget.set(JvmTarget.JVM_17)
    }
    sourceSets {
        commonMain.dependencies {
            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)
            implementation(libs.serialization.json)
            api(libs.coroutines)
        }
        // java.io and ZIP are shared by Android and the desktop test runner.
        androidMain { kotlin.srcDir("src/jvmSharedMain/kotlin") }
        jvmMain { kotlin.srcDir("src/jvmSharedMain/kotlin") }
        jvmTest.dependencies {
            implementation(kotlin("test-junit"))
        }
    }
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspJvm", libs.room.compiler)
}

room3 {
    schemaDirectory("$projectDir/schemas")
}

val demoPack = rootProject.layout.buildDirectory.file("demo.poepack")
val jvmMainCompilation = kotlin.targets.getByName("jvm").compilations.getByName("main")
tasks.register<JavaExec>("importCorePacks") {
    group = "application"
    description = "Install both core reading editions in the local Room library"
    dependsOn("jvmMainClasses")
    classpath(jvmMainCompilation.output.allOutputs, jvmMainCompilation.runtimeDependencyFiles)
    mainClass.set("org.verse.library.ImportCorePacksKt")
    val db = providers.gradleProperty("verseDb").getOrElse("local/verse_public.db")
    val directory = rootProject.file(providers.gradleProperty("versePacks").getOrElse("packs/public"))
    args(rootProject.file(db), directory.resolve("zh-core-classics.poepack"),
        directory.resolve("en-core-classics.poepack"))
}

tasks.register<JavaExec>("importPublicPacks") {
    group = "verification"
    description = "Import every public poetry pack into a separate verification database"
    dependsOn("jvmMainClasses")
    classpath(jvmMainCompilation.output.allOutputs, jvmMainCompilation.runtimeDependencyFiles)
    mainClass.set("org.verse.library.ImportCorePacksKt")
    val packs = rootProject.fileTree("packs/public") { include("*.poepack") }
    args(rootProject.layout.buildDirectory.file("public-check/verse.db").get().asFile)
    args(packs.files.sortedBy { it.name })
}

val buildDemoPack = tasks.register<Exec>("buildDemoPack") {
    workingDir(rootDir)
    inputs.file(rootProject.file("tools/build_pack.py"))
    inputs.dir(rootProject.file("examples/demo"))
    outputs.file(demoPack)
    commandLine("python3", "tools/build_pack.py", "examples/demo", demoPack.get().asFile)
}

tasks.named<Test>("jvmTest") {
    dependsOn(buildDemoPack)
    systemProperty("verse.demo", demoPack.get().asFile.absolutePath)
}

tasks.register<JavaExec>("searchBenchmark") {
    group = "verification"
    description = "Measure 100k synthetic poems on the host JVM (not a device benchmark)."
    dependsOn("jvmTestClasses")
    classpath = tasks.named<Test>("jvmTest").get().classpath
    mainClass.set("org.verse.library.SearchBenchmarkKt")
    maxHeapSize = "256m"
}
