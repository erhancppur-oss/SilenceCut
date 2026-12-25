import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// Release signing: keystore.properties (git-ignored) - same upload key as the other Maximasoft apps.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

// Google's official AdMob TEST ids (debug builds).
val testAppId = "ca-app-pub-3940256099942544~3347511713"
val testBanner = "ca-app-pub-3940256099942544/9214589741"
val testInterstitial = "ca-app-pub-3940256099942544/1033173712"

// Real ids of the "SilenceCut" AdMob app (release builds).
val realAppId = "ca-app-pub-1210933263813150~3771652522"
val realBanner = "ca-app-pub-1210933263813150/8421343972"
val realInterstitial = "ca-app-pub-1210933263813150/6206244177"

android {
    namespace = "com.maximasoft.silencecut"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.maximasoft.silencecut"
        minSdk = 29 // Ogg/Opus (WhatsApp voice notes) in MediaExtractor + MediaStore RELATIVE_PATH
        targetSdk = 36
        versionCode = 2
        versionName = "1.0.1"
    }

    // Starts in the phone's language; also listed in Android 13+ "App languages".
    androidResources {
        generateLocaleConfig = true
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            manifestPlaceholders["admobAppId"] = testAppId
            buildConfigField("String", "AD_BANNER", "\"$testBanner\"")
            buildConfigField("String", "AD_INTERSTITIAL", "\"$testInterstitial\"")
        }
        release {
            manifestPlaceholders["admobAppId"] = realAppId
            buildConfigField("String", "AD_BANNER", "\"$realBanner\"")
            buildConfigField("String", "AD_INTERSTITIAL", "\"$realInterstitial\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePropsFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.icons.extended)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.activity.compose)
    implementation(libs.core.ktx)
    implementation(libs.lifecycle.runtime.compose)
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.service)
    implementation(libs.navigation.compose)
    implementation(libs.coroutines.android)

    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)

    implementation(libs.play.services.ads)
    implementation(libs.ump)
    // Play flags the old androidx.fragment 1.1.0 / work 2.7.0 that play-services-ads pulls in
    implementation(libs.fragment)
    implementation(libs.work.runtime)

    testImplementation(libs.junit)
}
