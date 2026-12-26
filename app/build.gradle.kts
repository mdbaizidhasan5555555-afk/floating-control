plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
android {
    namespace = "com.baizid.floatingcontrol"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.baizid.floatingcontrol"
        minSdk = 26
        targetSdk = 34
        versionCode = 7
        versionName = "1.6"
    }
    buildTypes { release { isMinifyEnabled = false } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
}

// Boss's icon image is stored as base64 text (icon.png.b64) so it can be
// pushed as text; decode it into a generated res dir before resources merge.
val generatedIconRes = layout.buildDirectory.dir("generated/iconRes")
android.sourceSets.getByName("main").res.srcDir(generatedIconRes.get().asFile)
val decodeIcon = tasks.register("decodeIcon") {
    val b64 = layout.projectDirectory.file("src/main/assets/icon.png.b64")
    val out = generatedIconRes.get().file("drawable-nodpi/ic_launcher_img.png")
    inputs.file(b64)
    outputs.file(out)
    doLast {
        val bytes = java.util.Base64.getMimeDecoder().decode(b64.asFile.readText())
        out.asFile.parentFile.mkdirs()
        out.asFile.writeBytes(bytes)
    }
}
tasks.named("preBuild") { dependsOn(decodeIcon) }
