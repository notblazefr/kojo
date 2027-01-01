package com.kojo.engineprototype

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EnginePackagePathTest {
    @Test
    fun canonicalChildCheckRejectsTraversal() {
        val root = Files.createTempDirectory("kojo-engine-root").toFile().canonicalFile
        try {
            val outside = File(root.parentFile, "outside.dex").canonicalFile
            assertFalse(outside.toPath().startsWith(root.toPath()))
            assertTrue(File(root, "engine.dex").canonicalFile.toPath().startsWith(root.toPath()))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun nativeLibraryNamesMustBeSharedObjects() {
        val valid = Regex("lib[A-Za-z0-9_.-]+\\.so")
        assertTrue(valid.matches("libsherpa-onnx-jni.so"))
        assertFalse(valid.matches("../libbad.so"))
        assertFalse(valid.matches("libbad.dll"))
    }
}
