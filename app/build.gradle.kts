import com.android.build.api.variant.impl.VariantOutputImpl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room)
    alias(libs.plugins.roborazzi)
}

// gradle.properties is the single source of truth for the app's version. VERSION_NAME carries a
// trailing `# x-release-please-version` marker that release-please's generic updater rewrites;
// Java properties do not treat an inline `#` as a comment, so it is stripped here.
val versionNameProperty = (project.findProperty("VERSION_NAME") as String)
    .substringBefore("#")
    .trim()

// The version code is derived from the version name, never set by hand: major * 10000 +
// minor * 100 + patch (0.3.0 is 300), by buildSrc's VersionCode (docs/adr/0003). A version the
// scheme cannot represent fails the build rather than producing a wrong code. The release guard
// (.github/scripts/check_version_code.py) checks each release's code is above the previous one.
val derivedVersionCode = VersionCode.fromVersionName(versionNameProperty)

// Release signing comes from environment variables only, never a committed file or a Gradle
// property (docs/adr/0002). ANDROID_KEYSTORE_PATH is the path of the keystore a workflow decodes
// from the ANDROID_KEYSTORE_BASE64 secret; the other three are secrets of the same names. When any
// of the four is missing (a local build, a fork PR, a mis-wired workflow) no `release` signing
// config is created and the release build type is left UNSIGNED, never debug-signed: an unsigned
// APK cannot be installed and so cannot be mistaken for a release, while a debug-signed one would
// install and only fail at the next upgrade.
val releaseKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
val releaseKeystorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val releaseKeyAliasPassword = System.getenv("ANDROID_KEY_ALIAS_PASSWORD")
val hasReleaseSigningConfig = !releaseKeystorePath.isNullOrBlank() &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyAliasPassword.isNullOrBlank()

android {
    namespace = "com.derekwinters.vocabulary"
    compileSdk = 36

    defaultConfig {
        // The application ID must match the Play Console registration and can never change after
        // the first Play upload. It is deliberately different from `namespace`, which
        // only names the Kotlin package of R and BuildConfig. No applicationIdSuffix: debug and
        // release share this ID.
        applicationId = "io.github.derekwinters.simple_vocabulary_android"
        minSdk = 26
        targetSdk = 36
        versionCode = derivedVersionCode
        versionName = versionNameProperty
    }

    signingConfigs {
        if (hasReleaseSigningConfig) {
            create("release") {
                storeFile = file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyAliasPassword

                // Every signature scheme stated rather than defaulted, as in the sibling repos:
                // AGP would drop v1 for minSdk >= 24, and a scheme set nothing states is one a
                // toolchain upgrade can change silently. The app is sideloaded, through installers
                // AGP knows nothing about.
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Signed with the stable release key when its inputs are present; otherwise left
            // unsigned on purpose, never debug-signed (docs/adr/0002).
            if (hasReleaseSigningConfig) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        // BuildConfig.APPLICATION_ID is what ApplicationIdTest checks.
        buildConfig = true
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged resources and manifest (store screenshots).
            isIncludeAndroidResources = true
            all {
                // The store screenshots are drawn through Robolectric's hardware renderer rather
                // than View#draw, so graphics layers, clips and shadows render as they do on a
                // phone (docs/spec/store-listing.md). Other unit tests draw nothing.
                it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            }
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

// Room exports its schema here so schema changes are reviewable in PRs. Commit app/schemas/.
room {
    schemaDirectory("$projectDir/schemas")
}

// Store screenshots (docs/spec/store-listing.md): Roborazzi reads and writes the reference images
// in fastlane supply's folder, so `verifyRoborazziDebug` (what CI runs) compares against the
// committed images and fails on a changed or missing one. Its actual and _compare images go to
// app/build/outputs/roborazzi/. `recordRoborazziDebug` runs only when a person asks: locally, or
// through the `record-store-screenshots` label (record-store-screenshots.yml, STORE-SHOT-009).
// The store icon (StoreArtTest) and feature graphic (FeatureGraphicTest) live one folder up, in
// images/; those tests write and compare them themselves in the mode these tasks set
// (STORE-ICON-004).
roborazzi {
    outputDir.set(rootProject.layout.projectDirectory.dir("fastlane/metadata/android/en-US/images/phoneScreenshots"))
}

// Every variant's APK is named `simple-vocabulary-<versionName>-<buildType>.apk`, so workflows can
// glob app/build/outputs/apk/<buildType>/*.apk. outputFileName lives only on the internal
// VariantOutputImpl, hence the cast (same approach as the sibling Android repos).
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            if (output is VariantOutputImpl) {
                output.outputFileName.set("simple-vocabulary-$versionNameProperty-${variant.buildType}.apk")
            }
        }
    }
}

tasks.withType<Test>().configureEach {
    // StoreArtTest and FeatureGraphicTest compare the committed store icon and feature graphic
    // (STORE-ICON-004), which lie outside Roborazzi's folder, so they are declared as inputs: a
    // change to either re-runs the tests instead of leaving them up to date.
    inputs.files(
        rootProject.file("fastlane/metadata/android/en-US/images/icon.png"),
        rootProject.file("fastlane/metadata/android/en-US/images/featureGraphic.png"),
    ).withPropertyName("storeImages").withPathSensitivity(PathSensitivity.RELATIVE)
    // The screen gallery (docs/spec/screenshots.md, SCREENS-004) is compared against the images
    // committed in docs/screens/, also outside Roborazzi's folder, and its page is read by
    // ScreenGalleryPageTest (SCREENS-007).
    inputs.files(rootProject.fileTree("docs/screens"))
        .withPropertyName("screenGallery").withPathSensitivity(PathSensitivity.RELATIVE)
    testLogging {
        events("passed", "failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showCauses = true
        showStackTraces = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.kotlinx.coroutines.android)
    // The word list (docs/spec/words.md) and Room's list columns are JSON.
    implementation(libs.kotlinx.serialization.json)
    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    testImplementation(libs.robolectric)
    testImplementation(libs.roborazzi)
    // The compose test rule's host activity (debug builds; the store screenshot test registers it
    // itself for release unit tests).
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}
