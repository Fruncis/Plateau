plugins {
    id("com.android.application")
    id("com.android.legacy-kapt")
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10"
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.dagger.hilt.android")
}

android {
    namespace = "com.plateau.app"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.plateau.app"
        minSdk = 28
        targetSdk = 37
        // Sale a ogni commit: Android accetta un aggiornamento solo con versionCode più alto
        versionCode = providers.exec { commandLine("git", "rev-list", "--count", "HEAD") }
            .standardOutput.asText.get().trim().toInt()
        versionName = providers.gradleProperty("versionName").getOrElse("1.0")
        // -PpalmProbe=true: build di prova che scrive sulla fotocamera se vede il palmo (mai nelle release pubblicate)
        buildConfigField("boolean", "PALM_PROBE", providers.gradleProperty("palmProbe").getOrElse("false"))
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1,LICENSE,NOTICE}"
        }
    }

    // Chiave e password in ~/.gradle/gradle.properties, mai nel repo. Senza, la release resta non firmata.
    val keystore = providers.gradleProperty("PLATEAU_KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = providers.gradleProperty("PLATEAU_KEYSTORE_PASSWORD").get()
            keyAlias = providers.gradleProperty("PLATEAU_KEY_ALIAS").get()
            keyPassword = providers.gradleProperty("PLATEAU_KEY_PASSWORD").get()
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            isDebuggable = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
        }
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all { test ->
                // Mockito/ByteBuddy on recent JDKs (Android Studio ships JDK 25)
                test.jvmArgs("-Dnet.bytebuddy.experimental=true")
            }
        }
    }

    kapt {
        correctErrorTypes = true
        includeCompileClasspath = true
        arguments {
            arg("room.schemaLocation", "$projectDir/schemas")
            arg("room.incremental", "true")
        }
    }

    // MigrationTestHelper legge gli schemi come asset: Robolectric vede solo quelli della variante debug, non del set test
    sourceSets["debug"].assets.srcDir("$projectDir/schemas")
}

dependencies {
    // Core Android
    val core_ktx_version = "1.15.0"
    val lifecycle_version = "2.8.7"
    val room_version = "2.8.5"
    val datastore_version = "1.1.1"
    val workmanager_version = "2.9.1"
    val camerax_version = "1.4.1"
    val compose_bom_version = "2024.10.00"
    val material3_version = "1.3.1"
    val serialization_version = "1.7.3"
    val okhttp_version = "4.12.0"
    val retrofit_version = "2.11.0"
    val coil_version = "2.7.0"

    // Core
    implementation("androidx.core:core-ktx:$core_ktx_version")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:$lifecycle_version")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycle_version")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:$lifecycle_version")
    implementation("androidx.lifecycle:lifecycle-livedata-ktx:$lifecycle_version")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.navigation:navigation-compose:2.8.4")

    // Compose BOM
    implementation(platform("androidx.compose:compose-bom:$compose_bom_version"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:$material3_version")
    implementation("androidx.compose.material:material-icons-extended")

    // Room Database
    implementation("androidx.room:room-runtime:$room_version")
    implementation("androidx.room:room-ktx:$room_version")
    kapt("androidx.room:room-compiler:$room_version")
    implementation("androidx.room:room-paging:$room_version")

    // Hilt DI
    val hilt_version = "2.60.1"
    implementation("com.google.dagger:hilt-android:$hilt_version")
    kapt("com.google.dagger:hilt-android-compiler:$hilt_version")
    kapt("androidx.hilt:hilt-compiler:1.2.0")
    implementation("androidx.hilt:hilt-navigation-compose:1.1.0")
    implementation("androidx.hilt:hilt-work:1.1.0")
    kapt("androidx.hilt:hilt-compiler:1.1.0")

    // DataStore
    implementation("androidx.datastore:datastore-preferences:$datastore_version")
    implementation("androidx.datastore:datastore-preferences-rxjava3:$datastore_version")
    implementation("androidx.datastore:datastore-preferences-core:$datastore_version")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:$workmanager_version")

    // CameraX
    implementation("androidx.camera:camera-core:$camerax_version")
    implementation("com.google.mediapipe:tasks-vision:1.0.0") // dalla 1.1 include LiteRT-LM (+77 MB) che qui non serve
    implementation("androidx.camera:camera-camera2:$camerax_version")
    implementation("androidx.camera:camera-lifecycle:$camerax_version")
    implementation("androidx.camera:camera-view:$camerax_version")
    implementation("androidx.camera:camera-video:$camerax_version")

    // ML Kit (Pose Detection & Segmentation), tutto sul telefono
    implementation("com.google.mlkit:pose-detection:18.0.0-beta5")
    implementation("com.google.mlkit:pose-detection-accurate:18.0.0-beta5")
    implementation("com.google.mlkit:segmentation-selfie:16.0.0-beta6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    // Serialization
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$serialization_version")

    // Networking (for optional LLM proxy)
    implementation("com.squareup.okhttp3:okhttp:$okhttp_version")
    implementation("com.squareup.retrofit2:retrofit:$retrofit_version")
    implementation("com.squareup.retrofit2:converter-kotlinx-serialization:$retrofit_version")

    // Image loading
    implementation("io.coil-kt:coil-compose:$coil_version")

    // Accompanist (insets, permissions)

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.mockito:mockito-core:5.20.0")
    testImplementation("org.mockito.kotlin:mockito-kotlin:5.1.0")
    testImplementation("androidx.arch.core:core-testing:2.2.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    testImplementation("androidx.test.espresso:espresso-core:3.6.1")
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation("androidx.room:room-testing:$room_version")
    testImplementation("androidx.work:work-testing:$workmanager_version")
    // Compose UI test su Robolectric (gesti dei grafici)
    testImplementation(platform("androidx.compose:compose-bom:$compose_bom_version"))
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    androidTestImplementation(platform("androidx.compose:compose-bom:$compose_bom_version"))
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    androidTestImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.8.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.compose.ui:ui-test-manifest")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
