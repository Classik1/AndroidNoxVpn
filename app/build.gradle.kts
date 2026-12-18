import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose)
}
val releaseSigning = Properties().apply {
    val localFile = rootProject.file("keystore.properties")
    if (localFile.exists()) localFile.inputStream().use { load(it) }
}

android {
    namespace = "app.nox.vpn"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.nox.vpn"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.8.2"
        val apiUrl = providers.gradleProperty("NOX_API_BASE_URL").orElse("").get()
            .replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "").replace("\r", "")
        buildConfigField("String", "API_BASE_URL", "\"$apiUrl\"")
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        ndk { abiFilters += setOf("arm64-v8a", "x86_64") }
    }
    signingConfigs {
        create("release") {
            storeFile = releaseSigning.getProperty("storeFile")?.let { rootProject.file(it) }
            storePassword = releaseSigning.getProperty("storePassword")
            keyAlias = releaseSigning.getProperty("keyAlias")
            keyPassword = releaseSigning.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        jniLibs {
            useLegacyPackaging = true
            keepDebugSymbols += setOf("**/libxray.so", "**/libtun2socks.so")
        }
    }
}

dependencies {
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":vpn"))
    implementation(project(":uikit"))
    implementation(project(":feature:main"))
    implementation(platform(libs.compose.bom))
    implementation(libs.activity.compose)
    implementation(libs.lifecycle.compose)
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.core)
    implementation(libs.compose.material3)
    implementation(libs.coroutines.android)
    testImplementation(libs.junit)
    androidTestImplementation(libs.android.junit)
    androidTestImplementation(libs.android.runner)
    androidTestImplementation(libs.coroutines.android)
}
