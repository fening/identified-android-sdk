# ML Kit reads registrar names from manifest metadata and instantiates them
# reflectively. The face registrar also needs the common and vision registrars.
-keep,allowoptimization class com.google.mlkit.** implements com.google.firebase.components.ComponentRegistrar {
    public <init>();
    public java.util.List getComponents();
}
