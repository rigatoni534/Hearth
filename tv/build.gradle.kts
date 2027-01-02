plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

/** Hearth for Android TV: its own homescreen in src/main, and everything it shares with the phone from the phone app's source. */
val phone = rootProject.file("app/build.gradle.kts").readText()
val appVersion = Regex("""val appVersion = "(.*)\"""").find(phone)!!.groupValues[1]
val appCode = Regex("""versionCode = (\d+)""").find(phone)!!.groupValues[1].toInt()

android {
    // The same as the phone's, so the shared code finds its R and BuildConfig.
    namespace = "com.rigatoni534.hearth"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.rigatoni534.hearth.tv"
        minSdk = 26
        targetSdk = 37
        versionCode = appCode
        versionName = appVersion
        buildConfigField("String", "PASTAPLAYER", "\"com.rigatoni534.pastaplayer.tv\"")
        buildConfigField("boolean", "TV", "true")
        // Where new versions are looked for.
        buildConfigField("String", "UPDATES", "\"https://api.github.com/repos/rigatoni534/Hearth/releases?per_page=10\"")
    }

    sourceSets {
        getByName("main") {
            java.srcDir("../app/src/main/java")
            kotlin.srcDir("../app/src/main/java")
            res.srcDir("../app/src/main/res")
            // The nature photos.
            assets.srcDir("../app/src/main/assets")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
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

    // The code a phone scans to send a picture here.
    implementation(libs.zxing.core)

    testImplementation(libs.junit)
    // Opens the real screens, without a TV.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
