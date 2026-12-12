plugins {
    id("org.jetbrains.kotlin.jvm")
    id("org.jlleitschuh.gradle.ktlint")
}

// Lint checks run inside AGP's lint: compile against its API, never ship it.
dependencies {
    compileOnly("com.android.tools.lint:lint-api:31.5.2")
    compileOnly("com.android.tools.lint:lint-checks:31.5.2")
    testImplementation("com.android.tools.lint:lint-tests:31.5.2")
    testImplementation("junit:junit:4.13.2")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

// The local JDK is newer than 17; align Kotlin with the Java target above.
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    kotlinOptions.jvmTarget = "17"
}
