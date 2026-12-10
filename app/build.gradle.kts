plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.chan.telepilot"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.chan.telepilot"
        minSdk = 26
        targetSdk = 34
        versionCode = 79
        versionName = "0.2.75.1"

        vectorDrawables {
            useSupportLibrary = true
        }

        // 只出 arm64-v8a 单包由下面 splits 控制；不要再加 ndk abiFilters，
        // 两处同时写 AGP 会在 checkSplitsConflicts 抛错（2026-11-30 首版 CI 实证）。
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a")
            isUniversalApk = false
        }
    }

    // 固定 debug 签名：keystore 提交在仓库里，每次构建签名一致，
    // 用户才能覆盖升级安装（否则 runner 每次生成不同的 debug.keystore，
    // Android 会报签名不一致拒绝安装）。与 ShellPilot / GitPilot / WatchPilot 同款做法。
    // 注意：AGP 默认已创建 debug 配置，这里用 getByName 修改，不能 create。
    // keystore 是 openssl 生成的 PKCS12（沙箱无 keytool），须显式声明 storeType。
    signingConfigs {
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            storeType = "PKCS12"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debug")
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
    packaging {
        resources {
            excludes += "META-INF/DEPENDENCIES"
            excludes += "META-INF/LICENSE*"
            excludes += "META-INF/NOTICE*"
            excludes += "META-INF/*.SF"
            excludes += "META-INF/*.DSA"
            excludes += "META-INF/*.RSA"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    // Compose UI
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    // Coroutines
    implementation("androidx.security:security-crypto:1.1.0") // 0.2.40：AI Key 本机加密存储
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // 应用内浏览器（0.2.7，Custom Tab）：链接开关开着时在应用内打开。
    implementation("androidx.browser:browser:1.8.0")

    // 二维码（0.2.8）：名片二维码生成 + 扫码加设备（CameraX 预览 + ZXing 解码，
    // 不引 ML Kit，免 Play 服务模型下载）。
    // 注意：CameraX 没有 camera-bom（2026-12-01 CI 实证：全版本 404），
    // 三个单件直接 pin 版本（1.3.4 的 AAR 已在 dl.google.com 上逐个验过存在）。
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")
    implementation("androidx.camera:camera-view:1.3.4")

    // TDLib — 第三方 Telegram 客户端核心（官方 TDLib 预编译 AAR，含 libtdjni.so）。
    // tdlib-android 0.1.3（Maven Central，内置 TDLib 1.8.71，2026-11-27 发布，VPS 实测下载解包验证）。
    // 备选是 JitPack 的 tdlibx/td 1.8.56（TDLib 1.8.56，落后约一年，暂不用）。
    implementation("io.github.tdlib-android:core:0.1.3")
    implementation("io.github.tdlib-android:ktx:0.1.3")

    // Lottie（0.2.44）：.tgs 动态贴纸 / 动态表情渲染（TGS 是 gzip 压过的 Lottie JSON，
    // 解压后用 lottie-compose 循环播放；6.4.0 已在 Maven Central 验过存在）。
    implementation("com.airbnb.android:lottie-compose:6.4.0")

    // Haze（0.2.56）：Liquid Glass 实时模糊——顶栏/底栏/悬浮按钮的玻璃底。
    // 1.1.0 已在 Maven Central 核过：AAR 存在，androidx.compose.ui/foundation
    // 1.7.5（与 BOM 2024.09.00 的 1.7.2 同 1.7 线，二进制兼容），kotlin-stdlib
    // 2.0.21（与本工程 Kotlin 2.0.20 同 2.0 线）。不用 2.x（要 Compose 1.8+ /
    // Kotlin 2.1，会把工具链顶上去；2.x 的 haze-glass 折射模块也一样拿不到）。
    // API：Modifier.haze(state) 画背景层 + Modifier.hazeChild(state, style) 画玻璃面。
    implementation("dev.chrisbanes.haze:haze-android:1.1.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
}
