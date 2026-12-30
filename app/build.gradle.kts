plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.headachediary"
    compileSdk = 35

    // Never put messaging credentials into the downloadable Android client.
    fun javaString(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"").replace("\r", "").replace("\n", "\\n") + "\""
    val releaseNotes = rootProject.file("RELEASE_NOTES.md").takeIf { it.exists() }?.readText()?.trim().orEmpty()

    defaultConfig {
        applicationId = "com.headachediary.opensource"
        minSdk = 26
        targetSdk = 35
        versionCode = (System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1).also {
            require(it in 1..65534) { "Version code must be a positive independent Open Source build number" }
        }
        versionName = "0.3.$versionCode"

        buildConfigField("String", "RELEASE_NOTES", javaString(releaseNotes))
        // Compatibility placeholders until the public/relay update client is implemented.
        buildConfigField("String", "TG_BOT_TOKEN", javaString(""))
        buildConfigField("String", "TG_UPDATES_CHAT", javaString(""))
        buildConfigField("String", "TG_FEEDBACK_CHAT", javaString(""))
    }

    // Release signing is provided only by the protected environment.
    // Without explicit configuration, assembleRelease cannot use the historical checked-in key.
    signingConfigs {
        create("release") {
            val path = System.getenv("SIGNING_STORE_FILE")
            if (!path.isNullOrBlank()) {
                storeFile = file(path)
                storePassword = requireNotNull(System.getenv("SIGNING_STORE_PASSWORD"))
                keyAlias = requireNotNull(System.getenv("SIGNING_KEY_ALIAS"))
                keyPassword = requireNotNull(System.getenv("SIGNING_KEY_PASSWORD"))
            }
        }
    }

    buildTypes {
        // Debug builds use the ordinary ephemeral SDK debug keystore, never the release identity.
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("androidx.glance:glance-appwidget:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.documentfile:documentfile:1.0.1")
}
