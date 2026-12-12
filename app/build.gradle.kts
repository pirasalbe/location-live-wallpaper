import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlinx.kover")
    id("org.jlleitschuh.gradle.ktlint")
}

// Hard-code the major/minor version; CI fills the patch from the workflow run number.
val appMajor = 1
val appMinor = 0

/** Patch from the nearest git tag (v1.0.7), so local and F-Droid builds match the release. */
fun gitTagPatch(): String? =
    runCatching {
        val process =
            ProcessBuilder("git", "describe", "--tags", "--abbrev=0")
                .directory(rootDir)
                .redirectErrorStream(true)
                .start()
        val tag = process.inputStream.bufferedReader().readText().trim()
        if (process.waitFor() == 0) Regex("""^v?\d+\.\d+\.(\d+)$""").find(tag)?.groupValues?.get(1) else null
    }.getOrNull()

val appPatch =
    (
        System.getenv("GITHUB_RUN_NUMBER")
            ?: project.findProperty("buildNumber")?.toString()
            ?: gitTagPatch()
            ?: "0"
    ).toIntOrNull() ?: 0

// Local signing values live in gitignored keys/keystore.properties; CI uses environment variables.
val signingProps =
    Properties().apply {
        val f = rootProject.file("keys/keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }

fun signingValue(
    env: String,
    key: String,
): String? = System.getenv(env)?.takeIf { it.isNotBlank() } ?: signingProps.getProperty(key)?.takeIf { it.isNotBlank() }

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
    compileSdk = 35
    defaultConfig {
        applicationId = "com.pirasalbe.locationlivewallpaper"
        minSdk = 26
        targetSdk = 35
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
    testOptions {
        unitTests {
            // Robolectric needs the app resources and manifest.
            isIncludeAndroidResources = true
        }
    }
    androidResources {
        // Per-app language selection (Android 13+) from the values-* translation folders.
        generateLocaleConfig = true
    }
    lint {
        // Enforced: every user-visible string lives in res/values/strings.xml.
        error += listOf("HardcodedUiString", "HardcodedText", "SetTextI18n")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
// Robolectric normally downloads its Android runtime at test time; that failed on CI.
// Let Gradle resolve the exact jar and run Robolectric offline against it.
val robolectricRuntime: Configuration by configurations.creating

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.robolectric:robolectric:4.14.1")
    lintChecks(project(":lint"))
    robolectricRuntime("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7")
}

tasks.withType<Test>().configureEach {
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricRuntime.singleFile.parent)

    // The plain task runs every test (that is what CI and the build use). Filter locally with
    // -PtestCategory=unit or -PtestCategory=integration. Categories are passed by name: the
    // marker interface lives in the test source set, not on the build script classpath.
    val category = providers.gradleProperty("testCategory").orNull
    if (category != null) {
        val integration = "com.pirasalbe.locationlivewallpaper.testing.IntegrationTest"
        useJUnit {
            when (category) {
                "unit" -> excludeCategories(integration)
                "integration" -> includeCategories(integration)
                else -> error("Unknown testCategory '$category' (use unit or integration)")
            }
        }
    }
}
