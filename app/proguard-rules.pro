# The native probe engine is reached through JNI, so its members must keep their names.
-keepclasseswithmembernames class io.github.diegocarlesso.andmtr.core.NativeProbe {
    native <methods>;
    *;
}
