plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** The version, for the TV app and the release workflow too. A release also needs release-notes/v<version>.md. */
val appVersion = "0.1.0"

android {
    namespace = "com.rigatoni534.hearth"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.rigatoni534.hearth"
        minSdk = 26
        targetSdk = 37
        versionCode = 2
        versionName = appVersion
        // The PastaPlayer it talks to (Better Together): the TV has its own.
        buildConfigField("String", "PASTAPLAYER", "\"com.rigatoni534.pastaplayer\"")
        buildConfigField("boolean", "TV", "false")
        // Where new versions are looked for.
        buildConfigField("String", "UPDATES", "\"https://api.github.com/repos/rigatoni534/Hearth/releases?per_page=10\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // Built unsigned, then signed by the build workflow (.github/workflows/build.yml).
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                it.maxHeapSize = "3g"
                it.testLogging.showStandardStreams = true
                it.testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
                // Draws the screens the way a phone does, glass and all.
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
                it.systemProperty("screens", layout.buildDirectory.dir("screens").get().asFile.path)
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.graphics.shapes)
    implementation(libs.material.kolor)
    implementation(libs.kyant.backdrop) {
        // Annotations only; the stdlib already brings a copy.
        exclude(group = "org.jetbrains", module = "annotations")
    }

    // Better Together: PastaPlayer's media session, and the colours of its covers.
    implementation(libs.androidx.media3.session)
    implementation(libs.androidx.palette)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)

    testImplementation(libs.junit)
    // Opens the real screens, without a phone.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
