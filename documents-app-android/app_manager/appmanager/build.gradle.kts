@file:Suppress("UnstableApiUsage")

import com.android.build.gradle.internal.api.BaseVariantOutputImpl
import java.io.FileInputStream
import java.io.FileWriter
import java.util.Properties

plugins {
    id("com.android.application")
    id("kotlinx-serialization")
    kotlin("android")
    kotlin("kapt")
    alias(libs.plugins.kotlin.ksp)
    alias(libs.plugins.kotlin.compose)
//    id("org.owasp.dependencycheck")
}

val withEditors: Boolean = project.findProperty("withEditors")?.toString()?.toBoolean() ?: true
val isBuildingBundle = gradle.startParameter.taskNames.any { it.lowercase().contains("bundle") }

val appId = "eu.eurooffice.documents"
// Names the APK files
val appName = "euro-office-documents"

/*
* Create a variable called keystorePropertiesFile, and initialize it to your
* keystore.properties file, in the rootProject folder.
* Example of file content:
*   storePassword=password
*   keyPassword=password
*   keyAlias=AliasInKeyStore
*   storeFile=C:/example/MyAndroidKeys.jks
*/

fun getKeystore(filePath: String): Properties {
    // Initialize a new Properties() object called keystoreProperties.
    val keystoreProperties = Properties()

    // You can place here passwords and path to keystore instead of file properties
    keystoreProperties["keyAlias"] = "<YOUR_ALIAS>"
    keystoreProperties["keyPassword"] = "<YOUR_PASSWORD>"
    keystoreProperties["storeFile"] = "<PATH_TO_KEYSTORE_FILE>"
    keystoreProperties["storePassword"] = "<KEYSTORE_PASSWORD>"

    // Get file with properties
    val keystorePropertiesFile = rootProject.file(filePath)
    // File check to exist for success script building
    if (keystorePropertiesFile.exists()) {
        // Load your keystore.properties file into the keystoreProperties object.
        keystoreProperties.load(FileInputStream(keystorePropertiesFile))
    } else {
        val writer = FileWriter(keystorePropertiesFile, false)
        keystoreProperties.store(writer, "Google keystore file")
    }

    return keystoreProperties
}

