// RepidOcr Android — build configuration.
// Single-module app: Compose UI (Kotlin) + native OCR pre/post-processing (C++/JNI)
// + ONNX Runtime inference with pluggable execution providers (CPU / XNNPACK / NNAPI).
plugins {
    id("com.android.application") version "8.13.0" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.20" apply false
    id("org.jetbrains.kotlin.plugin.serialization") version "2.2.20" apply false
}
