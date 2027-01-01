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
    fun nativeLibraryNamesMustBeSharedObjects() {
        assertTrue(EnginePackageFiles.isNativeLibraryName("libsherpa-onnx-jni.so"))
        assertFalse(EnginePackageFiles.isNativeLibraryName("../libbad.so"))
        assertFalse(EnginePackageFiles.isNativeLibraryName("libbad.dll"))
        assertFalse(EnginePackageFiles.isNativeLibraryName("libbad.so/../../escape"))
    }
}
