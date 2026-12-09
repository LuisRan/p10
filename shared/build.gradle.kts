plugins {
    id("org.jetbrains.kotlin.multiplatform") version "2.4.20"
    id("com.android.kotlin.multiplatform.library") version "9.1.1"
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
