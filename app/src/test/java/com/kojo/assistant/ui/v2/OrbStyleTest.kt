package com.kojo.assistant.ui.v2

import org.junit.Assert.assertEquals
import org.junit.Test

class OrbStyleTest {
    @Test
    fun referenceIsDefaultAndLegacyValuesFallBack() {
        assertEquals(OrbStyle.REFERENCE, OrbStyle.from(null))
        assertEquals(OrbStyle.REFERENCE, OrbStyle.from("unknown"))
        assertEquals(OrbStyle.REFERENCE, OrbStyle.from("NEURAL_CORE"))
    }
}
