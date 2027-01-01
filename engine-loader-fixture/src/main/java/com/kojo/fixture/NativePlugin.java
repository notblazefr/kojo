package com.kojo.fixture;

import com.kojo.engineprototype.KojoEnginePlugin;

public final class NativePlugin implements KojoEnginePlugin {
    static {
        System.loadLibrary("fixture");
    }

    private static native int nativeAnswer();

    @Override public String getEngineId() { return "dex-jni-fixture"; }
    @Override public String getEngineVersion() { return "1"; }
    @Override public int getHostApiVersion() { return 1; }
    @Override public boolean healthCheck() { return nativeAnswer() == 42; }
    @Override public void close() { }
}
