package dev.couchplay.shared.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class AccessCodeInputTest {
    @Test
    fun acceptsTheCompleteCodeAndIgnoresSeparators() {
        assertEquals("A1B2C3D4", accessCodeSuffix("  andr-a1b2-c3d4  "))
        assertEquals("A1B2C3D4", accessCodeSuffix("ANDRA1B2C3D4"))
        assertEquals("A1B2C3D4", accessCodeSuffix("a1b2–c3d4"))
    }

    @Test
    fun preservesCharactersInTheBodyDuringTyping() {
        assertEquals("ANDR1234", accessCodeSuffix("ANDR1234"))
        assertEquals("A1B2", accessCodeSuffix("ANDR-A1B2"))
        assertEquals("", accessCodeSuffix("ANDR-"))
    }
}
