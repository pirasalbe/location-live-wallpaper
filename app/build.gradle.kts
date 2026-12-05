import java.util.Properties

plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }

// Hard-code the major/minor version; CI fills the patch from the workflow run number.
val appMajor = 1
val appMinor = 0
val appPatch = (System.getenv("GITHUB_RUN_NUMBER")
    ?: project.findProperty("buildNumber")?.toString()
    ?: "0").toIntOrNull() ?: 0

// Local signing values live in gitignored keys/keystore.properties; CI uses environment variables.
val signingProps = Properties().apply {
    val f = rootProject.file("keys/keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(env: String, key: String): String? =
    System.getenv(env)?.takeIf { it.isNotBlank() } ?: signingProps.getProperty(key)?.takeIf { it.isNotBlank() }

val signingKeyFile = signingValue("SIGNING_KEY_FILE", "storeFile")
val signingStorePassword = signingValue("SIGNING_STORE_PASSWORD", "storePassword")
val signingKeyAlias = signingValue("SIGNING_KEY_ALIAS", "keyAlias")
val signingKeyPassword = signingValue("SIGNING_KEY_PASSWORD", "keyPassword")
val signingStoreFile = signingKeyFile?.let { rootProject.file(it) }
val signingValues = listOf(signingKeyFile, signingStorePassword, signingKeyAlias, signingKeyPassword)
val hasSigning = signingValues.all { !it.isNullOrBlank() }
require(signingValues.none { !it.isNullOrBlank() } || hasSigning) {
    "Set all signing variables (SIGNING_KEY_FILE, SIGNING_STORE_PASSWORD, SIGNING_KEY_ALIAS, " +
        "SIGNING_KEY_PASSWORD) or none of them."
}

android {
    namespace = "com.pirasalbe.locationlivewallpaper"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.pirasalbe.locationlivewallpaper"
        minSdk = 26; targetSdk = 34
        versionCode = appMajor * 10_000_000 + appMinor * 100_000 + appPatch
        versionName = "$appMajor.$appMinor.$appPatch"
    }
    signingConfigs {
        if (hasSigning) {
            create("release") {
                storeFile = signingStoreFile
                storePassword = signingStorePassword
                this.keyAlias = signingKeyAlias
                this.keyPassword = signingKeyPassword
            }
        }
    }
    buildTypes {
        getByName("release") {
            if (hasSigning) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = false
        }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
}
