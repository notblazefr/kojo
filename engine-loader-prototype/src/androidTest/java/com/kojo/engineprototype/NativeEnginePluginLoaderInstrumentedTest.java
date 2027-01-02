package com.kojo.engineprototype;

import android.content.Context;
import android.os.Build;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
public final class NativeEnginePluginLoaderInstrumentedTest {
    @Test
    public void loadsSeparateDexAndCallsJniThroughDexClassLoader() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File packageDirectory = preparePackage(context);
        String abi = selectedAbi();
        File nativeDirectory = new File(packageDirectory, "lib");
        nativeDirectory.mkdirs();
        copyAsset(context, "engine-fixture/lib-" + abi + ".so",
                new File(nativeDirectory, "libfixture.so"));

        File dex = new File(packageDirectory, "plugin.dex");
        File nativeLibrary = new File(nativeDirectory, "libfixture.so");
        NativeEnginePluginLoader.Manifest manifest = new NativeEnginePluginLoader.Manifest(
                "dex-jni-fixture", "2",
                "com.kojo.fixture.NativePlugin",
                KojoEngineApi.VERSION,
                Collections.singleton(abi),
                dex.getName(),
                sha256(dex),
                "lib",
                Collections.singletonMap("libfixture.so", sha256(nativeLibrary)), null, Collections.emptyMap(), EnginePackageManifestParser.SUPPORTED_SCHEMA_VERSION);

