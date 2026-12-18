# ML Kit discovers these classes through manifest metadata and invokes their
# constructors reflectively. The SDK keeps the class names alone on this R8 version.
-keep class com.google.mlkit.** implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
}
