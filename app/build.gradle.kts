import org.jetbrains.kotlin.gradle.dsl.JvmTarget

import java.util.Properties



plugins {

    id("com.android.application")

    id("org.jetbrains.kotlin.android")

    id("org.jetbrains.kotlin.plugin.compose")

    id("com.google.devtools.ksp") version "2.0.21-1.0.28"

}



val localProps = Properties().apply {

    val propFile = rootProject.file("local.properties")

    if (propFile.exists()) {

        propFile.inputStream().use { load(it) }

    }

}



fun signingProp(propKey: String, envKey: String): String? =

    localProps.getProperty(propKey)?.takeIf { it.isNotBlank() }

        ?: System.getenv(envKey)?.takeIf { it.isNotBlank() }



android {

    namespace = "com.af.youtube"

    compileSdk = 35



    defaultConfig {

        applicationId = "com.af.youtube"

        minSdk = 26

        targetSdk = 35

        versionCode = 7

        versionName = "2.3.0"



        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
            isUniversalApk = true
        }
    }



    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }

    signingConfigs {

        create("release") {

            val ksPath = signingProp("af.release.storeFile", "AF_RELEASE_STORE_FILE")

            if (ksPath != null && file(ksPath).exists() && file(ksPath).length() > 0L) {

                storeFile = file(ksPath)

                storePassword = signingProp("af.release.storePassword", "AF_RELEASE_STORE_PASSWORD")

                keyAlias = signingProp("af.release.keyAlias", "AF_RELEASE_KEY_ALIAS")

                keyPassword = signingProp("af.release.keyPassword", "AF_RELEASE_KEY_PASSWORD")

            }

        }

    }



    buildTypes {

        debug {

            isDebuggable = true

            val relSign = signingConfigs.getByName("release")

            if (relSign.storeFile?.exists() == true) {

                signingConfig = relSign

            }

        }

        release {

            isMinifyEnabled = true

            isShrinkResources = true

            proguardFiles(

                getDefaultProguardFile("proguard-android-optimize.txt"),

                "proguard-rules.pro"

            )

            val relSign = signingConfigs.getByName("release")

            if (relSign.storeFile?.exists() == true) {

                signingConfig = relSign

            }

        }

    }



    compileOptions {

        sourceCompatibility = JavaVersion.VERSION_21

        targetCompatibility = JavaVersion.VERSION_21

    }

    buildFeatures {

        compose = true

        buildConfig = true

    }

    packaging {

        jniLibs {

            useLegacyPackaging = true

        }

        resources {
            excludes += listOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/LICENSE.md",
                "META-INF/LICENSE-notice.md",
                "DebugProbesKt.bin"
            )
        }

    }

}



dependencies {

    val composeBom = platform("androidx.compose:compose-bom:2024.11.00")

    implementation(composeBom)

    androidTestImplementation(composeBom)



    implementation("androidx.compose.ui:ui")

    implementation("androidx.compose.ui:ui-graphics")

    implementation("androidx.compose.material3:material3")

    implementation("androidx.compose.material:material-icons-extended")



    implementation("androidx.core:core-ktx:1.15.0")

    implementation("androidx.core:core-splashscreen:1.0.1")

    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation("androidx.activity:activity-compose:1.9.3")



    implementation("androidx.media3:media3-common:1.5.1")

    implementation("androidx.media3:media3-session:1.5.1")

    implementation("androidx.work:work-runtime-ktx:2.10.0")

    implementation("androidx.webkit:webkit:1.12.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    

    // Room Database

    val roomVersion = "2.6.1"

    implementation("androidx.room:room-runtime:$roomVersion")

    implementation("androidx.room:room-ktx:$roomVersion")

    ksp("androidx.room:room-compiler:$roomVersion")



    val youtubeDlVersion = "0.18.1"

    implementation("io.github.junkfood02.youtubedl-android:library:$youtubeDlVersion")

    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$youtubeDlVersion")



    testImplementation("junit:junit:4.13.2")

    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")

    testImplementation("androidx.work:work-testing:2.10.0")

    testImplementation("org.robolectric:robolectric:4.14.1")

    testImplementation("io.mockk:mockk:1.13.12")

    androidTestImplementation("androidx.test.ext:junit:1.2.1")

    androidTestImplementation("androidx.compose.ui:ui-test-junit4")

    androidTestImplementation("io.mockk:mockk-android:1.13.12")

    debugImplementation("androidx.compose.ui:ui-test-manifest")

}



kotlin {

    compilerOptions {

        jvmTarget.set(JvmTarget.JVM_21)

    }

}

