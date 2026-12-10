plugins {
    id("velocompanion.android.app")
    id("velocompanion.android.compose")
}

velocompanion {
    namespace = "com.velocompanion.primary"
    applicationId = "com.velocompanion.primary"
    minSdk = 29
}

dependencies {
    // Контракт виден только через implementation (E01-REQ-15).
    implementation(project(":protocol"))
}
