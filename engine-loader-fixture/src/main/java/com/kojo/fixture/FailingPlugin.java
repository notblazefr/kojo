package com.kojo.fixture;

import android.content.Context;
import com.kojo.engineprototype.KojoEnginePlugin;
import com.kojo.engineprototype.KojoEngineSession;
import java.io.File;

public final class FailingPlugin implements KojoEnginePlugin {
    @Override public String getEngineId() { return "failing-fixture"; }
    @Override public String getEngineVersion() { return "2"; }
    @Override public int getHostApiVersion() { return 2; }
    @Override public void initialize(Context context) { }
    @Override public boolean healthCheck() { return false; }
    @Override public KojoEngineSession open(File modelDirectory, String modelFile, int numThreads) {
        throw new UnsupportedOperationException();
    }
    @Override public void close() {
        String marker = System.getProperty("kojo.fixture.closeMarker");
        if (marker != null) {
            try { new File(marker).createNewFile(); } catch (Exception ignored) { }
        }
    }
}
