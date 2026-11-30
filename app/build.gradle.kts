import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseSigningFile = rootProject.file(".release-signing/signing.properties")
val releaseSigning = Properties().apply {
    if (releaseSigningFile.isFile) releaseSigningFile.inputStream().use(::load)
}
if (!releaseSigningFile.isFile && gradle.startParameter.taskNames.any {
        it.endsWith("assembleRelease", ignoreCase = true) ||
            it.endsWith("bundleRelease", ignoreCase = true)
    }) {
    error("Release signing file is missing: ${releaseSigningFile.absolutePath}")
}

android {
    namespace = "com.lilac.anime"
    compileSdk = 37

    defaultConfig {
        applicationId = "com.lilac.anime"
        minSdk = 26
        targetSdk = 37
        versionCode = 33
        versionName = "0.4.3"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    buildFeatures {
        compose = true
    }

    if (releaseSigningFile.isFile) {
        signingConfigs {
            create("lilacRelease") {
                storeFile = rootProject.file(releaseSigning.getProperty("storeFile"))
                storePassword = releaseSigning.getProperty("storePassword")
                keyAlias = releaseSigning.getProperty("keyAlias")
                keyPassword = releaseSigning.getProperty("keyPassword")
            }
        }
        buildTypes {
            getByName("release") {
                signingConfig = signingConfigs.getByName("lilacRelease")
            }
        }
    }

    packaging {
        jniLibs.pickFirsts += "lib/**/libc++_shared.so"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.fragment:fragment-ktx:1.8.9")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")
    implementation("androidx.work:work-runtime-ktx:2.10.2")
    implementation("androidx.webkit:webkit:1.15.0")


    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation:1.6.8")

    implementation("androidx.navigation:navigation-compose:2.9.4")

    implementation("io.coil-kt.coil3:coil-compose:3.3.0")
implementation("io.coil-kt.coil3:coil-network-okhttp:3.3.0")


    // Compose Foundation & Material3 최신 버전으로 통일
    implementation("androidx.compose.foundation:foundation:1.7.0") // 또는 최신 stable 버전
    implementation("androidx.compose.material3:material3:1.3.0")
    implementation("androidx.compose.material:material-ripple:1.7.0")

    // 2. 뒤에 버전 번호(:1.6.8 등)를 명시해 줍니다. (Replay10, Forward10 등 아이콘 사용 필수)
    implementation("androidx.compose.material:material-icons-extended:1.6.8")

    debugImplementation("androidx.compose.ui:ui-tooling")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    implementation("org.jsoup:jsoup:1.23.1")

    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    implementation("androidx.datastore:datastore-preferences:1.1.1")

    // Retrofit2
    implementation("com.squareup.retrofit2:retrofit:2.11.0")
    // (선택) 만약 JSON 파싱을 위해 Gson 변환기를 사용하신다면 아래 줄도 추가해 주세요.
    implementation("com.squareup.retrofit2:converter-gson:2.11.0")

    implementation("dev.jdtech.mpv:libmpv:1.0.0")
    implementation("io.github.peerless2012:ass:0.5.1")
    implementation("io.github.peerless2012:ass-kt:0.5.1")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")
    implementation("androidx.media3:media3-exoplayer:1.8.0")
    implementation("androidx.media3:media3-exoplayer-hls:1.8.0")
    implementation("androidx.media3:media3-transformer:1.8.0")
    implementation("androidx.media3:media3-ui:1.8.0")
    implementation("androidx.media3:media3-effect:1.8.0")
    implementation("com.google.ai.edge.litert:litert:2.3.2")
    implementation("com.google.ai.edge.litert:litert-npu-runtime-qualcomm:2.3.2")
    implementation("com.google.ai.edge.litert:litert-npu-runtime-mediatek:2.3.2")
    implementation("com.google.ai.edge.litert:litert-npu-runtime-google-tensor:2.3.2")
    implementation("com.qualcomm.qti:qnn-runtime:2.51.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.19.0")

    // Google Cast sender SDK
    implementation("com.google.android.gms:play-services-cast-framework:22.3.1")
    implementation("androidx.mediarouter:mediarouter:1.8.1")

}
