package com.kojo.engineprototype;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.nio.charset.StandardCharsets;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
public final class EnginePackageManifestParserInstrumentedTest {
    private static final String VALID = "{"
            + "\"schemaVersion\":1,"
            + "\"engineId\":\"sherpa-onnx-piper\","
            + "\"engineVersion\":\"2.0.4\","
            + "\"entryPoint\":\"com.kojo.engine.runtime.SherpaPiperEnginePlugin\","
            + "\"hostApiVersion\":2,"
            + "\"supportedAbis\":[\"arm64-v8a\"],"
            + "\"dexFile\":\"plugin.dex\","
            + "\"dexSha256\":\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\","
            + "\"nativeDirectory\":\"lib/arm64-v8a\","
            + "\"nativeLibraries\":{\"libfixture.so\":\"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb\"},"
            + "\"assetsDirectory\":\"assets\","
            + "\"assetFiles\":{\"espeak-ng-data/phontab\":\"cccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccccc\"}"
            + "}";

    @Test
    public void parsesSupportedManifestAndRetainsSchemaVersion() {
        NativeEnginePluginLoader.Manifest manifest =
                EnginePackageManifestParser.parse(VALID.getBytes(StandardCharsets.UTF_8));
        assertEquals(1, manifest.getSchemaVersion());
        assertEquals("sherpa-onnx-piper", manifest.getEngineId());
    }

    @Test
    public void rejectsUnsupportedSchemaVersion() {
        assertRejected(VALID.replace("\"schemaVersion\":1", "\"schemaVersion\":2"));
    }

    @Test
    public void rejectsStringSchemaVersionInsteadOfCoercingIt() {
        assertRejected(VALID.replace("\\"schemaVersion\\":1", "\\"schemaVersion\\":\\"1\\""));
    }

    @Test
    public void rejectsStringHostApiVersionInsteadOfCoercingIt() {
        assertRejected(VALID.replace("\\"hostApiVersion\\":2", "\\"hostApiVersion\\":\\"2\\""));
    }

    @Test
    public void rejectsFractionalIntegerFields() {
        assertRejected(VALID.replace("\\"hostApiVersion\\":2", "\\"hostApiVersion\\":2.5"));
    }

    @Test
    public void rejectsNonStringAbiEntries() {
        assertRejected(VALID.replace("\\"supportedAbis\\":[\\"arm64-v8a\\"]", "\\"supportedAbis\\":[1]"));
    }

    @Test
    public void rejectsUnknownManifestFields() {
        assertRejected(VALID.substring(0, VALID.length() - 1) + ",\"unexpected\":true}");
    }

    @Test
    public void rejectsTraversalPaths() {
        assertRejected(VALID.replace("\"dexFile\":\"plugin.dex\"", "\"dexFile\":\"../plugin.dex\""));
    }

    @Test
    public void rejectsOversizedManifest() {
        byte[] oversized = new byte[EnginePackageManifestParser.MAX_MANIFEST_BYTES + 1];
        try {
            EnginePackageManifestParser.parse(oversized);
            fail("Oversized manifest must be rejected.");
        } catch (IllegalArgumentException expected) {
            // Expected.
        }
    }

    private static void assertRejected(String source) {
        try {
            EnginePackageManifestParser.parse(source.getBytes(StandardCharsets.UTF_8));
            fail("Invalid manifest must be rejected.");
        } catch (RuntimeException expected) {
            // Expected.
        }
    }
}
