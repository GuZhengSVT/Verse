plugins {
    alias(libs.plugins.application)
    alias(libs.plugins.compose)
}

// Experimental imports have a separate application id, database and output directory.
val sqliteSandbox = providers.gradleProperty("verseSqliteSandbox").orNull == "true"

if (sqliteSandbox) layout.buildDirectory.set(layout.projectDirectory.dir("build/sqliteSandbox"))

android {
    namespace = "org.verse.app"
    compileSdk = 37
    defaultConfig {
        applicationId = "org.verse.app"
        minSdk = 26
        targetSdk = 37
        versionCode = 12
        versionName = "0.2.1-dev"
    }

    if (sqliteSandbox) {
        defaultConfig.applicationIdSuffix = ".sandbox"
        defaultConfig.testInstrumentationRunner = "org.verse.app.SqliteDeviceRun"
        sourceSets.getByName("androidTest").kotlin.directories.add("src/sqliteDeviceTest/kotlin")
        sourceSets.getByName("debug").manifest.srcFile("src/sqliteSandbox/AndroidManifest.xml")
        sourceSets.getByName("release").manifest.srcFile("src/sqliteSandbox/AndroidManifest.xml")
    }
    ndkVersion = "28.2.13676358"
    externalNativeBuild.cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "3.22.1"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "sqlite-rules.pro")
        }
    }
    buildFeatures { compose = true }
    bundle { language { enableSplit = false } }
    lint { checkDependencies = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(project(":library"))
    implementation(libs.serialization.json)
    implementation(libs.okhttp)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.runtime)
    implementation(libs.lifecycle.viewmodel)
    testImplementation(kotlin("test-junit"))
}
