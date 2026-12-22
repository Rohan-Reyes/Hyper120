// Hyper120 for GitHub, F-Droid and IzzyOnDroid. tools/build.sh builds and signs a release.
//   ./gradlew assembleGithubRelease
plugins { id("com.android.application") version "9.1.1" }

layout.buildDirectory.set(file("build/gradle"))

android {
    namespace = "com.custom.game120hz"
    compileSdk { version = release(36) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.custom.game120hz"
        minSdk = 26
        targetSdk = 36
        versionCode = 26
        versionName = "5.0"
    }

    flavorDimensions += "store"
    productFlavors {
        create("github") { dimension = "store" }
    }

    sourceSets {
        getByName("main") {
            manifest.srcFile("AndroidManifest.xml")
            java.directories.add("src")
            res.directories.add("res")
            aidl.directories.add("aidl")
        }
        getByName("test") { java.directories.add("test") }
        getByName("github") {
            java.directories.add("src-github")
            manifest.srcFile("src-github/AndroidManifest.xml")
        }
    }

    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
        }
    }

    buildFeatures { aidl = true; buildConfig = false }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    lint {
        disable += setOf("MissingTranslation", "ExtraTranslation")
        checkReleaseBuilds = false
    }
    testOptions {
        unitTests { isReturnDefaultValues = true; isIncludeAndroidResources = true }
        unitTests.all { it.maxParallelForks = 4; it.jvmArgs("--enable-native-access=ALL-UNNAMED")
            // no internet in tests: they start the real app code, which would count as installs on the live server
            for (k in listOf("http", "https")) it.jvmArgs("-D$k.proxyHost=127.0.0.1", "-D$k.proxyPort=9") }
    }
    dependenciesInfo { includeInApk = false }   // F-Droid and IzzyOnDroid reject the encrypted blob
}

base { archivesName.set("Hyper120") }

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")   // android.jar only has stubs
    testImplementation("org.robolectric:robolectric:4.16")   // opens the real screens without a phone
    // Shizuku: optional shell (uid 2000) for Live game FPS, the debloater and ADB tweaks.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
}
