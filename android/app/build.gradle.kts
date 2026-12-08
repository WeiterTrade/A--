plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Номер сборки берётся из GitHub Actions, чтобы каждая новая APK ставилась поверх старой.
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

// Client ID приложения на oauth.yandex.ru (не секрет). Задаётся в gradle.properties.
val yandexClientId = (System.getenv("YANDEX_CLIENT_ID")
    ?: project.findProperty("adisk.yandexClientId") as String? ?: "").trim()

android {
    namespace = "kz.adisk.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "kz.adisk.app"
        minSdk = 24
        targetSdk = 35
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        manifestPlaceholders["YANDEX_CLIENT_ID"] = yandexClientId
        buildConfigField("String", "YANDEX_CLIENT_ID", "\"$yandexClientId\"")
    }

    signingConfigs {
        // Общий тестовый ключ из репозитория: обновления ставятся без удаления приложения.
        // Для публикации в магазинах будет отдельный ключ из секретов GitHub.
        create("shared") {
            storeFile = rootProject.file("keystore/adisk-test.jks")
            storePassword = "adisk-test"
            keyAlias = "adisk"
            keyPassword = "adisk-test"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("shared")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("shared")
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
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")
    // Вход в Google через системное окно (выбор аккаунта и согласие на доступ к Диску)
    implementation("com.google.android.gms:play-services-auth:21.2.0")
    // Вход через Яндекс ID (в один тап, если на телефоне есть приложение Яндекса)
    implementation("com.yandex.android:authsdk:3.1.3")
}
