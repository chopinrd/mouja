plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}

// The project lives in OneDrive, which locks build files while syncing.
// Keep build output in a local (non-synced) folder instead.
System.getenv("LOCALAPPDATA")?.let { local ->
    allprojects {
        layout.buildDirectory.set(file("$local/MoujaBuild/${project.name}"))
    }
}
