import org.jetbrains.kotlin.gradle.dsl.JvmTarget
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.jassas.softpro"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.jassas.studiopro"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "2.0.0"
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }
    packaging {
        resources.excludes += setOf("META-INF/DEPENDENCIES","META-INF/LICENSE*","META-INF/NOTICE*","META-INF/*.kotlin_module","META-INF/versions/9/OSGI-INF/MANIFEST.MF")
    }
    androidResources { noCompress += "apk" }
}
val copyWebTemplate by tasks.registering(Copy::class) {
    dependsOn(":webtemplate:assembleRelease")
    from(project(":webtemplate").layout.buildDirectory.dir("outputs/apk/release"))
    include("*-unsigned.apk")
    rename { "webview-template.apk" }
    into(layout.projectDirectory.dir("src/main/assets/templates"))
}
tasks.named("preBuild") { dependsOn(copyWebTemplate) }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("com.android.tools.build:apksig:8.13.2")
    implementation("org.bouncycastle:bcprov-jdk18on:1.87")
    implementation("org.bouncycastle:bcpkix-jdk18on:1.87")
}
