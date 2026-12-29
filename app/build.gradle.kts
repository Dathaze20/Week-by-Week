plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// version.txt is the one place a version is written. 1.2.3 becomes versionCode 10203.
val appVersionName: String = rootProject.file("version.txt").readText().trim()
val appVersionCode: Int = appVersionName.split(".").map { it.toInt() }
    .also { require(it.size == 3 && it[1] < 100 && it[2] < 100) { "version.txt must look like 1.2.3" } }
    .let { (major, minor, patch) -> major * 10000 + minor * 100 + patch }

android {
    namespace = "io.github.dathaze20.weekbyweek"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.github.dathaze20.weekbyweek" // Permanent. Changing it makes a different app.
        minSdk = 28
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersionName
    }

    signingConfigs {
        // The release key lives only in GitHub Secrets. The release workflow passes its path in.
        System.getenv("RELEASE_KEYSTORE_PATH")?.let { store ->
            create("release") {
                storeFile = file(store)
                storePassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = "weekbyweek"
                keyPassword = System.getenv("RELEASE_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // Installs beside the real app instead of over it, so testing never touches real history.
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-test"
            resValue("string", "app_name", "Week by Week Test")
        }
        release {
            isMinifyEnabled = false
            // No fallback key on purpose: without the secret there is no signed release.
            signingConfig = signingConfigs.findByName("release")
            resValue("string", "app_name", "Week by Week")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        resValues = true
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            it.systemProperty("roborazzi.test.record", "true")
            System.getProperty("screens")?.let { only -> it.systemProperty("screens", only) } // -Dscreens=today,dose runs just those
            it.maxHeapSize = "2g"
            it.maxParallelForks = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
            // Robolectric fetches its Android image itself; let it use the machine's proxy settings.
            listOf("https.proxyHost", "https.proxyPort", "javax.net.ssl.trustStore").forEach { key ->
                System.getProperty(key)?.let { value -> it.systemProperty(key, value) }
            }
        }
    }
}

// Every database version's shape is kept in git, so updates can be tested against old data.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.work.runtime)
    implementation(libs.androidx.health.connect)
    implementation(libs.kotlinx.serialization.json)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.foundation)
    implementation(libs.androidx.material3)

    // An empty screen for tests to draw in. Test builds only.
    debugImplementation(platform(libs.androidx.compose.bom))
    debugImplementation(libs.androidx.ui.test.manifest)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    testImplementation(libs.roborazzi.compose)
    testImplementation(libs.json) // The real org.json; plain unit tests only get throwing stubs.
}
