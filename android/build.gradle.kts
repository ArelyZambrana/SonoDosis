// Top-level build file.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.ksp) apply false
}

// La carpeta del proyecto está en OneDrive, que bloquea archivos mientras sincroniza y rompe
// el build ("Unable to delete directory"). Si existe LOCALAPPDATA, la salida del build va ahí.
val localAppData: String? = providers.environmentVariable("LOCALAPPDATA").orNull
if (localAppData != null) {
    subprojects {
        layout.buildDirectory.set(file("$localAppData/DosisRuido-build/${project.name}"))
    }
}
