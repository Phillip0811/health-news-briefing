// App 模組設定檔（Kotlin + Jetpack Compose，無額外註解處理器）
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 讀取本機 keystore.properties（若有）或 CI 環境變數，供 Release 簽章使用
val keystoreProps = Properties().apply {
    val propsFile = rootProject.file("keystore.properties")
    if (propsFile.exists()) {
        propsFile.inputStream().use { load(it) }
    }
}
val releaseKeystorePath = (keystoreProps.getProperty("storeFile") ?: System.getenv("KEYSTORE_FILE") ?: "").trim()
val releaseKeystorePassword = keystoreProps.getProperty("storePassword") ?: System.getenv("KEYSTORE_PASSWORD") ?: ""
val releaseKeyAlias = keystoreProps.getProperty("keyAlias") ?: System.getenv("KEY_ALIAS") ?: ""
val releaseKeyPassword = keystoreProps.getProperty("keyPassword") ?: System.getenv("KEY_PASSWORD") ?: ""

android {
    namespace = "tw.health20.jarvisbriefing"
    compileSdk = 35

    defaultConfig {
        applicationId = "tw.health20.jarvisbriefing"
        minSdk = 26
        targetSdk = 35
        versionCode = 21
        versionName = "1.0.20"
    }

    androidResources {
        // 避免壓縮內建 MP3 音檔，確保 MediaPlayer 在各款手機皆能穩定解碼播放
        noCompress += listOf("mp3")
    }

    signingConfigs {
        create("release") {
            if (releaseKeystorePath.isNotEmpty()) {
                val ksFile = file(releaseKeystorePath)
                if (ksFile.exists()) {
                    storeFile = ksFile
                    storePassword = releaseKeystorePassword
                    keyAlias = releaseKeyAlias
                    keyPassword = releaseKeyPassword
                }
            }
        }
    }

    buildTypes {
        release {
            // 正式版開啟程式碼與資源最佳化壓縮，並關閉偵錯模式
            isMinifyEnabled = true
            isShrinkResources = true
            isDebuggable = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            val releaseSigning = signingConfigs.getByName("release")
            if (releaseSigning.storeFile != null) {
                signingConfig = releaseSigning
            }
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
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // 媒體播放通知列樣式（支援 MediaStyle 與 MediaSession）
    implementation("androidx.media:media:1.7.0")

    // Jetpack Compose BOM 與 Material3 元件
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
