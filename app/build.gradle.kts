plugins { id("com.android.application") }
android {
    namespace = "dev.vertice.assistant"
    compileSdk = 35
    defaultConfig {
        applicationId = "dev.vertice.assistant"
        minSdk = 33
        targetSdk = 34
        versionCode = 8
        versionName = "0.8.0"
        testInstrumentationRunner = "dev.vertice.assistant.VoiceProbe"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    testOptions { unitTests.isReturnDefaultValues = false }
    packaging { resources.excludes += setOf("META-INF/LICENSE*", "META-INF/NOTICE*", "META-INF/DEPENDENCIES") }
}
dependencies {
    implementation("net.java.dev.jna:jna:5.18.1@aar")
    implementation("com.alphacephei:vosk-android:0.3.75@aar")
    implementation("com.google.mediapipe:tasks-genai:0.10.24")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
