plugins { id("com.android.application") }

android {
    namespace = "com.drivebridge.qa.fixture"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.drivebridge.qa.fixture"
        minSdk = 33
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
