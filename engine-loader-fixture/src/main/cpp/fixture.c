// Minimal JNI fixture. The Java declaration is static native int nativeAnswer().
int Java_com_kojo_fixture_NativePlugin_nativeAnswer(void *env, void *clazz) {
    (void) env;
    (void) clazz;
    return 42;
}
