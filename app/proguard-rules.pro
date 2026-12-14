# Keep JNI entry points (looked up by name from Kotlin Native object).
-keepclasseswithmembernames class io.github.oxygenf2.repidocr_app.ocr.Native {
    native <methods>;
}

# ONNX Runtime uses JNI internally as well.
-keep class ai.onnxruntime.** { *; }
