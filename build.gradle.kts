plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "it.gm.prezzo"
    compileSdk = 34
    defaultConfig { applicationId = "it.gm.prezzo"; minSdk = 29; targetSdk = 34; versionCode = 1; versionName = "1.0" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies { implementation("androidx.work:work-runtime-ktx:2.9.1") }