android {

    namespace = "app.editors.manager"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        manifestPlaceholders += mapOf()
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        // Releases pass the version: -PappVersionName=0.1.0-alpha.1 -PappVersionCode=10001
        versionCode = providers.gradleProperty("appVersionCode").orNull?.toInt() ?: 707
        versionName = providers.gradleProperty("appVersionName").orNull ?: "9.3.1"
        multiDexEnabled = true
        applicationId = "eu.eurooffice.documents"

        vectorDrawables {
            useSupportLibrary = true
        }

        val keystoreProperties = getKeystore("eurooffice-keystore.properties")

        manifestPlaceholders["facebookId"] = keystoreProperties["FACEBOOK_APP_ID"] as String? ?: ""
        manifestPlaceholders["dropboxKey"] = keystoreProperties["DROP_BOX_COM_CLIENT_ID"] as? String ?: ""

        buildConfigField("boolean", "IS_BETA", "false")
        // The editors are included (their settings: spelling dictionaries)
        buildConfigField("boolean", "WITH_EDITORS", withEditors.toString())
        buildConfigField("String", "RELEASE_ID", "\"" + appId + "\"")
        buildConfigField("String", "APP_NAME", "\"" + appName + "\"")
        buildConfigField("String", "COMMUNITY_ID", "\"" + keystoreProperties["COMMUNITY_ID"] + "\"")

        //Twitter
        buildConfigField(
            "String",
            "TWITTER_CONSUMER_SECRET",
            "\"" + keystoreProperties["TWITTER_CONSUMER_SECRET"] + "\""
        )
        buildConfigField("String", "TWITTER_CONSUMER_KEY", "\"" + keystoreProperties["TWITTER_CONSUMER_KEY"] + "\"")

        //Captcha
        buildConfigField(
            "String",
            "CAPTCHA_PUBLIC_KEY_INFO",
            "\"" + keystoreProperties["CAPTCHA_PUBLIC_KEY_INFO"] + "\""
        )
        buildConfigField("String", "CAPTCHA_PUBLIC_KEY_COM", "\"" + keystoreProperties["CAPTCHA_PUBLIC_KEY_COM"] + "\"")

        //Facebook
        buildConfigField("String", "FACEBOOK_APP_ID_INFO", "\"" + keystoreProperties["FACEBOOK_APP_ID_INFO"] + "\"")
        buildConfigField("String", "FACEBOOK_APP_ID", "\"" + keystoreProperties["FACEBOOK_APP_ID"] + "\"")

        //Tasks
        manifestPlaceholders["tasks"] = keystoreProperties["CUSTOM_TASKS"] as String? ?: ""

        buildConfigField("String", "PUSH_SCHEME", "\"" + "oodocuments" + "\"")
    }

    splits {
        abi {
            isEnable = !isBuildingBundle
            reset()
            // Only 64-bit ARM (Redmi Note 4 etc.): the engine libraries are huge, other ABIs triple the size
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    signingConfigs {
        // With minSdk 24 Android Gradle Plugin turns v1 (JAR) signing off by default, and Android 7
        // phones then hang on "installing". Sign debug builds with both v1 and v2.
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
        }
        create("eurooffice") {
            // The release key: from the environment (CI: EO_KEYSTORE_FILE, EO_KEYSTORE_PASSWORD,
            // EO_KEY_ALIAS, EO_KEY_PASSWORD), else from eurooffice-keystore.properties
            val keystoreFile = System.getenv("EO_KEYSTORE_FILE")
            if (keystoreFile != null) {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("EO_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("EO_KEY_ALIAS")
                keyPassword = System.getenv("EO_KEY_PASSWORD")
            } else {
                val keystoreProperties = getKeystore("eurooffice-keystore.properties")
                keyAlias = keystoreProperties["keyAlias"] as String
                keyPassword = keystoreProperties["keyPassword"] as String
                storeFile = file(keystoreProperties["storeFile"] ?: "")
                storePassword = keystoreProperties["storePassword"] as String
            }
        }
    }
    buildTypes {

        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android.txt"), "proguard-rules.pro")

            signingConfig = signingConfigs.getByName("eurooffice")
            // ABI selection is done by splits.abi (arm64-v8a only)
        }

        debug {
            isMinifyEnabled = false
            // JaCoCo report of the unit tests (createDebugUnitTestCoverageReport) for the CI's
            // coverage check
            enableUnitTestCoverage = true
            // ABI selection is done by splits.abi above (abiFilters cannot be combined with it)
        }

        applicationVariants.all {
            val variant = this
            variant.outputs
                .map { it as BaseVariantOutputImpl }
                .forEach { output ->
                    // The same name for each build of a variant, so a new build replaces the last one
                    val buildAbi = output.filters.find { it.filterType == "ABI" }?.identifier ?: "universal"
                    val buildType = if (buildType.isDebuggable) "debug" else "release"
                    val flavor = flavorName.takeIf { it.isNotEmpty() }?.let { "-$it" }.orEmpty()
                    output.outputFileName = "${appName}-${versionName}${flavor}-${buildAbi}-${buildType}.apk"
                }
        }

    }

    tasks.preBuild {
        doFirst {
            delete(fileTree(mapOf("dir" to "build", "include" to listOf("**/*.apk"))))
        }
    }


    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }

    buildFeatures {
        viewBinding = true
        compose = true
        buildConfig = true
    }

    compileOptions {
        // Android 7 (API 24): java.time (Instant, OffsetDateTime, ...) is only built in from API 26
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    bundle {
        density {
            enableSplit = true
        }
        abi {
            enableSplit = true
        }
        language {
            enableSplit = false
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        packaging {
            jniLibs {
                // Compress the native libraries inside the APK (much smaller APK; Android 7 cannot map them uncompressed anyway)
                useLegacyPackaging = true
                pickFirsts.add("lib/armeabi-v7a/libc++_shared.so")
                pickFirsts.add("lib/x86/libc++_shared.so")
                pickFirsts.add("lib/arm64-v8a/libc++_shared.so")
                pickFirsts.add("lib/x86_64/libc++_shared.so")
            }
        }
    }
    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.0.4")
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.jar"))))
    implementation(project(":core"))
    implementation(project(":core:model"))
    implementation(project(":core:database"))
    implementation(project(":core:network"))
    implementation(project(":libcompose"))
    implementation(project(":libtoolkit"))
    implementation(project(":libshared"))
    // Dynamic connection of editors
    if (withEditors) {
        val editorModules = listOf(
            ":libx2t",
            ":libeditors",
            ":libcells",
            ":libdocs",
            ":libslides",
            ":libgeditors",
            ":libgcells",
            ":libgdocs",
            ":libgslides",
            ":libsnapshot"
        )

        editorModules.forEach { modulePath ->
            try {
                implementation(project(modulePath))
                println("✅ The $modulePath editor module is enabled")
            } catch (e: UnknownProjectException) {
                println("⚠️ The $modulePath editor module is missing and will be skipped.")
            }
        }
    } else {
        println("ℹ️ Build mode without editors")
    }

    // Google libs
    implementation(libs.google.material)
    implementation(libs.google.gson)

    // Androidx
    implementation(libs.appcompat)
    implementation(libs.biometric)
    implementation(libs.fragmentKtx)

    // RecyclerView
    implementation(libs.recyclerView)
    implementation(libs.recyclerViewSelection)

    implementation(libs.cardView)
    implementation(libs.constraint)

    // Dagger
    implementation(libs.dagger)
    ksp(libs.dagger.compiler)

    // Retrofit
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.retrofit.xml) { exclude(group="xpp3", module= "xpp3" )}
    implementation(libs.retrofit.rx)
    implementation(libs.retrofit.kotlin.serialization)

    // Moxy
    implementation(libs.moxy)
    implementation(libs.moxy.material)
    implementation(libs.moxy.ktx)
    kapt(libs.moxy.compiler)

    // Kotlin
    implementation(libs.kotlin.core)
    implementation(libs.kotlin.coroutines)
    implementation(libs.kotlin.coroutines.android)
    testImplementation(libs.kotlin.coroutines.test)
    implementation(libs.kotlin.serialization.json)

    // RX
    implementation(libs.rx.java)
    implementation(libs.rx.relay)

    // Room
    implementation(libs.room.ktx)
    implementation(libs.room.runtime)
    ksp(libs.room.compiler)

    // Other
    implementation(libs.phoneNumber)
    implementation(libs.facebookLogin)
    implementation(libs.pageIndicator)
    implementation(libs.glide)
    implementation(libs.glideCompose)
    implementation(libs.photoView)
    implementation(libs.androidWorkManager)
    implementation(libs.androidCustomTabs)
    implementation(libs.hCaptcha)

    //TODO add to base module
    implementation(libs.lifecycle.viewmodel)
    implementation(libs.lifecycle.livedata)
    implementation(libs.lifecycle.runtime)

    //Compose
    implementation(libs.compose.ui)
    implementation(libs.compose.material)
    implementation(libs.compose.uiToolingPreview)
    implementation(libs.compose.navigation)
    implementation(libs.compose.livedata)
    implementation(libs.compose.constraint.layout)
    debugImplementation(libs.compose.uiTooling)

    //Jackson
    implementation(libs.jackson)
    implementation(libs.jackson.annotations)
    implementation(libs.jackson.databind)

    testImplementation(libs.junit)
    testImplementation(libs.mockk)
}

//tasks.register("copySamples") {
//    println("Copy samples")
//
//    val documentSamplesPath = "../../../document-templates/sample"
//    val documentNewPath = "../../../document-templates/new"
//
//    val assetsSamplePath = projectDir.absolutePath + "/src/main/assets/samples"
//    val assetsNewPath = projectDir.absolutePath + "/src/main/assets/templates"
//
//    if (!File(assetsSamplePath).exists()) {
//        File(assetsSamplePath).mkdirs()
//    }
//
//    if (!File(assetsNewPath).exists()) {
//        File(assetsNewPath).mkdirs()
//    }
//
//    copy {
//        from(documentSamplesPath)
//        into(assetsSamplePath)
//    }
//
//    copy {
//        from(documentNewPath)
//        into(assetsNewPath)
//    }
//}

