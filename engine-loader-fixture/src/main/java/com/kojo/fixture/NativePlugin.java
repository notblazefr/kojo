package com.kojo.fixture;

import android.content.Context;
import com.kojo.engineprototype.KojoEngineAudio;
import com.kojo.engineprototype.KojoEnginePlugin;
import com.kojo.engineprototype.KojoEngineSession;
import java.io.File;

public final class NativePlugin implements KojoEnginePlugin {
    static {
        System.loadLibrary("fixture");
    }

    private static native int nativeAnswer();

    @Override public String getEngineId() { return "dex-jni-fixture"; }
    @Override public String getEngineVersion() { return "2"; }
    @Override public int getHostApiVersion() { return 2; }
    @Override public void initialize(Context context) { }
    @Override public boolean healthCheck() { return nativeAnswer() == 42; }
    @Override public KojoEngineSession open(File modelDirectory, String modelFile, int numThreads) {
        return new KojoEngineSession() {
            @Override public KojoEngineAudio synthesize(String text, float speed) {
                return new KojoEngineAudio(new float[] { 0.0f, 0.25f, -0.25f }, 22050);
            }
            @Override public void close() { }
        };
    }
    @Override public void close() { }
}
