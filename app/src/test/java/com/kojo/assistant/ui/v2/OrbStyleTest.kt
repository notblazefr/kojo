package com.kojo.assistant.ui.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class OrbStyleTest {
    @Test
    fun referenceIsDefaultAndFallback() {
        assertEquals(OrbStyle.REFERENCE, OrbStyle.from(null))
        assertEquals(OrbStyle.REFERENCE, OrbStyle.from("unknown"))
        assertEquals(OrbStyle.NEURAL_CORE, OrbStyle.from("NEURAL_CORE"))
    }
}