        KojoEnginePlugin plugin = loadSigned(context, packageDirectory, manifest);
        assertSame("Plugin must implement the exact host API class, not a duplicate copy",
                KojoEnginePlugin.class, plugin.getClass().getInterfaces()[0]);
        assertEquals("dex-jni-fixture", plugin.getEngineId());
        assertTrue("JNI health check must return true through DexClassLoader", plugin.healthCheck());
        KojoEngineSession session = plugin.open(context.getFilesDir(), "fixture.onnx", 1);
        try {
            KojoEngineAudio audio = session.synthesize("fixture", 1.0f);
            assertEquals(22050, audio.getSampleRate());
            assertEquals(3, audio.getSamples().length);
        } finally {
            session.close();
            plugin.close();
        }
    }

    @Test
    public void rejectsUnhealthyPluginAndAttemptsClose() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File packageDirectory = preparePackage(context);
        String abi = selectedAbi();
        File nativeDirectory = new File(packageDirectory, "lib");
        nativeDirectory.mkdirs();
        copyAsset(context, "engine-fixture/lib-" + abi + ".so",
                new File(nativeDirectory, "libfixture.so"));

        File marker = new File(context.getCacheDir(), "fixture-close-marker");
        marker.delete();
        System.setProperty("kojo.fixture.closeMarker", marker.getAbsolutePath());
        try {
            File dex = new File(packageDirectory, "plugin.dex");
            File nativeLibrary = new File(nativeDirectory, "libfixture.so");
            NativeEnginePluginLoader.Manifest manifest = new NativeEnginePluginLoader.Manifest(
                    "failing-fixture", "2",
                    "com.kojo.fixture.FailingPlugin",
                    KojoEngineApi.VERSION,
                    Collections.singleton(abi),
                    dex.getName(),
                    sha256(dex),
                    "lib",
                    Collections.singletonMap("libfixture.so", sha256(nativeLibrary)), null, Collections.emptyMap(), EnginePackageManifestParser.SUPPORTED_SCHEMA_VERSION);
            try {
                loadSigned(context, packageDirectory, manifest);
                fail("An unhealthy plugin must not be activated.");
            } catch (IllegalStateException expected) {
                assertTrue(expected.getMessage().contains("health check failed"));
            }
            assertTrue("Loader should call close() after a failed health check", marker.isFile());
        } finally {
            System.clearProperty("kojo.fixture.closeMarker");
            marker.delete();
        }
    }


    @Test
    public void rejectsDexPayloadTamperedAfterManifestSigning() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File packageDirectory = preparePackage(context);
        String abi = selectedAbi();
        File nativeDirectory = new File(packageDirectory, "lib");
        nativeDirectory.mkdirs();
        File nativeLibrary = new File(nativeDirectory, "libfixture.so");
        copyAsset(context, "engine-fixture/lib-" + abi + ".so", nativeLibrary);
        File dex = new File(packageDirectory, "plugin.dex");

        NativeEnginePluginLoader.Manifest manifest = new NativeEnginePluginLoader.Manifest(
                "dex-jni-fixture", "2", "com.kojo.fixture.NativePlugin",
                KojoEngineApi.VERSION, Collections.singleton(abi), dex.getName(),
                sha256(dex), "lib",
                Collections.singletonMap("libfixture.so", sha256(nativeLibrary)), null, Collections.emptyMap(), EnginePackageManifestParser.SUPPORTED_SCHEMA_VERSION);
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(dex, true)) {
            output.write(0x42);
        }

        assertPackageRejected(context, packageDirectory, manifest);
    }

    @Test
    public void rejectsNativeLibraryTamperedAfterManifestSigning() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File packageDirectory = preparePackage(context);
        String abi = selectedAbi();
        File nativeDirectory = new File(packageDirectory, "lib");
        nativeDirectory.mkdirs();
        File nativeLibrary = new File(nativeDirectory, "libfixture.so");
        copyAsset(context, "engine-fixture/lib-" + abi + ".so", nativeLibrary);
        File dex = new File(packageDirectory, "plugin.dex");

        NativeEnginePluginLoader.Manifest manifest = new NativeEnginePluginLoader.Manifest(
                "dex-jni-fixture", "2", "com.kojo.fixture.NativePlugin",
                KojoEngineApi.VERSION, Collections.singleton(abi), dex.getName(),
                sha256(dex), "lib",
                Collections.singletonMap("libfixture.so", sha256(nativeLibrary)), null, Collections.emptyMap(), EnginePackageManifestParser.SUPPORTED_SCHEMA_VERSION);
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(nativeLibrary, true)) {
            output.write(0x42);
        }

        assertPackageRejected(context, packageDirectory, manifest);
    }

    @Test
    public void rejectsAssetPayloadTamperedAfterManifestSigning() throws Exception {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        File packageDirectory = preparePackage(context);
        String abi = selectedAbi();
        File nativeDirectory = new File(packageDirectory, "lib");
        nativeDirectory.mkdirs();
        File nativeLibrary = new File(nativeDirectory, "libfixture.so");
        copyAsset(context, "engine-fixture/lib-" + abi + ".so", nativeLibrary);
        File assetDirectory = new File(packageDirectory, "assets/espeak-ng-data");
        assetDirectory.mkdirs();
        File asset = new File(assetDirectory, "phontab");
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(asset)) {
            output.write(new byte[] { 1, 2, 3, 4 });
        }
        File dex = new File(packageDirectory, "plugin.dex");
        NativeEnginePluginLoader.Manifest manifest = new NativeEnginePluginLoader.Manifest(
                "dex-jni-fixture", "2", "com.kojo.fixture.NativePlugin",
                KojoEngineApi.VERSION, Collections.singleton(abi), dex.getName(),
                sha256(dex), "lib",
                Collections.singletonMap("libfixture.so", sha256(nativeLibrary)),
                "assets",
                Collections.singletonMap("espeak-ng-data/phontab", sha256(asset)),
                EnginePackageManifestParser.SUPPORTED_SCHEMA_VERSION);
        try (java.io.FileOutputStream output = new java.io.FileOutputStream(asset, true)) {
            output.write(0x42);
        }
        assertPackageRejected(context, packageDirectory, manifest);
    }

    private static void assertPackageRejected(
            Context context,
            File packageDirectory,
            NativeEnginePluginLoader.Manifest manifest) throws Exception {
        try {
            loadSigned(context, packageDirectory, manifest);
            fail("A package with a modified executable payload must be rejected.");
        } catch (IllegalArgumentException expected) {
            // The signed manifest is valid, but the altered payload no longer matches its hash.
        }
    }

    private static KojoEnginePlugin loadSigned(
            Context context,
            File packageDirectory,
            NativeEnginePluginLoader.Manifest manifest) throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(256);
        KeyPair publisher = generator.generateKeyPair();
        Signature signer = Signature.getInstance("SHA256withECDSA");
        signer.initSign(publisher.getPrivate());
        signer.update(EnginePackageSignatureVerifier.canonicalBytes(manifest));
        byte[] detachedSignature = signer.sign();
        return new NativeEnginePluginLoader(context).loadVerified(
                packageDirectory, manifest, detachedSignature, publisher.getPublic());
    }

    private static File preparePackage(Context context) throws Exception {
        File root = new File(context.getCacheDir(), "engine-fixture-package");
        deleteRecursively(root);
        root.mkdirs();
        copyAsset(context, "engine-fixture/plugin.dex", new File(root, "plugin.dex"));
        return root;
    }

    private static String selectedAbi() {
        for (String supported : Build.SUPPORTED_ABIS) {
            if ("arm64-v8a".equals(supported) || "x86_64".equals(supported)) return supported;
        }
        throw new AssertionError("No ABI supported by the fixture: " + java.util.Arrays.toString(Build.SUPPORTED_ABIS));
    }

    private static void copyAsset(Context context, String asset, File destination) throws Exception {
        destination.getParentFile().mkdirs();
        try (InputStream input = context.getAssets().open(asset)) {
            destination.getParentFile().mkdirs();
            try (java.io.FileOutputStream output = new java.io.FileOutputStream(destination)) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) >= 0) output.write(buffer, 0, count);
            }
        }
    }

    private static String sha256(File file) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (InputStream input = new java.io.FileInputStream(file)) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) >= 0) digest.update(buffer, 0, count);
        }
        StringBuilder result = new StringBuilder();
        for (byte value : digest.digest()) result.append(String.format("%02x", value & 0xff));
        return result.toString();
    }

    private static void deleteRecursively(File file) {
        if (!file.exists()) return;
        File[] children = file.listFiles();
        if (children != null) for (File child : children) deleteRecursively(child);
        file.delete();
    }
}
