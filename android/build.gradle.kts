// Top-level build file.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.ksp) apply false
}

val localAppData: String? = providers.environmentVariable("LOCALAPPDATA").orNull
if (localAppData != null) {
    subprojects {
        layout.buildDirectory.set(file("$localAppData/DosisRuido-build/${project.name}"))
    }
}
