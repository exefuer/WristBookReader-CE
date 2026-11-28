plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    id("cc.star0.wear.lib.cnwearoverlay")
}

android {
    namespace = "com.exefuer.textreader"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.exefuer.textreader"
        minSdk = 29
        targetSdk = 29
        versionCode = 4
        versionName = "KitKat"

    }

    buildTypes {
        release {
            // 开启 R8 代码压缩/混淆 + 资源压缩，减小安装包体积
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    // wear-sdk 设为可选，避免手机因缺少该共享库而无法安装
    useLibrary("wear-sdk", false)
    buildFeatures {
        compose = true
    }
    lint {
        // targetSdk 29 仅用于 legacy 存储兼容（侧载分发，非上架用途）；
        // 关闭 Play 上架相关检查，避免 lintVitalRelease 阻断 release 构建
        disable += "ExpiredTargetSdkVersion"
    }
}

dependencies {
    // 腕启小组件协议库（来自桌面 widget-api-release.aar，已复制到 app/libs）
    implementation(files("libs/widget-api-release.aar"))
    // 轻量级嵌入式 HTTP 服务器
    implementation("org.nanohttpd:nanohttpd:2.3.1")
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
// 二维码生成
    implementation("com.google.zxing:core:3.5.3")
    implementation(libs.play.services.wearable)
    implementation(platform(libs.compose.bom))
    implementation(libs.ui)
    implementation(libs.ui.graphics)
    implementation(libs.ui.tooling.preview)
    implementation(libs.compose.material3)
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui.tooling)
    implementation(libs.wear.tooling.preview)
    implementation(libs.activity.compose)
    implementation(libs.core.splashscreen)
    implementation(libs.tiles)
    implementation(libs.protolayout)
    implementation(libs.protolayout.material3)
    implementation(libs.guava)
    implementation(libs.tiles.tooling.preview)
    implementation(libs.watchface.complications.data.source.ktx)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.ui.test.junit4)
    debugImplementation(libs.ui.tooling)
    debugImplementation(libs.ui.test.manifest)
    debugImplementation(libs.tiles.renderer)
    debugImplementation(libs.tiles.tooling)
}