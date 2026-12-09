plugins {
    id("com.android.application")
}

android {
    namespace = "mx.p10.mobile"
    compileSdk = 36
    defaultConfig {
        applicationId = "mx.p10.mobile"
        minSdk = 28
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    implementation(project(":shared"))
    implementation("androidx.activity:activity:1.11.0")
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    implementation("com.google.zxing:core:3.5.4")
    implementation("com.google.ar:core:1.58.0")
}
