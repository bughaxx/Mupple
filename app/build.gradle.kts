plugins {
    id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose")
}

val commits = providers.exec { commandLine("git", "rev-list", "--count", "HEAD"); isIgnoreExitValue = true }
    .standardOutput.asText.get().trim().toIntOrNull() ?: 1
val appVersion = providers.gradleProperty("appVersion").getOrElse("0.1.0")

android {
    namespace = "com.bughaxx.mupple"; compileSdk {
    version = release(37) {
        minorApiLevel = 2
    }
}
    defaultConfig {
        applicationId = "com.bughaxx.mupple"; minSdk = 26; targetSdk = 35
        versionCode = commits
        versionName = System.getenv("VERSION_NAME") ?: "$appVersion-dev"
    }
    signingConfigs {
        System.getenv("KEYSTORE_FILE")?.let { path ->
            create("release") {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }
    buildTypes {
        release { signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug") }
    }
    lint { checkReleaseBuilds = false }
    buildFeatures { compose = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.media3:media3-exoplayer:1.11.2")
    implementation("androidx.media3:media3-session:1.11.2")
    implementation("io.put:media3-ffmpeg-decoder:1.11.1+1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    implementation("io.github.kyant0:backdrop:2.0.2")
    implementation("androidx.compose.animation:animation")
    implementation("io.github.kyant0:shapes:1.2.1")
}