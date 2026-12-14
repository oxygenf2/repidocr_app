import java.security.MessageDigest

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Canonical release version lives in gradle.properties; fail loudly when absent
// instead of silently emitting a wrong build.
val appVersionName = checkNotNull(providers.gradleProperty("repidocr.versionName").orNull) {
    "repidocr.versionName is not set in gradle.properties"
}
val appVersionCode = checkNotNull(providers.gradleProperty("repidocr.versionCode").orNull?.toIntOrNull()) {
    "repidocr.versionCode is not set (or not an integer) in gradle.properties"
}

val prepareProjectLicense by tasks.registering(Sync::class) {    from(rootProject.file("LICENSE"))
    into(layout.buildDirectory.dir("generated/licenseAssets/licenses"))
    rename { "AGPL-3.0-only.txt" }
}

android {
    namespace = "io.github.oxygenf2.repidocr_app"
    compileSdk = 36
    ndkVersion = "27.0.12077973"

    defaultConfig {
        applicationId = "io.github.oxygenf2.repidocr_app"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        vectorDrawables { useSupportLibrary = true }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "x86_64")
            isUniversalApk = false
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    // Model assets are tracked with Git LFS and copied on first launch to app storage.
    sourceSets {
        getByName("main") {
            assets.srcDirs("src/main/assets")
            assets.srcDir(layout.buildDirectory.dir("generated/licenseAssets"))
        }
    }
}

tasks.named("preBuild") { dependsOn(prepareProjectLicense) }

val verifyLicenseCatalog by tasks.registering {
    val catalog = file("src/main/assets/licenses/third-party/catalog.json")
    inputs.file(catalog)
    doLast {
        val root = groovy.json.JsonSlurper().parse(catalog) as Map<*, *>
        val entries = root["artifacts"] as List<*>
        val byId = entries.associate { row ->
            val entry = row as Map<*, *>
            entry["id"] as String to entry
        }
        fun sha256(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }
        listOf("release", "debug").forEach { variant ->
            val resolved = configurations.getByName("${variant}RuntimeClasspath").resolvedConfiguration.resolvedArtifacts
            resolved.forEach {
                val entry = byId[it.moduleVersion.id.toString()]
                check(entry != null) {
                    "Missing license entry for ${it.moduleVersion.id}; run exportLicenseArtifacts and tools/update-license-notices.py"
                }
                check(entry["artifactSha256"] == sha256(it.file.readBytes())) {
                    "Dependency binary changed: ${it.moduleVersion.id}; refresh and review license evidence"
                }
            }
        }
        entries.forEach { row ->
            val entry = row as Map<*, *>
            val documents = entry["documents"] as List<*>
            check(documents.isNotEmpty()) { "No legal text for ${entry["id"]}" }
            documents.forEach { item ->
                val relative = (item as Map<*, *>)["path"] as String
                val text = file("src/main/assets/licenses/third-party/$relative")
                check(text.isFile) { "Missing legal text: $relative" }
                val sha = sha256(text.readBytes())
                check(relative == "texts/$sha.txt") { "Legal text hash mismatch: $relative" }
            }
        }
        (root["models"] as List<*>).forEach { row ->
            val model = row as Map<*, *>
            val source = file("src/main/assets/models/${model["file"]}")
            if (source.exists()) {
                check(model["sha256"] == sha256(source.readBytes())) {
                    "Model differs from reviewed license provenance: ${model["file"]}"
                }
            }
        }
    }
}
tasks.named("preBuild") { dependsOn(verifyLicenseCatalog) }

// Export resolved binary coordinates for the notice maintenance tool.
tasks.register("exportLicenseArtifacts") {
    val output = layout.buildDirectory.file("reports/licenses/artifacts.json")
    outputs.file(output)
    outputs.upToDateWhen { false }
    doLast {
        val rows = listOf("release", "debug").flatMap { variant ->
            configurations.getByName("${variant}RuntimeClasspath").resolvedConfiguration.resolvedArtifacts.map {
                mapOf("variant" to variant, "coordinate" to it.moduleVersion.id.toString(), "file" to it.file.absolutePath)
            }
        }.sortedBy { it["variant"] + it["coordinate"] }
        output.get().asFile.apply {
            parentFile.mkdirs()
            writeText(groovy.json.JsonOutput.prettyPrint(groovy.json.JsonOutput.toJson(rows)))
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    // CameraX for capture; Photo Picker (no permission) for gallery import.
    implementation("androidx.camera:camera-core:1.4.1")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    // ONNX Runtime Android: ships libonnxruntime.so per ABI and the Java/OrtSession API.
    // NNAPI and XNNPACK execution providers are compiled into this package, which is what
    // the multi-backend offload (Auto/CPU/XNNPACK/NNAPI) is built on.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.22.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
