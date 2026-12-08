plugins { id("com.android.application") }
android {
 namespace = "com.family.remotewave"
 compileSdk { version = release(37) { minorApiLevel = 2 } }
 defaultConfig { applicationId = "com.family.remotewave"; minSdk = 26; targetSdk = 36; versionCode = 1; versionName = "0.1.0"; ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") } }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
dependencies {
 implementation("org.mozilla.geckoview:geckoview:161.0.20261130185826")
 implementation("org.nanohttpd:nanohttpd:2.3.1")
 implementation("com.google.zxing:core:3.5.3")
 testImplementation("junit:junit:4.13.2")
}
