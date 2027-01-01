package com.kojo.fixture;

import com.kojo.engineprototype.KojoEnginePlugin;
import java.io.File;

public final class FailingPlugin implements KojoEnginePlugin {
    @Override public String getEngineId() { return "failing-fixture"; }
    @Override public String getEngineVersion() { return "1"; }
    @Override public int getHostApiVersion() { return 1; }
    @Override public boolean healthCheck() { return false; }
    @Override public void close() {
        String marker = System.getProperty("kojo.fixture.closeMarker");
        if (marker != null) {
            try { new File(marker).createNewFile(); } catch (Exception ignored) { }
        }
    }
}
