import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    id("kotlin-parcelize")
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

configurations.all {
    exclude(group = "com.intellij", module = "annotations")
}

android {
    compileSdk = 35
    namespace = "io.github.javiewer"

    defaultConfig {
        applicationId = "io.github.javiewer"
        minSdk = 24
        targetSdk = 35
        versionCode = 28
        versionName = "3.1.0-kotlin"
    }

    signingConfigs {
        // 正式签名优先从 local.properties 读取（不进仓库）：
        //   signing.storeFile / signing.storePassword / signing.keyAlias / signing.keyPassword
        // 未配置时回退到本机调试签名，产物可直接覆盖安装现有 debug 包。
        create("release") {
            val localProps = Properties().apply {
                val file = rootProject.file("local.properties")
                if (file.exists()) file.inputStream().use { load(it) }
            }
            val storePath = localProps.getProperty("signing.storeFile")
            if (!storePath.isNullOrEmpty()) {
                storeFile = rootProject.file(storePath)
                storePassword = localProps.getProperty("signing.storePassword")
                keyAlias = localProps.getProperty("signing.keyAlias")
                keyPassword = localProps.getProperty("signing.keyPassword")
            } else {
                storeFile = rootProject.file(System.getProperty("user.home") + "/.android/debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        viewBinding = true
        compose = true
    }

    ksp {
        arg("room.schemaLocation", "$projectDir/schemas")
    }
}

dependencies {
    // AndroidX
    implementation(libs.appcompat)
    implementation(libs.cardview)
    implementation(libs.material)
    implementation(libs.palette)
    implementation(libs.constraintlayout)
    implementation(libs.swiperefreshlayout)
    implementation(libs.viewpager2)
    implementation(libs.recyclerview)
    implementation(libs.coreKtx)
    implementation(libs.activityKtx)
    implementation(libs.fragmentKtx)

    // Lifecycle + ViewModel
    implementation(libs.lifecycleViewmodelKtx)
    implementation(libs.lifecycleLivedataKtx)
    implementation(libs.lifecycleRuntimeKtx)

    // Coroutines
    implementation(libs.coroutinesCore)
    implementation(libs.coroutinesAndroid)

    // Room
    implementation(libs.roomRuntime)
    implementation(libs.roomKtx)
    ksp(libs.roomCompiler)

    // DataStore
    implementation(libs.datastorePreferences)

    // Compose
    implementation(platform(libs.composeBom))
    implementation(libs.composeUi)
    implementation(libs.composeUiToolingPreview)
    implementation(libs.composeMaterial3)
    implementation(libs.composeMaterialIconsExtended)
    implementation(libs.activityCompose)
    implementation(libs.navigationCompose)
    implementation(libs.lifecycleRuntimeCompose)
    implementation(libs.lifecycleViewmodelCompose)
    implementation(libs.hiltNavigationCompose)
    debugImplementation(libs.composeUiTooling)

    // Hilt
    implementation(libs.hiltAndroid)
    ksp(libs.hiltCompiler)

    // View (legacy - kept for XML screens still in use)
    implementation(libs.materialdrawer)

    // Glide
    implementation(libs.glide)
    ksp(libs.glideCompiler)

    // Network
    implementation(libs.retrofit)
    implementation(libs.converterGson)
    implementation(libs.retrofitKotlinxSerialization)
    implementation(libs.gson)
    implementation(libs.kotlinxSerializationJson)
    implementation(libs.jsoup)
    implementation(libs.okhttp)

    // Player
    implementation(libs.media3Exoplayer)
    implementation(libs.media3Ui)
    implementation(libs.media3Hls)

    // Crash reporting (2.3.0+ is the AndroidX build; 2.2.0 referenced the removed
    // Support library and its DefaultErrorActivity crashed with NoClassDefFoundError)
    implementation(libs.customactivityoncrash)

    // Test
    testImplementation(libs.junit)
}