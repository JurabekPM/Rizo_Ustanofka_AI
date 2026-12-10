import java.net.URI

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val configuredApiUrl = providers.gradleProperty("rizoApiBaseUrl").orNull?.trimEnd('/')
val lanHost = providers.gradleProperty("rizoLanHost").orNull?.trim()
lanHost?.let { address ->
    val octets = address.split('.').map(String::toIntOrNull)
    require(address.matches(Regex("(?:[0-9]{1,3}\\.){3}[0-9]{1,3}")) &&
        octets.all { it != null && it in 0..255 } &&
        (octets[0] == 10 || (octets[0] == 192 && octets[1] == 168) ||
            (octets[0] == 172 && (octets[1] ?: 0) in 16..31))) {
        "rizoLanHost must be a private IPv4 address."
    }
    require(configuredApiUrl == null) { "Use either rizoLanHost or rizoApiBaseUrl." }
}
configuredApiUrl?.let { value ->
    val url = URI.create(value)
    require(url.scheme == "https" && url.host != null && url.userInfo == null &&
        url.query == null && url.fragment == null && '"' !in value && '\\' !in value) {
        "rizoApiBaseUrl must be an HTTPS URL without credentials, query or fragment."
    }
}

android {
    namespace = "com.example.rizoustanofkaai"
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.rizoustanofkaai"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "RIZO_API_BASE_URL", "\"${configuredApiUrl.orEmpty()}\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            val debugApiUrl = lanHost?.let { "http://$it:8788" }
                ?: configuredApiUrl ?: "http://127.0.0.1:8787"
            buildConfigField(
                "String",
                "RIZO_API_BASE_URL",
                "\"$debugApiUrl\"",
            )
        }
        release {
            optimization {
                enable = true
                packageScope = setOf("androidx.**", "kotlin.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", file("schemas").path)
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.okhttp)
    implementation(libs.journeyapps.zxing)
    implementation(libs.androidx.room.runtime)
    ksp(libs.androidx.room.compiler)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
