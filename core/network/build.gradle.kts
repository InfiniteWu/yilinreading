plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "top.jorinedu.yilinreading.core.network"
    compileSdk = libs.versions.compileSdk.get().toInt()
    compileSdkMinor = libs.versions.compileSdkMinor.get().toInt()

    defaultConfig {
        minSdk = libs.versions.minSdk.get().toInt()
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    api(project(":core:common"))
    api(project(":core:model"))
    api(libs.ktor.client.core)
    api(libs.ktor.client.okhttp)

    testImplementation(libs.junit)
}
