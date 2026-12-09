plugins {
    id("com.android.application")
}

android {
    namespace = "mx.p10.tv"
    compileSdk = 36
    defaultConfig {
        applicationId = "mx.p10.tv"
        minSdk = 28
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }
}

dependencies {
    implementation(project(":shared"))
}
