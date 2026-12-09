package com.example.rizoustanofkaai.voice.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceProductNameTest {
    @Test
    fun removesSentencePunctuationAndKeepsWordsSeparate() {
        assertEquals("Nasos 200-2", cleanVoiceProductName("Nasos,200-2."))
        assertEquals("O‘tkir disk metall", cleanVoiceProductName("  O‘tkir disk,  metall... "))
        assertEquals("", cleanVoiceProductName("., ..."))
    }

    @Test
    fun preservesDecimalsAndDottedProductCodes() {
        assertEquals("AB.123 1,5 kVt", cleanVoiceProductName("AB.123, 1,5 kVt."))
        assertEquals("Moy 0.5 litr", cleanVoiceProductName("Moy 0.5 litr."))
    }
}
