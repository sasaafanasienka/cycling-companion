plugins {
    id("velocompanion.android.app")
    id("velocompanion.android.compose")
}

velocompanion {
    namespace = "com.velocompanion.companion"
    applicationId = "com.velocompanion.companion"
    minSdk = 26
}

dependencies {
    // Контракт виден только через implementation (E01-REQ-15).
    implementation(project(":protocol"))
}
