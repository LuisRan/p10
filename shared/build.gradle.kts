plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.kotlin.multiplatform.library")
}

kotlin {
    android {
        namespace = "mx.p10.shared"
        compileSdk = 36
        minSdk = 26
    }
    jvm()
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "OrbitaShared"
        }
    }
    sourceSets.commonTest.dependencies {
        implementation(kotlin("test"))
    }
}
