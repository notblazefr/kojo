package com.kojo.engineprototype

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePackagePathTest {
    @Test
    fun resolvesOnlyChildrenInsidePackageRoot() {
        val root = Files.createTempDirectory("kojo-engine-root").toFile().canonicalFile
        try {
            val child = EnginePackageFiles.resolveChild(root, "payload/engine.dex")
            assertEquals(File(root, "payload/engine.dex").canonicalFile, child)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun rejectsTraversalAndAbsolutePaths() {
        val root = Files.createTempDirectory("kojo-engine-root").toFile().canonicalFile
        try {
            assertFalse(runCatching {
                EnginePackageFiles.resolveChild(root, "../outside.dex")
            }.isSuccess)
            assertFalse(runCatching {
                EnginePackageFiles.resolveChild(root, File(root.parentFile, "outside.dex").absolutePath)
            }.isSuccess)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun assetDirectoryMustExactlyMatchDeclaredInventory() {
        val root = Files.createTempDirectory("kojo-assets-root").toFile()
        val assets = File(root, "assets").apply { mkdirs() }
        try {
            File(assets, "espeak-ng-data/phontab").apply {
                parentFile.mkdirs()
                writeText("trusted phonemizer data")
            }
            val declared = setOf("espeak-ng-data/phontab")
            assertTrue(EnginePackageFiles.assetDirectoryMatchesManifest(root, assets, declared))
            assertFalse(EnginePackageFiles.assetDirectoryMatchesManifest(root, assets, setOf("espeak-ng-data/missing")))
            File(assets, "unexpected.bin").writeText("not declared")
            assertFalse(EnginePackageFiles.assetDirectoryMatchesManifest(root, assets, declared))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun nativeLibraryNamesMustBeSharedObjects() {
        assertTrue(EnginePackageFiles.isNativeLibraryName("libsherpa-onnx-jni.so"))
        assertFalse(EnginePackageFiles.isNativeLibraryName("../libbad.so"))
        assertFalse(EnginePackageFiles.isNativeLibraryName("libbad.dll"))
        assertFalse(EnginePackageFiles.isNativeLibraryName("libbad.so/../../escape"))
    }
    @Test
    fun validatesSha256AndEntryPointNames() {
        assertTrue(EnginePackageFiles.isSha256("a".repeat(64)))
        assertTrue(EnginePackageFiles.isSha256("0123456789abcdef".repeat(4)))
        assertFalse(EnginePackageFiles.isSha256("not-a-hash"))
        assertFalse(EnginePackageFiles.isSha256("a".repeat(63)))

        assertTrue(EnginePackageFiles.isClassName("com.kojo.fixture.NativePlugin"))
        assertFalse(EnginePackageFiles.isClassName("NativePlugin"))
        assertFalse(EnginePackageFiles.isClassName("../NativePlugin"))
        assertFalse(EnginePackageFiles.isClassName("com.kojo;Runtime"))
    }

    @Test
    fun nativeDirectoryMustExactlyMatchManifest() {
        val root = Files.createTempDirectory("kojo-native-root").toFile()
        val native = File(root, "lib").apply { mkdirs() }
        try {
            File(native, "libfixture.so").writeBytes(byteArrayOf(1, 2, 3))
            assertTrue(EnginePackageFiles.nativeDirectoryMatchesManifest(native, setOf("libfixture.so")))
            assertFalse(EnginePackageFiles.nativeDirectoryMatchesManifest(native, setOf("libother.so")))

            File(native, "unlisted.bin").writeText("unexpected")
            assertFalse(EnginePackageFiles.nativeDirectoryMatchesManifest(native, setOf("libfixture.so")))
        } finally {
            root.deleteRecursively()
        }
    }

}
