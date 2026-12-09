import java.net.URI
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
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
        buildConfigField("boolean", "RIZO_USE_LOCAL_NETWORK", "false")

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
            buildConfigField("boolean", "RIZO_USE_LOCAL_NETWORK", (lanHost != null).toString())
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

abstract class RizoDebugNetworkConfig : DefaultTask() {
    @get:Input
    abstract val allowedHost: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun generate() {
        val extraDomain = allowedHost.get().takeIf(String::isNotEmpty)?.let { "<domain>$it</domain>" }.orEmpty()
        val file = outputDirectory.file("xml/debug_network_security_config.xml").get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            <network-security-config>
                <domain-config cleartextTrafficPermitted="true">
                    <domain>127.0.0.1</domain>
                    $extraDomain
                </domain-config>
            </network-security-config>
            """.trimIndent()
        )
    }
}

androidComponents {
    onVariants(selector().withBuildType("debug")) { variant ->
        val config = tasks.register<RizoDebugNetworkConfig>("generateRizoDebugNetworkConfig") {
            allowedHost.set(lanHost.orEmpty())
            outputDirectory.set(layout.buildDirectory.dir("generated/rizoDebugNetwork"))
        }
        variant.sources.res?.addGeneratedSourceDirectory(config, RizoDebugNetworkConfig::outputDirectory)
    }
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
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
